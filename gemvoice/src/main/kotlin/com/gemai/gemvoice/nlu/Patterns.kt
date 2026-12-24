package com.gemai.gemvoice.nlu

import java.util.concurrent.ConcurrentHashMap

/**
 * Every pattern of the engine, made once and kept. Making a pattern costs Android many times what using it does, and one
 * sentence goes through the same few hundred again and again. `Regex("…")` anywhere in the engine means the function
 * below (each package has it), not the class's constructor.
 */
internal object Patterns {
    private val kept = ConcurrentHashMap<String, Regex>()
    fun of(pattern: String, ignoreCase: Boolean): Regex {
        val key = if (ignoreCase) "i$pattern" else "c$pattern"
        kept[key]?.let { return it }
        // Patterns made from what was said (names, numbers) come without end: start over before they fill the memory.
        if (kept.size > 6000) kept.clear()
        return (if (ignoreCase) kotlin.text.Regex(pattern, RegexOption.IGNORE_CASE) else kotlin.text.Regex(pattern)).also { kept[key] = it }
    }
}

@Suppress("FunctionName") internal fun Regex(pattern: String): kotlin.text.Regex = Patterns.of(pattern, false)
@Suppress("FunctionName") internal fun Regex(pattern: String, option: RegexOption): kotlin.text.Regex = Patterns.of(pattern, option == RegexOption.IGNORE_CASE)
