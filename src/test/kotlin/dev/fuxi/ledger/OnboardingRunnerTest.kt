package dev.fuxi.ledger

import dev.fuxi.ledger.cli.ConsoleIO
import dev.fuxi.ledger.cli.OnboardingRunner
import dev.fuxi.ledger.domain.Currency
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class OnboardingRunnerTest {
    @Test
    fun `selects currency by numeric choice`() {
        val io = mockk<ConsoleIO>(relaxed = true)
        every { io.readLine() } returns "1"

        val selected = OnboardingRunner(io).promptCurrency()

        assertEquals(Currency.BRL, selected)
        verify { io.println(match { it.contains("BRL") }) }
        verify { io.println(match { it.contains("EUR") }) }
        verify { io.println(match { it.contains("GBP") }) }
        verify { io.println(match { it.contains("USD") }) }
    }

    @Test
    fun `selects currency by case-insensitive code`() {
        val io = mockk<ConsoleIO>(relaxed = true)
        every { io.readLine() } returns "usd"

        val selected = OnboardingRunner(io).promptCurrency()

        assertEquals(Currency.USD, selected)
    }

    @Test
    fun `retries on invalid input until valid selection is provided`() {
        val io = mockk<ConsoleIO>(relaxed = true)
        every { io.readLine() } returnsMany listOf("9", "BTC", "2")

        val selected = OnboardingRunner(io).promptCurrency()

        assertEquals(Currency.EUR, selected)
        verify(exactly = 2) { io.println(match { it.contains("Invalid") }) }
    }

    @Test
    fun `returns null on EOF without looping infinitely`() {
        val io = mockk<ConsoleIO>(relaxed = true)
        every { io.readLine() } returns null

        val selected = OnboardingRunner(io).promptCurrency()

        assertNull(selected)
    }
}
