package com.duyuni.app

import com.duyuni.app.model.DueState
import com.duyuni.app.util.AmountInput
import com.duyuni.app.util.AppStringsProvider
import com.duyuni.app.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class FormattersTest {

    @Test
    fun amountInput_commaDecimal_convertsToDotWithoutMultiplyingByTen() {
        assertEquals("1.5", AmountInput.normalize("1,5"))
        val parsed = AmountInput.parse("1,5")
        assertNotNull(parsed)
        assertEquals(0, BigDecimal("1.5").compareTo(parsed))
    }

    @Test
    fun amountInput_arabicAndPersianNumerals_parseAccurately() {
        assertEquals("123", AmountInput.normalize("١٢٣"))
        assertEquals("123.45", AmountInput.normalize("١٢٣٫٤٥"))
        assertEquals("123.45", AmountInput.normalize("١٢٣,٤٥"))
        assertEquals("908.5", AmountInput.normalize("۹۰۸.۵"))

        assertEquals(0, BigDecimal("123").compareTo(AmountInput.parse("١٢٣")))
        assertEquals(0, BigDecimal("123.45").compareTo(AmountInput.parse("١٢٣٫٤٥")))
        assertEquals(0, BigDecimal("123.45").compareTo(AmountInput.parse("١٢٣,٤٥")))
        assertEquals(0, BigDecimal("908.5").compareTo(AmountInput.parse("۹۰۸,۵")))
    }

    @Test
    fun amountInput_rejectsInvalidSeparatorsAndNonNumericCharacters() {
        assertNull(AmountInput.normalize("12.3.4,5"))
        assertNull(AmountInput.normalize("12.5,"))
        assertNull(AmountInput.normalize("-500abc"))
        assertNull(AmountInput.normalize("1,234.56"))
        assertEquals("1234.56", AmountInput.normalize("1 234.56"))
        assertEquals("1234.56", AmountInput.normalize("١٬٢٣٤٫٥٦"))
    }

    @Test
    fun amountInput_rejectsBlankAndStandaloneDot() {
        assertNull(AmountInput.parse(""))
        assertNull(AmountInput.parse("   "))
        assertNull(AmountInput.parse("."))
        assertNull(AmountInput.parse(","))
        assertNull(AmountInput.parse("abc"))
    }

    @Test
    fun formatEditableAmount_largeNumbersNeverEmitScientificNotation() {
        val largeDecimal = 12345678.5
        val formattedLargeDecimal = Formatters.formatEditableAmount(largeDecimal)
        assertEquals("12345678.5", formattedLargeDecimal)
        assertFalse(formattedLargeDecimal.contains('E', ignoreCase = true))

        val tenMillion = 10_000_000.0
        val formattedTenMillion = Formatters.formatEditableAmount(tenMillion)
        assertEquals("10000000", formattedTenMillion)
        assertFalse(formattedTenMillion.contains('E', ignoreCase = true))

        val hundredMillion = 100_000_000.25
        val formattedHundredMillion = Formatters.formatEditableAmount(hundredMillion)
        assertEquals("100000000.25", formattedHundredMillion)
        assertFalse(formattedHundredMillion.contains('E', ignoreCase = true))
    }

    @Test
    fun formatEditableAmount_handlesZeroDecimalsAndNonFiniteValues() {
        assertEquals("0", Formatters.formatEditableAmount(0.0))
        assertEquals("0", Formatters.formatEditableAmount(BigDecimal("0.00")))
        assertEquals("150", Formatters.formatEditableAmount(150.0))
        assertEquals("75.25", Formatters.formatEditableAmount(75.25))
        assertEquals("", Formatters.formatEditableAmount(Double.NaN))
        assertEquals("", Formatters.formatEditableAmount(Double.POSITIVE_INFINITY))
    }

    @Test
    fun formatEditableAmount_isLocaleIndependentUnderFrenchAndArabicLocales() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            assertEquals("12345678.5", Formatters.formatEditableAmount(12345678.5))
            assertEquals("50.25", Formatters.formatEditableAmount(BigDecimal("50.25")))

            Locale.setDefault(Locale("ar"))
            assertEquals("12345678.5", Formatters.formatEditableAmount(12345678.5))
            assertEquals("50.25", Formatters.formatEditableAmount(BigDecimal("50.25")))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun calculateDueState_europeParisSpringForwardDst_isNeverOffByOneDay() {
        val parisZone = ZoneId.of("Europe/Paris")
        // Spring-forward in France occurs on 2026-03-29 (a 23-hour day)
        val dayBeforeDst = LocalDate.of(2026, 3, 28)
        val dstDay = LocalDate.of(2026, 3, 29)
        val afterDst = LocalDate.of(2026, 3, 31)

        val dstDayDueMillis = ZonedDateTime.of(2026, 3, 29, 0, 30, 0, 0, parisZone)
            .toInstant()
            .toEpochMilli()
        val beforeDstDueMillis = ZonedDateTime.of(2026, 3, 28, 23, 30, 0, 0, parisZone)
            .toInstant()
            .toEpochMilli()
        val afterDstDueMillis = ZonedDateTime.of(2026, 3, 31, 14, 0, 0, 0, parisZone)
            .toInstant()
            .toEpochMilli()

        // 2026-03-28 -> 2026-03-29 across spring-forward (23h elapsed) must be UPCOMING 1 day, NOT 0 days
        assertEquals(
            Pair(DueState.UPCOMING, 1L),
            Formatters.calculateDueState(dstDayDueMillis, isPaid = false, zoneId = parisZone, today = dayBeforeDst)
        )

        // 2026-03-29 -> 2026-03-28 overdue across spring-forward must be OVERDUE 1 day, NOT 0 days
        assertEquals(
            Pair(DueState.OVERDUE, 1L),
            Formatters.calculateDueState(beforeDstDueMillis, isPaid = false, zoneId = parisZone, today = dstDay)
        )

        // Multi-day span across spring-forward (28th -> 31st) must be 3 days, not 2
        assertEquals(
            Pair(DueState.UPCOMING, 3L),
            Formatters.calculateDueState(afterDstDueMillis, isPaid = false, zoneId = parisZone, today = dayBeforeDst)
        )
        assertEquals(
            Pair(DueState.DUE_TODAY, 0L),
            Formatters.calculateDueState(afterDstDueMillis, isPaid = false, zoneId = parisZone, today = afterDst)
        )
    }

    @Test
    fun calculateDueState_europeParisFallBackDst_calculatesExactCalendarDays() {
        val parisZone = ZoneId.of("Europe/Paris")
        // Fall-back in France occurs on 2026-10-25 (a 25-hour day)
        val dayBeforeFallBack = LocalDate.of(2026, 10, 24)
        val fallBackDay = LocalDate.of(2026, 10, 25)
        val nextDay = LocalDate.of(2026, 10, 26)

        val fallBackMillis = ZonedDateTime.of(2026, 10, 25, 23, 0, 0, 0, parisZone)
            .toInstant()
            .toEpochMilli()
        val nextDayMillis = ZonedDateTime.of(2026, 10, 26, 1, 0, 0, 0, parisZone)
            .toInstant()
            .toEpochMilli()

        assertEquals(
            Pair(DueState.UPCOMING, 1L),
            Formatters.calculateDueState(fallBackMillis, isPaid = false, zoneId = parisZone, today = dayBeforeFallBack)
        )
        assertEquals(
            Pair(DueState.UPCOMING, 1L),
            Formatters.calculateDueState(nextDayMillis, isPaid = false, zoneId = parisZone, today = fallBackDay)
        )
        assertEquals(
            Pair(DueState.OVERDUE, 1L),
            Formatters.calculateDueState(fallBackMillis, isPaid = false, zoneId = parisZone, today = nextDay)
        )
        assertEquals(
            Pair(DueState.PAID, null),
            Formatters.calculateDueState(fallBackMillis, isPaid = true, zoneId = parisZone, today = nextDay)
        )
        assertEquals(
            Pair(DueState.NO_DUE_DATE, null),
            Formatters.calculateDueState(null, isPaid = false, zoneId = parisZone, today = nextDay)
        )
    }

    private fun typeSequentially(input: String): String =
        input.fold("") { current, ch -> AmountInput.filter(current, current + ch) }

    @Test
    fun amountInput_typingThreeDecimalsCapsAtTwoDecimalsWithout1000xBug() {
        assertEquals("0.50", typeSequentially("0.500"))
        assertEquals("0.50", AmountInput.filter("0.50", "0.500"))
        assertNull(AmountInput.normalize("0.500"))
        assertNull(AmountInput.parse("0.500"))

        val parsed = AmountInput.parse(typeSequentially("0.500"))
        assertNotNull(parsed)
        assertEquals(0, BigDecimal("0.50").compareTo(parsed))
    }

    @Test
    fun amountInput_typingCommaDecimalThreeDecimalsCapsAtTwoDecimals() {
        assertEquals("1.50", typeSequentially("1,500"))
        assertEquals("1.50", AmountInput.normalize("1,50"))
        assertEquals(0, BigDecimal("1.50").compareTo(AmountInput.parse("1,50")))
        assertNull(AmountInput.normalize("1,500"))
    }

    @Test
    fun amountInput_rejectsNegativeAndScientificNotationAndMultipleSeparators() {
        assertNull(AmountInput.normalize("-5"))
        assertNull(AmountInput.parse("-5"))
        assertEquals("10", AmountInput.filter("10", "-5"))

        assertNull(AmountInput.normalize("1e5"))
        assertNull(AmountInput.parse("1e5"))
        assertEquals("1", AmountInput.filter("1", "1e5"))

        assertNull(AmountInput.normalize("12.3.4"))
        assertNull(AmountInput.normalize("1.2,3"))
        assertNull(AmountInput.parse(""))
        assertNull(AmountInput.parse("."))
    }

    @Test
    fun amountInput_supportsArabicNumeralsSeparatorsAndDigitLimits() {
        assertEquals("123.45", AmountInput.normalize("١٢٣٫٤٥"))
        assertEquals("908.5", AmountInput.normalize("۹۰۸,۵"))
        assertEquals("1234.56", AmountInput.normalize("١٬٢٣٤٫٥٦"))
        assertEquals("1234.50", AmountInput.normalize("1 234.50"))

        val twelveDigits = "123456789012"
        assertEquals(twelveDigits, AmountInput.normalize(twelveDigits))
        assertNull(AmountInput.normalize("1234567890123"))

        assertEquals(
            "12.35",
            12.345.toBigDecimal().setScale(2, RoundingMode.HALF_UP).toPlainString()
        )
    }

    @Test
    fun getDueStatusText_usesWesternDigitsEvenUnderArabicLocale() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar", "DZ"))
            val arOverdue = Formatters.getDueStatusText(DueState.OVERDUE, 5L, null, AppStringsProvider.Arabic)
            val arUpcoming = Formatters.getDueStatusText(DueState.UPCOMING, 12L, null, AppStringsProvider.Arabic)
            val frUpcoming = Formatters.getDueStatusText(DueState.UPCOMING, 7L, null, AppStringsProvider.French)

            assertEquals("متأخر بـ 5 أيام", arOverdue)
            assertEquals("مستحق بعد 12 أيام", arUpcoming)
            assertEquals("Dû dans 7 jours", frUpcoming)
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun formatCurrency_isThreadSafeAcrossConcurrentThreads() {
        val inputs = listOf(
            0.5 to "0.5 DZD",
            42.0 to "42 DZD",
            1000.0 to "1,000 DZD",
            1234.5 to "1,234.5 DZD",
            999999.99 to "999,999.99 DZD"
        )
        val errors = java.util.concurrent.CopyOnWriteArrayList<Throwable>()
        val pool = java.util.concurrent.Executors.newFixedThreadPool(8)
        val futures = (0 until 8).map { threadIdx ->
            pool.submit {
                try {
                    repeat(500) { iter ->
                        val (value, expected) = inputs[(threadIdx + iter) % inputs.size]
                        val actual = Formatters.formatDzd(value, "en")
                        if (actual != expected) {
                            throw AssertionError("Expected '$expected' but got '$actual'")
                        }
                    }
                } catch (t: Throwable) {
                    errors.add(t)
                }
            }
        }
        futures.forEach { it.get() }
        pool.shutdown()
        assertEquals(emptyList<Throwable>(), errors.toList())
    }
}
