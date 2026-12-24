package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

object BanglaFormat {
    private val enToBnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    private val bnMonths = arrayOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    )

    private val dateKeyFormatter: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    private val timeFormatter: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
        SimpleDateFormat("hh:mm a", Locale.US)
    }

    fun toBanglaDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(enToBnDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toEnglishDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val idx = enToBnDigits.indexOf(ch)
            if (idx >= 0) sb.append(('0' + idx)) else sb.append(ch)
        }
        return sb.toString()
    }

    /** Formats an integer using Bangladeshi/Indian grouping: 1,25,000 */
    fun formatInteger(value: Long, banglaDigits: Boolean = true): String {
        val negative = value < 0
        val digits = abs(value).toString()
        val grouped = if (digits.length <= 3) {
            digits
        } else {
            val lastThree = digits.takeLast(3)
            val rest = digits.dropLast(3)
            val restGrouped = rest.reversed().chunked(2).joinToString(",").reversed()
            "$restGrouped,$lastThree"
        }
        val result = if (negative) "-$grouped" else grouped
        return if (banglaDigits) toBanglaDigits(result) else result
    }

    fun formatInteger(value: Int, banglaDigits: Boolean = true): String =
        formatInteger(value.toLong(), banglaDigits)

    /** Formats Bangladeshi Taka currency: ৳১,২৫,০০০ or ৳১,২৫০.৫০ */
    fun formatTaka(
        amount: Double,
        showDecimalsIfNeeded: Boolean = false,
        banglaDigits: Boolean = true,
    ): String {
        val negative = amount < -0.004
        val absAmount = abs(amount)
        val roundedTwo = (absAmount * 100.0).roundToLong()
        val whole = roundedTwo / 100
        val frac = (roundedTwo % 100).toInt()
        val wholeFormatted = formatInteger(whole, banglaDigits = false)
        val raw = if (showDecimalsIfNeeded && frac != 0) {
            val fracStr = frac.toString().padStart(2, '0').trimEnd('0')
            "$wholeFormatted.$fracStr"
        } else if (showDecimalsIfNeeded) {
            wholeFormatted
        } else {
            formatInteger(absAmount.roundToLong(), banglaDigits = false)
        }
        val signed = if (negative) "-৳$raw" else "৳$raw"
        return if (banglaDigits) toBanglaDigits(signed) else signed
    }

    fun formatUnitPrice(price: Double, banglaDigits: Boolean = true): String {
        val rounded = (price * 100.0).roundToLong()
        val whole = rounded / 100
        val frac = (rounded % 100).toInt()
        val raw = if (frac == 0) {
            formatInteger(whole, banglaDigits = false)
        } else {
            val fracStr = frac.toString().padStart(2, '0').trimEnd('0')
            "${formatInteger(whole, banglaDigits = false)}.$fracStr"
        }
        val text = "৳$raw"
        return if (banglaDigits) toBanglaDigits(text) else text
    }

    fun formatDecimalPlain(value: Double): String {
        val rounded = (value * 100.0).roundToLong()
        val whole = rounded / 100
        val frac = (rounded % 100).toInt()
        return if (frac == 0) whole.toString() else "$whole.${frac.toString().padStart(2, '0').trimEnd('0')}"
    }

    fun parseNumber(input: String): Double {
        val normalized = toEnglishDigits(input).replace(",", "").trim()
        return normalized.toDoubleOrNull() ?: 0.0
    }

    fun parseInt(input: String): Int {
        val normalized = toEnglishDigits(input).replace(",", "").trim()
        return normalized.toIntOrNull() ?: 0
    }

    fun todayKey(): String = dateKeyFromMillis(System.currentTimeMillis())

    fun yesterdayKey(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return dateKeyFromMillis(cal.timeInMillis)
    }

    fun currentMonthPrefix(): String = todayKey().take(7) // yyyy-MM

    fun currentYearPrefix(): String = todayKey().take(4) // yyyy

    fun dateKeyFromMillis(millis: Long): String {
        return dateKeyFormatter.get()!!.format(Date(millis))
    }

    fun millisFromDateKey(dateKey: String): Long {
        return try {
            dateKeyFormatter.get()!!.parse(dateKey)?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    /** Formats yyyy-MM-dd -> ২৪-১২-২০২৬ */
    fun formatDateKey(dateKey: String, banglaDigits: Boolean = true): String {
        val parts = dateKey.split("-")
        val raw = if (parts.size == 3) "${parts[2]}-${parts[1]}-${parts[0]}" else dateKey
        return if (banglaDigits) toBanglaDigits(raw) else raw
    }

    fun formatDateTime(millis: Long, banglaDigits: Boolean = true): String {
        val dateKey = dateKeyFromMillis(millis)
        val timeRaw = timeFormatter.get()!!.format(Date(millis))
            .replace("AM", "পূর্বাহ্ণ")
            .replace("PM", "অপরাহ্ণ")
        val datePart = formatDateKey(dateKey, banglaDigits)
        val timePart = if (banglaDigits) toBanglaDigits(timeRaw) else timeRaw
        return "$datePart, $timePart"
    }

    fun formatMonthYear(monthPrefix: String, banglaDigits: Boolean = true): String {
        val parts = monthPrefix.split("-")
        if (parts.size != 2) return monthPrefix
        val year = parts[0]
        val monthIndex = (parts[1].toIntOrNull() ?: 1).coerceIn(1, 12) - 1
        val yrDisplay = if (banglaDigits) toBanglaDigits(year) else year
        return "${bnMonths[monthIndex]} $yrDisplay"
    }

    fun generateTxCode(prefix: String, dateKey: String): String {
        val compactDate = dateKey.replace("-", "").takeLast(6)
        val suffix = UUID.randomUUID().toString().replace("-", "").take(4).uppercase(Locale.US)
        return "$prefix-$compactDate-$suffix"
    }

    fun monthStartKey(year: Int, monthOneBased: Int): String =
        String.format(Locale.US, "%04d-%02d-01", year, monthOneBased)
}
