package com.gemai.gemvoice.nlu

/**
 * How a word sounds, roughly: its consonants in broad classes, in Devanagari or Latin alike.
 * "संरूभ" and "सनरूफ" (sunroof), "आरफ" and "Aarav", "वई पर" and "वाइपर" share a key, so a word a speech
 * recogniser half-heard can still be matched to a car word or a contact name.
 */
object Sound {
    private val DEVA: Map<Char, Char> = buildMap {
        fun p(c: Char, vararg s: Char) = s.forEach { put(it, c) }
        p('K', 'क', 'ख', 'ग', 'घ')
        p('C', 'च', 'छ', 'ज', 'झ')
        p('T', 'ट', 'ठ', 'ड', 'ढ', 'त', 'थ', 'द', 'ध')
        p('N', 'ण', 'न', 'ञ', 'ङ', 'ं')
        p('P', 'प', 'फ', 'ब', 'भ', 'व')
        p('M', 'म'); p('Y', 'य'); p('R', 'र', 'ृ'); p('L', 'ल', 'ळ'); p('S', 'स', 'श', 'ष'); p('H', 'ह')
        // vowels, written or as signs (the inherent "a" is not written, so it is not counted either)
        p('a', 'अ', 'आ', 'ा'); p('i', 'इ', 'ई', 'ि', 'ी'); p('u', 'उ', 'ऊ', 'ु', 'ू'); p('e', 'ए', 'ऐ', 'े', 'ै'); p('o', 'ओ', 'औ', 'ो', 'ौ', 'ॉ', 'ऑ')
    }

    /** Sound classes of a Devanagari word (consonants upper case, written vowels lower case); halant and nukta drop out. */
    fun deva(word: String): String = buildString { for (ch in word) DEVA[ch]?.let { append(it) } }

    /** The same classes for a Latin-script word: "Aarav" → "RP", "Priya" → "PRY". */
    fun latin(word0: String): String {
        val w = word0.lowercase()
        val sb = StringBuilder()
        var i = 0
        while (i < w.length) {
            val two = if (i + 1 < w.length) w.substring(i, i + 2) else ""
            val c = when (two) { "ch" -> 'C'; "sh" -> 'S'; "kh", "gh" -> 'K'; "th", "dh" -> 'T'; "ph", "bh" -> 'P'; "jh" -> 'C'; else -> null }
            if (c != null) { sb.append(c); i += 2; continue }
            when (w[i]) {
                'a' -> if (i == 0 || (i + 1 < w.length && w[i + 1] == 'a')) 'a' else null
                'e' -> 'e'; 'i' -> 'i'; 'o' -> 'o'; 'u' -> 'u'
                'k', 'g', 'q' -> 'K'; 'c' -> if (i + 1 < w.length && w[i + 1] in "eiy") 'S' else 'K'; 'j', 'z' -> 'C'
                't', 'd' -> 'T'; 'n' -> 'N'; 'p', 'f', 'b', 'v', 'w' -> 'P'; 'm' -> 'M'; 'y' -> if (i == 0 || i + 1 < w.length) 'Y' else null
                'r' -> 'R'; 'l' -> 'L'; 's' -> 'S'; 'h' -> if (i == 0) 'H' else null; 'x' -> 'S'
                else -> null
            }?.let { sb.append(it) }
            i++
        }
        return sb.toString()
    }

    fun key(word: String): String = if (Text.hasDevanagari(word)) deva(word) else latin(word)

    /** 0 to 1: how much two sentences sound alike, each in whichever script. Numbers count as they are said. */
    fun alike(a: String, b: String): Double { val x = line(a); val y = line(b); val n = maxOf(x.length, y.length); return if (n == 0) 1.0 else 1.0 - distance(x, y).toDouble() / n }
    private fun line(t: String) = Text.fold(NUMBERS.replace(t) { " " + SAID.getOrDefault(it.value.toInt(), it.value) + " " }).split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotBlank() }.joinToString("") { w -> key(Loanwords.english(w) ?: w) }
    private val NUMBERS = Regex("(?<!\\d)\\d{1,2}(?!\\d)"); private val SAID = mapOf(22 to "twenty two", 20 to "twenty", 2 to "two")

    fun distance(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) { val t = d[j]; d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1); prev = t }
        }
        return d[b.length]
    }

    /** Close enough to be the same word misheard: exact for short keys (up to 4 sounds), one slip from 5, two from 8. */
    fun close(a: String, b: String): Boolean {
        val n = maxOf(a.length, b.length)
        if (minOf(a.length, b.length) < 2) return false
        val allowed = when { n >= 8 -> 2; n >= 5 -> 1; else -> 0 }
        val d = distance(a, b)
        // A slip is allowed, but not on the first sound: "मीटिंग" is not "हीटिंग".
        return d == 0 || (d <= allowed && a[0] == b[0])
    }
}
