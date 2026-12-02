package com.duyuni.app.util

object AmountInput {
    const val MAX_INTEGER_DIGITS = 12
    const val MAX_FRACTION_DIGITS = 2

    fun normalize(input: String, maxFraction: Int = MAX_FRACTION_DIGITS): String? {
        val sb = StringBuilder()
        var hasSep = false; var ints = 0; var fracs = 0
        for (ch in input) {
            val d = ch.digitToIntOrNull()
            when {
                d != null -> {
                    if (hasSep) { if (++fracs > maxFraction) return null }
                    else if (++ints > MAX_INTEGER_DIGITS) return null
                    sb.append(('0' + d))
                }
                ch == '.' || ch == ',' || ch == '\u066B' -> {
                    if (hasSep) return null
                    hasSep = true; sb.append('.')
                }
                ch == ' ' || ch == '\u00A0' || ch == '\u202F' || ch == '\u066C' -> Unit
                else -> return null
            }
        }
        return sb.toString()
    }

    fun filter(previous: String, proposed: String): String = normalize(proposed) ?: previous

    fun parse(text: String): java.math.BigDecimal? {
        val n = normalize(text) ?: return null
        if (n.isEmpty() || n == ".") return null
        return java.math.BigDecimal(n)
    }
}
