package com.upiicsa.contafacil

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

object Money {
    private val currencyFormatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-MX"))

    fun format(cents: Long): String = currencyFormatter.format(BigDecimal.valueOf(cents, 2))

    fun parseToCents(raw: String): Long? {
        var cleaned = raw.trim().replace("$", "").replace(" ", "")
        if (cleaned.contains(',') && cleaned.contains('.')) {
            cleaned = if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(',', '.')
            } else {
                cleaned.replace(",", "")
            }
        } else if (cleaned.contains(',')) {
            val parts = cleaned.split(',')
            cleaned = if (parts.size == 2 && parts[1].length in 1..2) {
                parts[0] + "." + parts[1]
            } else {
                cleaned.replace(",", "")
            }
        }
        if (!Regex("^\\d+(\\.\\d{1,2})?$").matches(cleaned)) return null
        return try {
            val value = BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP)
            if (value <= BigDecimal.ZERO || value > BigDecimal("999999999999.99")) return null
            value.movePointRight(2).longValueExact()
        } catch (_: Exception) {
            null
        }
    }
}
