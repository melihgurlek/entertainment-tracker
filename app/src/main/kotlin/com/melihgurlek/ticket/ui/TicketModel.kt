package com.melihgurlek.ticket.ui

import android.app.Application
import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.melihgurlek.ticket.core.matchOf
import com.melihgurlek.ticket.data.BadBackup
import com.melihgurlek.ticket.data.Backup
import com.melihgurlek.ticket.data.Gone
import com.melihgurlek.ticket.data.Item
import com.melihgurlek.ticket.data.SearchResult
import com.melihgurlek.ticket.data.SourceDown
import com.melihgurlek.ticket.data.Tmdb
import com.melihgurlek.ticket.data.Undo
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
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

/** [rate]: a title just finished, to offer its stars. */
data class Snack(val text: String, val undo: Undo?, val rate: Long? = null, val stamp: Long = System.nanoTime())

sealed interface Found {
    data object Idle : Found
    data object Looking : Found
    data class Failed(val offline: Boolean) : Found
    data class Results(val list: List<SearchResult>) : Found
}

const val TEAR_MS = 480
const val STAMP_MS = 200

/** About ten times a library of 350 titles. */
private const val MAX_IMPORT = 40 * 1024 * 1024

/** InputStream.readNBytes needs Android 13. */
private fun InputStream.readNBytesUpTo(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val part = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val n = read(part, 0, minOf(part.size, limit - out.size()))
        if (n < 0) break
        out.write(part, 0, n)
    }
    return out.toByteArray()
}

class TicketModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as TicketApp).repository
    private val today = MutableStateFlow(LocalDate.now())
    private val writes = Mutex()
    private val refreshing = Mutex()
    private var refreshFailed = false

    /** Null until the first read from the database. */
    var items by mutableStateOf<Map<Long, Item>?>(null); private set
    val stack = mutableStateListOf<Screen>()
    var snack by mutableStateOf<Snack?>(null); private set

    /** Continue keeps its order while it's open, so nothing moves under a thumb. */
    private var order by mutableStateOf(emptyList<Long>())
    /** Torn on Continue. Stays there after its last episode until the screen has moved on. */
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
    /** Being looked up, or failed since the app was last opened. */
    private val tinting = mutableSetOf<Long>()
    private val untinted = mutableSetOf<Long>()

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
        tinting -= untinted
        untinted.clear()
        if (items != null && (newDay || System.currentTimeMillis() - sortedAt > 30 * 60_000)) sort()
        if (newDay || refreshFailed) viewModelScope.launch { refreshOld() }
    }

    /** Shows in progress daily, weekly what may get a new season or a new date, the rest every 60 days; TMDB doesn't allow copies older than 6 months. */
    private suspend fun refreshOld() = refreshing.withLock {
        refreshFailed = false
        val now = System.currentTimeMillis()
        repo.items(today).first().values.filter { it.entry != null }.forEach {
            val days = when {
                it.shelf == Shelf.WATCHING -> 1
                it.shelf == Shelf.FINISHED && !it.isMovie -> 7
                it.comes != null || !it.isMovie && it.progress.outCount == 0 -> 7
                else -> 60
            }
            if (now - it.title.fetchedAt > days * 86_400_000L) try {
                repo.refresh(it.title)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                refreshFailed = true // Offline: what is saved keeps working, and coming back to the app tries again.
                return@withLock
            } catch (_: Exception) {
                // Only this title: TMDB dropped it, or sent something odd. The others still need theirs.
            }
        }
    }

    // Navigation

    val screen get() = stack.lastOrNull()

    fun go(to: Screen) {
        if (to == screen) return
        tearing = null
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

    /** Continue has shown that [id] is caught up or finished, and moved on. */
    fun left(id: Long) { if (tearing == id) tearing = null }

    // Marking

    /** False while the last stub is still falling, so a double tap can't mark two episodes. */
    fun tear(item: Item): Boolean {
        if (item.isMovie && item.comes != null) return false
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
        tearing = item.id.takeIf { screen == Screen.Continue }
        // On its own page the stars are already in view.
        val rate = item.id.takeIf { finished && item.entry?.rating == null && screen !is Screen.Title }
        act(if (finished) "$name: finished" else if (last) "$name: caught up" else "${p.label(next)} watched", rate) {
            repo.watch(item, listOf(next))
        }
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

    fun openToRate(s: Snack) {
        snack = null
        s.rate?.let { go(Screen.Title(it)) }
    }

    fun dismiss(s: Snack) { if (snack == s) snack = null }

    private fun act(text: String, rate: Long? = null, block: suspend () -> Undo) = write { snack = Snack(text, block(), rate) }
    private fun write(block: suspend () -> Unit) { viewModelScope.launch { writes.withLock { block() } } }

    // Search

    /** Goes up each time a new search starts, so the box takes the keyboard again. */
    var searches by mutableIntStateOf(0); private set

    /** From the search button: an empty box. Going back to Search from a title keeps the results. */
    fun newSearch() {
        type("")
        searches++
        go(Screen.Search)
    }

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
            } catch (e: Exception) {
                Found.Failed(offline(e))
            }
        }
    }

    /** The user's own titles that match what's typed. */
    fun mine(): List<Item> = items.orEmpty().values.filter { it.entry != null }
        .mapNotNull { item -> matchOf(item.title.name, query)?.let { item to it } }
        .sortedWith(compareBy<Pair<Item, Int>> { it.second }.thenByDescending { it.first.entry!!.activeAt }).map { it.first }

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
            } catch (e: Exception) {
                val why = if (e is Gone) "TMDB no longer has it." else if (offline(e)) "Check your connection." else "TMDB isn't answering right now."
                snack = Snack("Couldn't load ${r.name}. $why", null)
            } finally {
                busyResult = null
            }
        }
    }

    private fun offline(e: Exception) = e is IOException && e !is SourceDown

    // Export and import

    var filing by mutableStateOf(false); private set

    fun export(to: Uri) = file("Couldn't finish the export. Don't rely on that file.") { files ->
        val backup = repo.export(LocalDate.now())
        val bytes = backup.encode().toByteArray() // Before the file is opened, which empties it.
        // "wt" empties a file that is being replaced, so nothing of a longer old one is left at the end.
        val out = files.openOutputStream(to, "wt") ?: throw IOException()
        out.use { it.write(bytes) }
        "Exported ${titles(backup)}"
    }

    fun import(from: Uri) = file("Couldn't read that file. Nothing was imported.") { files ->
        val text = (files.openInputStream(from) ?: throw IOException()).use { input ->
            // The picker shows every kind of file; a film would fill the memory.
            val bytes = input.readNBytesUpTo(MAX_IMPORT + 1)
            if (bytes.size > MAX_IMPORT) throw BadBackup("That file isn't a Stub export.")
            bytes.decodeToString()
        }
        val backup = Backup.decode(text)
        writes.withLock { repo.import(backup) }
        "Imported ${titles(backup)}"
    }.invokeOnCompletion { viewModelScope.launch { refreshOld() } }

    private fun titles(b: Backup) = if (b.titles.size == 1) "1 title" else "${b.titles.size} titles"

    private fun file(failed: String, work: suspend (ContentResolver) -> String): Job = viewModelScope.launch {
        if (filing) return@launch
        filing = true
        val text = try {
            withContext(Dispatchers.IO) { work(getApplication<Application>().contentResolver) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: BadBackup) {
            e.message!!
        } catch (_: Exception) {
            failed
        } finally {
            filing = false
        }
        snack = Snack(text, null)
    }

    // Colour

    private fun findTint(item: Item) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val request = ImageRequest.Builder(context).data(Tmdb.poster(item.title.poster!!, 500)).size(48, 72).allowHardware(false).build()
            val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image
            if (image == null) { untinted += item.id; return@launch }
            val tint = withContext(Dispatchers.Default) {
                val small = Bitmap.createScaledBitmap(image.toBitmap(), 24, 36, true)
                Tint.of(IntArray(24 * 36).also { small.getPixels(it, 0, 24, 0, 0, 24, 36) })
            }
            repo.setTint(item.id, tint.pack())
            tinting -= item.id
        }
    }
}
