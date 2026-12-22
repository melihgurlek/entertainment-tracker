package com.melihgurlek.ticket.core

import java.text.Normalizer
import java.util.Locale

private val Marks = Regex("\\p{Mn}+")
private val Other = Regex("[^\\p{L}\\p{N}]+")

/** Without case, accents or punctuation, and with ı as i: "GİBİ", "gıbı" and "gibi" are all the same. */
private fun plain(s: String) =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Marks, "").lowercase(Locale.ROOT).replace('ı', 'i')
        .replace("'", "").replace("’", "").replace(Other, " ").trim()

/** 0 when the name starts with the query, 1 when a later word does, null when it doesn't match. */
fun matchOf(name: String, query: String): Int? {
    val n = plain(name)
    val q = plain(query)
    return when {
        q.isEmpty() -> null
        n.startsWith(q) -> 0
        " $q" in n -> 1
        else -> null
    }
}
