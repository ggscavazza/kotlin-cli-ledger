package dev.fuxi.ledger

import dev.fuxi.ledger.domain.Currency
import dev.fuxi.ledger.domain.toCurrency
import dev.fuxi.ledger.domain.toFormattedDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate

class FormattersTest {
    @Test
    fun `BigDecimal toCurrency formats BRL, EUR, GBP, and USD accurately`() {
        val amount = BigDecimal("1234.50")

        val brl = amount.toCurrency(Currency.BRL)
        assertTrue(brl.contains("R$"), "Expected R$ in '$brl'")
        assertTrue(brl.contains("1.234,50"), "Expected 1.234,50 in '$brl'")

        val eur = amount.toCurrency(Currency.EUR)
        assertTrue(eur.contains("€"), "Expected € in '$eur'")
        assertTrue(eur.contains("1.234,50") || eur.contains("1 234,50") || eur.contains("1,234.50"), "Unexpected EUR format: '$eur'")

        val gbp = amount.toCurrency(Currency.GBP)
        assertTrue(gbp.contains("£"), "Expected £ in '$gbp'")
        assertTrue(gbp.contains("1,234.50"), "Expected 1,234.50 in '$gbp'")

        val usd = amount.toCurrency(Currency.USD)
        assertTrue(usd.contains("$"), "Expected $ in '$usd'")
        assertTrue(usd.contains("1,234.50"), "Expected 1,234.50 in '$usd'")
    }

    @Test
    fun `LocalDate toFormattedDate formats USD as MM-dd-yyyy and others as dd-MM-yyyy`() {
        val date = LocalDate.of(2026, 12, 22)

        assertEquals("22/12/2026", date.toFormattedDate(Currency.BRL))
        assertEquals("22/12/2026", date.toFormattedDate(Currency.EUR))
        assertEquals("22/12/2026", date.toFormattedDate(Currency.GBP))
        assertEquals("12/22/2026", date.toFormattedDate(Currency.USD))
    }
}
