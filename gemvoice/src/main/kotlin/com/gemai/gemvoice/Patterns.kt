package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Patterns

// See nlu/Patterns.kt: patterns are made once and kept.
@Suppress("FunctionName") internal fun Regex(pattern: String): kotlin.text.Regex = Patterns.of(pattern, false)
@Suppress("FunctionName") internal fun Regex(pattern: String, option: RegexOption): kotlin.text.Regex = Patterns.of(pattern, option == RegexOption.IGNORE_CASE)
