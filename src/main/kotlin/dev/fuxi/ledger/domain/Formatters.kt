package dev.fuxi.ledger.domain

import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

fun BigDecimal.toCurrency(currency: Currency): String {
    val formatter = NumberFormat.getCurrencyInstance(currency.locale)
    return formatter
        .format(this)
        .replace('\u00A0', ' ')
        .replace('\u202F', ' ')
}

fun LocalDate.toFormattedDate(currency: Currency): String {
    val pattern =
        when (currency) {
            Currency.USD -> "MM/dd/yyyy"
            Currency.BRL, Currency.EUR, Currency.GBP -> "dd/MM/yyyy"
        }
    return format(DateTimeFormatter.ofPattern(pattern))
}
