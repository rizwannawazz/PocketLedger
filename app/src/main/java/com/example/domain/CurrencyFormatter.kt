package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Decimal-safe monetary utilities for PKR.
 * All persisted values are stored as exact integer paisa (1 PKR = 100 paisa)
 * using BigDecimal during parsing/formatting to avoid floating-point drift.
 */
object CurrencyFormatter {
    private val symbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
        decimalSeparator = '.'
    }
    private val wholeFormatter = DecimalFormat("#,##0", symbols)
    private val decimalFormatter = DecimalFormat("#,##0.00", symbols)

    fun pkrToPaisa(pkrAmount: Long): Long = pkrAmount * 100L

    fun parsePkrToPaisa(raw: String): Long? {
        val cleaned = raw.trim()
            .replace(",", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("PKR", "", ignoreCase = true)
            .trim()
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            if (bd <= BigDecimal.ZERO) return null
            bd.multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun formatPkr(paisa: Long, masked: Boolean = false): String {
        if (masked) return "Rs. ••••••"
        val isNegative = paisa < 0L
        val absPaisa = kotlin.math.abs(paisa)
        val whole = absPaisa / 100L
        val remainder = absPaisa % 100L
        val formattedNumber = if (remainder == 0L) {
            wholeFormatter.format(whole)
        } else {
            val bd = BigDecimal(absPaisa).divide(BigDecimal(100), 2, RoundingMode.HALF_UP)
            decimalFormatter.format(bd)
        }
        return if (isNegative) "-Rs. $formattedNumber" else "Rs. $formattedNumber"
    }

    fun formatCompactSignedPkr(paisa: Long, positive: Boolean, masked: Boolean = false): String {
        if (masked) return "Rs. ••••"
        val prefix = if (positive) "+" else "-"
        return "$prefix${formatPkr(kotlin.math.abs(paisa))}"
    }

    fun paisaToEditableString(paisa: Long): String {
        val whole = paisa / 100L
        val remainder = paisa % 100L
        return if (remainder == 0L) {
            whole.toString()
        } else {
            BigDecimal(paisa).divide(BigDecimal(100), 2, RoundingMode.HALF_UP).toPlainString()
        }
    }
}

object DateTimeFormatterUtil {
    private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
    private val shortDateFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
    private val fileTimestampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun formatDateTime(epochMillis: Long): String = dateTimeFormat.format(Date(epochMillis))

    fun formatShortDate(epochMillis: Long): String = shortDateFormat.format(Date(epochMillis))

    fun formatFileTimestamp(epochMillis: Long = System.currentTimeMillis()): String =
        fileTimestampFormat.format(Date(epochMillis))
}
