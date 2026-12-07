package com.duyuni.app.util

import com.duyuni.app.model.AppCurrency
import com.duyuni.app.model.DueState
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

object Formatters {

    // Ensures Western digits (0-9) even if system locale is Arabic
    private val decimalSymbols = DecimalFormatSymbols(Locale.US)
    private val dzdFormat = DecimalFormat("#,##0.##", decimalSymbols)
    private val dzdFormatZeroDecimals = DecimalFormat("#,##0", decimalSymbols)

    fun formatDzd(
        amount: Double,
        language: String = AppLanguageManager.currentLanguage.value
    ): String {
        return formatCurrency(amount, "DZD", language)
    }

    fun formatCurrency(
        amount: Double,
        currencyCode: String,
        language: String = AppLanguageManager.currentLanguage.value
    ): String {
        val hasDecimals = (amount % 1.0) != 0.0
        val formattedNumber = if (hasDecimals) {
            dzdFormat.format(amount)
        } else {
            dzdFormatZeroDecimals.format(amount)
        }
        val currency = AppCurrency.fromCode(currencyCode)
        val symbol = if (language == AppLanguageManager.LANG_ARABIC) currency.symbolAr else currency.symbolEn
        return "$formattedNumber $symbol"
    }

    fun maskIfHidden(formatted: String, isHidden: Boolean): String {
        return if (isHidden) "******" else formatted
    }

    fun formatDate(
        timestamp: Long,
        language: String = AppLanguageManager.currentLanguage.value
    ): String {
        val locale = when (language) {
            AppLanguageManager.LANG_FRENCH -> Locale.FRENCH
            AppLanguageManager.LANG_ARABIC -> Locale("ar")
            else -> Locale.US
        }
        val sdf = SimpleDateFormat("dd MMM yyyy", locale)
        val formatted = sdf.format(Date(timestamp))
        // Ensure any Eastern Arabic digits in date are converted to Western digits (0-9)
        return toWesternDigits(formatted)
    }

    fun formatShortDate(
        timestamp: Long,
        language: String = AppLanguageManager.currentLanguage.value
    ): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        return sdf.format(Date(timestamp))
    }

    fun toWesternDigits(input: String): String {
        val builder = java.lang.StringBuilder(input.length)
        for (char in input) {
            when (char) {
                '٠', '۰' -> builder.append('0')
                '١', '۱' -> builder.append('1')
                '٢', '۲' -> builder.append('2')
                '٣', '۳' -> builder.append('3')
                '٤', '۴' -> builder.append('4')
                '٥', '۵' -> builder.append('5')
                '٦', '۶' -> builder.append('6')
                '٧', '۷' -> builder.append('7')
                '٨', '۸' -> builder.append('8')
                '٩', '۹' -> builder.append('9')
                else -> builder.append(char)
            }
        }
        return builder.toString()
    }

    private val US_GROUPED_AMOUNT_REGEX = Regex("^\\d{1,3}(,\\d{3})+(\\.\\d+)?$")
    private val EU_GROUPED_AMOUNT_REGEX = Regex("^\\d{1,3}(\\.\\d{3})+(,\\d+)?$")

    fun sanitizeAmountInput(input: String): String {
        val western = toWesternDigits(input)
            .replace("\u066C", "") // Arabic thousands separator (٬)
            .replace("\\s+".toRegex(), "")

        val normalizedInput = when {
            US_GROUPED_AMOUNT_REGEX.matches(western) -> western.replace(",", "")
            EU_GROUPED_AMOUNT_REGEX.matches(western) -> western.replace(".", "").replace(',', '.')
            else -> western
        }

        val sb = java.lang.StringBuilder(normalizedInput.length)
        var hasDecimal = false
        for (char in normalizedInput) {
            when {
                char in '0'..'9' -> sb.append(char)
                (char == '.' || char == ',' || char == '\u066B') && !hasDecimal -> {
                    sb.append('.')
                    hasDecimal = true
                }
            }
        }
        return sb.toString()
    }

    fun parseAmount(input: String): BigDecimal? {
        val sanitized = sanitizeAmountInput(input)
        if (sanitized.isEmpty() || sanitized == ".") return null
        return try {
            val bd = BigDecimal(sanitized)
            val asDouble = bd.toDouble()
            if (asDouble.isNaN() || asDouble.isInfinite()) null else bd
        } catch (_: NumberFormatException) {
            null
        }
    }

    fun formatEditableAmount(amount: Double): String {
        if (amount.isNaN() || amount.isInfinite()) return ""
        return formatEditableAmount(BigDecimal.valueOf(amount))
    }

    fun formatEditableAmount(amount: BigDecimal): String {
        val stripped = amount.stripTrailingZeros()
        return if (stripped.compareTo(BigDecimal.ZERO) == 0) "0" else stripped.toPlainString()
    }

    fun normalizePhoneNumber(rawPhone: String): String {
        if (rawPhone.isBlank()) return ""
        // Remove spaces, hyphens, parentheses, dots
        var cleaned = rawPhone.replace(Regex("[\\s\\-\\(\\)\\.]"), "").trim()
        // If it starts with 00, replace with +
        if (cleaned.startsWith("00")) {
            cleaned = "+" + cleaned.substring(2)
        }
        return cleaned
    }

    fun calculateDueState(
        dueDate: Long?,
        isPaid: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): Pair<DueState, Long?> {
        if (isPaid) return Pair(DueState.PAID, null)
        if (dueDate == null) return Pair(DueState.NO_DUE_DATE, null)

        val dueLocalDate = Instant.ofEpochMilli(dueDate)
            .atZone(zoneId)
            .toLocalDate()
        val diffDays = ChronoUnit.DAYS.between(today, dueLocalDate)

        return when {
            diffDays < 0 -> Pair(DueState.OVERDUE, -diffDays)
            diffDays == 0L -> Pair(DueState.DUE_TODAY, 0L)
            else -> Pair(DueState.UPCOMING, diffDays)
        }
    }

    fun getDueStatusText(
        dueState: DueState,
        daysDiff: Long?,
        dueDate: Long?,
        strings: AppStrings = AppStringsProvider.get(AppLanguageManager.currentLanguage.value)
    ): String {
        return when (dueState) {
            DueState.PAID -> strings.paidInFull
            DueState.OVERDUE -> {
                val days = daysDiff ?: 0L
                if (days == 1L) {
                    strings.overdueByOneDay
                } else {
                    String.format(Locale.US, strings.overdueByDays, days)
                }
            }
            DueState.DUE_TODAY -> strings.dueToday
            DueState.UPCOMING -> {
                val days = daysDiff ?: 0L
                when (days) {
                    1L -> strings.dueTomorrow
                    else -> String.format(Locale.US, strings.dueInDays, days)
                }
            }
            DueState.NO_DUE_DATE -> strings.noDueDateSet
        }
    }

    fun formatTransactionCount(
        count: Int,
        language: String = AppLanguageManager.currentLanguage.value
    ): String {
        return when (language) {
            AppLanguageManager.LANG_ARABIC -> {
                when {
                    count == 0 -> "0 معاملة"
                    count == 1 -> "1 معاملة"
                    count == 2 -> "2 معاملتان"
                    count in 3..10 -> "$count معاملات"
                    else -> "$count معاملة"
                }
            }
            AppLanguageManager.LANG_FRENCH -> {
                if (count <= 1) "$count transaction" else "$count transactions"
            }
            else -> {
                if (count == 1) "$count transaction" else "$count transactions"
            }
        }
    }
}
