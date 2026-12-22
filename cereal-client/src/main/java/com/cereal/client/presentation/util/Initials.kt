package com.cereal.client.presentation.util

private val INITIAL_SEPARATORS = charArrayOf(' ', '_', '-', '.', '(')

fun initialsOf(
    name: String?,
    fallback: Char = '?',
): String {
    val trimmed = name?.trim().orEmpty()
    if (trimmed.isEmpty()) return fallback.uppercaseChar().toString()
    val parts = trimmed.split(*INITIAL_SEPARATORS).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> trimmed.firstSymbols(1)
        parts.size == 1 -> parts[0].firstSymbols(2)
        else -> parts[0].firstSymbols(1) + parts[1].firstSymbols(1)
    }
}

/** Counts code points, not chars: cutting an emoji in half renders as a broken glyph. */
private fun String.firstSymbols(count: Int): String = substring(0, offsetByCodePoints(0, minOf(count, codePointCount(0, length)))).uppercase()
