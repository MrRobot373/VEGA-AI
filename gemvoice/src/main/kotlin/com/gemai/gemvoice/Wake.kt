package com.gemai.gemvoice

/**
 * "Hey Gem" in what the offline Hindi recogniser wrote down.
 *
 * The recogniser spells the name by ear ("हे जिम", "ये जेम", "थे जेम"), so one short syllable followed by something
 * that sounds like Gem counts, but only as the very first words. Measured on 1,053 snippets of ordinary Hindi speech and
 * 656 recorded commands without the name: no false triggers; about 7 in 10 synthetic Indian-accented "Hey Gem"s caught.
 */
object Wake {
    private val START = Regex("^\\W*(?:(?:[हयकफथनएऐ][ैेिीा]*(?:ं|य|लो|र)?|ओके|हैलो|हेलो|हाय|हाई|नहीं|फिर)\\s+(?:[जझ][ैेिी]+[मं]|जम|गेम|[जझ][ेी]न)(?=\\s|$)|(?:जेम|जैम|जिम|जम|जेम्स)(?=\\s|$)|हे?र?[जझ][ीे][मन](?=\\s|$)|" +
        "(?:hey|hi|hello|ok|okay)\\s+(?:gem|jem|jam|jim|gym|james)\\b)", RegexOption.IGNORE_CASE)

    /** The command in what another recogniser made of a sentence that is known to begin with the name, however it spelled that. */
    fun command(heard: String): String = after(heard) ?: heard.replace(LOOSE, "")
    private val LOOSE = Regex("^\\W*(?:hey|hi|he|hay|a|hello|ok|okay|है|हे|हाय|हैलो|ये)[,.]?\\s+(?:[gj]\\w{1,4}|[जगझ]\\S{0,4})[,.!]?\\s+", RegexOption.IGNORE_CASE)

    /** What was said after "Hey Gem" (blank when nothing was), or null when the name wasn't called. */
    fun after(heard: String): String? = START.find(heard)?.let { heard.substring(it.range.last + 1).trim(' ', ',', '.', '।', '!') }
}
