package com.melihgurlek.ticket.core

import java.time.LocalDate
import java.time.ZoneId

enum class Kind { MOVIE, SHOW }

/** What the user chose. Finished and caught up are worked out from what was watched, never stored. */
enum class Listing { WATCHLIST, WATCHING, DROPPED }

enum class Shelf { WATCHING, WATCHLIST, FINISHED, DROPPED }

data class Episode(
    val id: Int,
    val season: Int,
    val number: Int,
    val name: String,
    val airDate: LocalDate?,
) {
    fun isOut(today: LocalDate) = season == 0 || (airDate != null && airDate <= today)
}

/** Where someone is in a show. Season 0 holds specials, which never count. */
class Progress(
    episodes: List<Episode>,
    val watched: Set<Int>,
    val today: LocalDate,
    private val ended: Boolean,
) {
    private val sorted = episodes.sortedWith(compareBy({ it.season }, { it.number }))
    val specials = sorted.filter { it.season == 0 }
    val regular = sorted.filter { it.season > 0 }
    val seasons: Map<Int, List<Episode>> = sorted.groupBy { it.season }

    private val place = regular.withIndex().associate { (i, e) -> e.id to i }
    private fun placeOf(e: Episode) = place[e.id] ?: -1

    private val furthest = regular.indexOfLast { it.id in watched }

    /** The furthest watched episode. */
    val last: Episode? = regular.getOrNull(furthest)

    /** The first released episode after the furthest watched one, so an unmarked old one is no setback. */
    val next: Episode? = regular.drop(furthest + 1).firstOrNull { it.isOut(today) }
    /** When caught up: the day the next episode comes out, if there is one with a date. */
    val returns: LocalDate? = if (next != null) null else regular.drop(furthest + 1).mapNotNull { it.airDate }.filter { it > today }.minOrNull()
    val watchedCount = regular.count { it.id in watched }
    val outCount = regular.count { it.isOut(today) }
    val finished = next == null && ended && watchedCount > 0 && regular.all { it.isOut(today) || it.airDate == null }

    /** One Piece counts straight through its seasons: 61, then 62. */
    val continuous: Boolean = seasons.filterKeys { it > 0 }.values.zipWithNext()
        .let { pairs -> pairs.isNotEmpty() && pairs.all { (a, b) -> b.first().number > a.last().number } }

    private val plain = continuous || regular.distinctBy { it.season }.size < 2

    fun label(e: Episode) = when {
        e.season == 0 -> "Special ${e.number}"
        plain -> "Episode ${e.number}"
        else -> "S${e.season} E${e.number}"
    }

    fun seasonLabel(season: Int, name: String): String {
        if (season == 0) return "Specials"
        val eps = seasons[season].orEmpty()
        return if (continuous && eps.isNotEmpty()) "$name, ${eps.first().number} to ${eps.last().number}" else name
    }

    /** Short enough for a row of tabs. */
    fun seasonTab(season: Int): String {
        val eps = seasons[season].orEmpty()
        return when {
            season == 0 -> "Specials"
            continuous && eps.isNotEmpty() -> "${eps.first().number} to ${eps.last().number}"
            else -> "Season $season"
        }
    }

    /** At or before the furthest watched episode, whether or not it was watched itself. */
    fun isBehind(e: Episode) = placeOf(e).let { it in 0..furthest }

    /** Marking forward: everything after the furthest watched episode, up to and including [e]. */
    fun upTo(e: Episode): List<Episode> {
        val at = placeOf(e)
        if (at <= furthest) return listOf(e)
        return regular.subList(furthest + 1, at + 1).filter { it.isOut(today) }
    }

    /** Going back: [e] and everything watched after it. */
    fun from(e: Episode): List<Episode> = regular.drop(placeOf(e).coerceAtLeast(0)).filter { it.id in watched }
}

fun shelfOf(kind: Kind, listing: Listing, progress: Progress, movieWatched: Boolean): Shelf = when {
    listing == Listing.DROPPED -> Shelf.DROPPED
    kind == Kind.MOVIE -> if (movieWatched) Shelf.FINISHED else Shelf.WATCHLIST
    listing == Listing.WATCHLIST -> Shelf.WATCHLIST
    progress.finished -> Shelf.FINISHED
    else -> Shelf.WATCHING
}

/**
 * Order of Continue, latest first: when it was last touched, or when the episode that is up next came
 * out. A backlog doesn't jump forward every week, because its next episode came out long ago.
 */
fun continueKey(activeAt: Long, next: Episode?, zone: ZoneId): Long = latest(activeAt, next?.airDate, zone)

fun latest(at: Long, day: LocalDate?, zone: ZoneId): Long =
    maxOf(at, day?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0)
