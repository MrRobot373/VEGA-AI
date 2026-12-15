package com.vega.engine.nlu

import java.text.Normalizer

/** Same steps as `vega-engine/nlu/textnorm.py` (the normalisation contract): NFC, lower case, punctuation and symbols to spaces, wake phrase removed. */
object TextNorm {
    private val WAKE = Regex("^(?:(?:hey|hi|hello|ok|okay)\\s+)?(?:vega|gem|jem|jim|वेगा|जेम)\\s+")
    private val SPACES = Regex("\\s+")

    fun normalize(text: String): String {
        val t = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase()
        val sb = StringBuilder(t.length)
        var i = 0
        while (i < t.length) {
            val cp = t.codePointAt(i)
            sb.append(if (isPunctOrSymbol(cp)) " " else String(Character.toChars(cp)))
            i += Character.charCount(cp)
        }
        val collapsed = sb.toString().trim().split(SPACES).filter { it.isNotEmpty() }.joinToString(" ")
        return WAKE.replace("$collapsed ", "").trim()
    }

    private fun isPunctOrSymbol(cp: Int) = when (Character.getType(cp).toByte()) {
        Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
        Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION, Character.OTHER_PUNCTUATION,
        Character.MATH_SYMBOL, Character.CURRENCY_SYMBOL, Character.MODIFIER_SYMBOL, Character.OTHER_SYMBOL -> true
        else -> false
    }
}
