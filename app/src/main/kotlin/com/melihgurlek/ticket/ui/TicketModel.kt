package com.melihgurlek.ticket.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.melihgurlek.ticket.TicketApp
import com.melihgurlek.ticket.core.Episode
import com.melihgurlek.ticket.core.Kind
import com.melihgurlek.ticket.core.Listing
import com.melihgurlek.ticket.core.Shelf
import com.melihgurlek.ticket.core.Tint
import com.melihgurlek.ticket.core.continueKey
import com.melihgurlek.ticket.data.Item
import com.melihgurlek.ticket.data.SearchResult
import com.melihgurlek.ticket.data.Tmdb
import com.melihgurlek.ticket.data.Undo
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Continue : Screen
    data object Library : Screen
    data object Search : Screen
    data object Settings : Screen
    data class Title(val id: Long) : Screen
}

data class Snack(val text: String, val undo: Undo?, val stamp: Long = System.nanoTime())

sealed interface Found {
    data object Idle : Found
    data object Looking : Found
    data object Failed : Found
    data class Results(val list: List<SearchResult>) : Found
}

const val TEAR_MS = 480

class TicketModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as TicketApp).repository
    private val today = MutableStateFlow(LocalDate.now())
    private val writes = Mutex()

    /** Null until the first read from the database. */
    var items by mutableStateOf<Map<Long, Item>?>(null); private set
    val stack = mutableStateListOf<Screen>()
    var snack by mutableStateOf<Snack?>(null); private set

    /** Continue keeps its order while it's open, so nothing moves under a thumb. */
    private var order by mutableStateOf(emptyList<Long>())
    private var tearing by mutableStateOf<Long?>(null)
    private var tornAt = 0L
    private var sortedAt = 0L
    /** The show Continue should turn to. */
    var focus by mutableStateOf<Long?>(null)
    var current by mutableStateOf<Long?>(null)

    var query by mutableStateOf(""); private set
    var found by mutableStateOf<Found>(Found.Idle); private set
    var busyResult by mutableStateOf<SearchResult?>(null); private set
    private var searching: Job? = null
    private val tinting = mutableSetOf<Long>()

    init {
        viewModelScope.launch {
            repo.items(today).collect { map ->
                val first = items == null
                items = map
                if (first) {
                    sort()
                    val idle = map.values.none { it.waiting } && map.values.any { it.entry != null }
                    if (stack.isEmpty()) stack += if (idle) Screen.Library else Screen.Continue
                }
                map.values.filter { it.title.tint == null && it.title.poster != null && tinting.add(it.id) }.forEach(::findTint)
            }
        }
        viewModelScope.launch { repo.cleanUp(); refreshOld() }
    }

    fun onStart() {
        val day = LocalDate.now()
        val newDay = day != today.value
        today.value = day
        if (items != null && (newDay || System.currentTimeMillis() - sortedAt > 30 * 60_000)) sort()
        if (newDay) viewModelScope.launch { refreshOld() }
    }

    /** Shows in progress daily, the rest every 60 days; TMDB doesn't allow copies older than 6 months. */
    private suspend fun refreshOld() {
        val now = System.currentTimeMillis()
        repo.items(today).first().values.filter { it.entry != null }.forEach {
            val days = if (it.shelf == Shelf.WATCHING) 1 else 60
            if (now - it.title.fetchedAt > days * 86_400_000L) try {
                repo.refresh(it.title)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return // Offline: what is saved keeps working, and the next start tries again.
            }
        }
    }

    // Navigation

    val screen get() = stack.lastOrNull()

    fun go(to: Screen) {
        if (to == screen) return
        when (to) {
            Screen.Continue -> { stack.clear(); sort(); stack += to }
            Screen.Library -> { stack.clear(); stack += Screen.Continue; stack += to }
            else -> { stack.remove(to); stack += to }
        }
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    // Continue

    private fun sort() {
        sortedAt = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        order = items.orEmpty().values.filter { it.waiting }
            .sortedByDescending { continueKey(it.entry!!.activeAt, it.progress.next, zone) }.map { it.id }
        focus = order.firstOrNull()
    }

    fun continuing(): List<Item> {
        val all = items.orEmpty()
        val ids = order + all.values.filter { it.waiting && it.id !in order }.map { it.id }
        return ids.mapNotNull(all::get).filter { it.waiting || it.id == tearing }
    }

    // Marking

    /** False while the last stub is still falling, so a double tap can't mark two episodes. */
    fun tear(item: Item): Boolean {
        val now = System.currentTimeMillis()
        if (now - tornAt < TEAR_MS + 40) return false
        if (item.isMovie) {
            tornAt = now
            if (item.movieWatched) act("Marked not watched") { repo.unwatchMovie(item) }
            else act("Watched") { repo.watchMovie(item) }
            return !item.movieWatched
        }
        val p = item.progress
        val next = p.next ?: return false
        tornAt = now
        val last = p.regular.drop(p.regular.indexOf(next) + 1).none { it.isOut(p.today) }
        val finished = last && item.title.ended && p.regular.all { it.isOut(p.today) || it.airDate == null }
        val name = item.title.name
        tearing = item.id
        act(if (finished) "$name: finished" else if (last) "$name: caught up" else "${p.label(next)} watched") {
            repo.watch(item, listOf(next))
        }
        viewModelScope.launch { delay(TEAR_MS.toLong()); tearing = null }
        return true
    }

    fun markTo(item: Item, e: Episode) {
        val list = item.progress.upTo(e)
        val label = item.progress.label(e)
        act(if (list.size > 1) "Watched up to $label" else "$label watched") { repo.watch(item, list) }
    }

    fun unmark(item: Item, list: List<Episode>) {
        val text = if (list.size == 1) "${item.progress.label(list[0])} unmarked" else "${list.size} episodes unmarked"
        act(text) { repo.unwatch(item, list) }
    }

    fun move(item: Item, to: Listing, text: String) = act(text) { repo.move(item.id, to) }
    fun remove(item: Item) = act("Removed") { repo.remove(item.id) }
    fun rate(item: Item, stars: Int) = write { repo.rate(item.id, stars.takeIf { it != item.entry?.rating }) }
    fun note(item: Item, text: String) = write { repo.note(item.id, text.ifBlank { null }) }

    fun undo(s: Snack) {
        snack = null
        val u = s.undo ?: return
        write { repo.undo(u); focus = u.titleId }
    }

    fun dismiss(s: Snack) { if (snack == s) snack = null }

    private fun act(text: String, block: suspend () -> Undo) = write { snack = Snack(text, block()) }
    private fun write(block: suspend () -> Unit) { viewModelScope.launch { writes.withLock { block() } } }

    // Search

    fun type(text: String) {
        query = text
        look(wait = 350)
    }

    fun look(wait: Long = 0) {
        searching?.cancel()
        val q = query.trim()
        if (q.length < 2) { found = Found.Idle; return }
        searching = viewModelScope.launch {
            delay(wait)
            if (found !is Found.Results) found = Found.Looking
            found = try {
                Found.Results(repo.search(q))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Found.Failed
            }
        }
    }

    fun itemOf(r: SearchResult) = items.orEmpty().values.find { it.title.kind == r.kind && it.title.sourceId == r.sourceId }

    fun open(r: SearchResult) = fetch(r) { go(Screen.Title(it)) }

    fun add(r: SearchResult) = fetch(r) { id -> act("${r.name} added") { repo.move(id, Listing.WATCHLIST) } }

    private fun fetch(r: SearchResult, then: (Long) -> Unit) {
        if (busyResult != null) return
        busyResult = r
        viewModelScope.launch {
            try {
                val id = repo.open(r.kind, r.sourceId)
                repo.items(today).first { id in it }.let { items = it }
                then(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                snack = Snack("Couldn't load ${r.name}. Check your connection.", null)
            } finally {
                busyResult = null
            }
        }
    }

    // Colour

    private fun findTint(item: Item) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val request = ImageRequest.Builder(context).data(Tmdb.poster(item.title.poster!!, 500)).size(48, 72).allowHardware(false).build()
            val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image
            if (image == null) { tinting -= item.id; return@launch }
            val tint = withContext(Dispatchers.Default) {
                val small = Bitmap.createScaledBitmap(image.toBitmap(), 24, 36, true)
                Tint.of(IntArray(24 * 36).also { small.getPixels(it, 0, 24, 0, 0, 24, 36) })
            }
            repo.setTint(item.id, tint.pack())
            tinting -= item.id
        }
    }
}
