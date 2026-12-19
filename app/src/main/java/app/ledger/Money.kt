package app.ledger

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** All amounts are stored as integer paise ("minor units") to avoid floating point errors. */
object Money {
    fun format(minor: Long): String {
        val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN")).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val sign = if (minor < 0) "-" else ""
        return sign + "₹" + nf.format(kotlin.math.abs(minor) / 100.0)
    }

    /** Parses user/SMS text such as "1,299.50" into paise. Returns null if invalid or not positive. */
    fun parse(text: String): Long? {
        val cleaned = text.replace(",", "").trim()
        if (cleaned.isEmpty()) return null
        return try {
            BigDecimal(cleaned).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong().takeIf { it > 0 }
        } catch (e: NumberFormatException) {
            null
        }
    }

    fun toInput(minor: Long): String =
        BigDecimal(minor).movePointLeft(2).setScale(2).toPlainString()
}
