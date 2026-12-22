package com.melihgurlek.ticket.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val Weekday = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
private val Short = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val WithYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** A day that has been. */
fun pastLabel(day: LocalDate, today: LocalDate): String = when {
    day >= today -> "Today"
    day == today.minusDays(1) -> "Yesterday"
    ChronoUnit.DAYS.between(day, today) < 180 -> day.format(Short)
    else -> day.format(WithYear)
}

/** A coming day, as someone would say it. The weekday only while it can't mean the week after. */
fun dayLabel(day: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, day)
    return when {
        days == 1L -> "Tomorrow"
        days in 2..6 -> day.format(Weekday)
        // January is obvious in December, a date a year away isn't.
        days < 180 -> day.format(Short)
        else -> day.format(WithYear)
    }
}
