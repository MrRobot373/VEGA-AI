package com.gemai.gemvoice

/**
 * "Hey Gem" in what the offline Hindi recogniser wrote down.
 *
 * The recogniser spells the name by ear ("हे जिम", "ये जेम", "थे जेम"), so one short syllable followed by something
 * that sounds like Gem counts, but only as the very first words. Measured on 1,053 snippets of ordinary Hindi speech and
 * 656 recorded commands without the name: no false triggers; about 7 in 10 synthetic Indian-accented "Hey Gem"s caught.
 *
 * In a noisy car it writes "हेई जैम", "हेजैम", "हेजन", "ह जैम" as well ([NOISY]): of 36 calls over road and fan noise that
 * makes 25 instead of 19, and none of the 64,741 places where a word of 11,141 ordinary sentences begins sounds like it.
 */
object Wake {
    private val START = Regex("^[\\s\\p{P}]*(?:(?:[हयकफथनएऐ][ैेिीा]*(?:ं|य|लो|र)?|ओके|हैलो|हेलो|हाय|हाई|नहीं|फिर)\\s+(?:[जझ][ैेिी]+[मं]|जम|गेम|[जझ][ेी]न)(?=\\s|$)|(?:जेम|जैम|जिम|जम|जेम्स)(?=\\s|$)|हे?र?[जझ][ीे][मन](?=\\s|$)|" +
        "(?:hey|hi|hello|ok|okay)\\s+(?:gem|jem|jam|jim|gym|james)\\b)", RegexOption.IGNORE_CASE)

    private val NOISY = Regex("^[\\s\\p{P}]*(?:(?:ह[ैेिीा]*(?:ई|इ|य|ं)?|एे|आई)\\s+(?:[जझ][ैेिी]*म्?प?|[जझ][ैेी]न|च[ैे]ं?म|[जझ]्याम)(?=\\s|$)|(?!हजम(?:\\s|$))ह[ैे]?ई?[जझ](?:[ैेीि]?[मन]|्याम)(?=\\s|$))")

    /**
     * Not the name, but close to it: a short word or two with a "j" sound in front ("हाई जिंक", "है जे"). Worth listening
     * to a second time; ordinary talk begins like that one time in seven.
     */
    fun nearly(heard: String): Boolean = NEARLY.containsMatchIn(heard)
    private val NEARLY = Regex("^[\\s\\p{P}]*(?!(?:मुझे|मुझको|तुझे|आज|जब|जो|चलो|चल|अच्छा|कुछ)(?:\\s|$))(?:\\S{1,4}\\s+)?[हयकफथनएऐपबखवडआभ]?\\S{0,3}[जझचग]\\S{0,3}(?=\\s|$)")

    /** The command in what another recogniser made of a sentence that is known to begin with the name, however it spelled that. */
    fun command(heard: String): String = after(heard) ?: heard.replace(LOOSE, "")
    private val LOOSE = Regex("^[\\s\\p{P}]*(?:hey|hi|he|hay|a|hello|ok|okay|है|हे|हाय|हैलो|ये|हेई|हई|आई)[,.]?\\s+(?:[gj]\\w{1,4}|[जगझ]\\S{0,4})[,.!]?\\s+", RegexOption.IGNORE_CASE)

    /** What was said after "Hey Gem" (blank when nothing was), or null when the name wasn't called. */
    fun after(heard: String): String? = (START.find(heard) ?: NOISY.find(heard))?.let { heard.substring(it.range.last + 1).trim(' ', ',', '.', '।', '!') }
}
