package dev.fuxi.ledger.cli

import dev.fuxi.ledger.domain.Currency

class OnboardingRunner(
    private val io: ConsoleIO,
) {
    fun promptCurrency(): Currency? {
        io.println("Welcome to kotlin-cli-ledger! Select your display currency:")
        Currency.entries.forEachIndexed { index, currency ->
            io.println("  ${index + 1}) ${currency.code} (${currency.symbol}) - ${currency.displayName}")
        }
        while (true) {
            io.println("Enter choice (1-${Currency.entries.size} or currency code):")
            val input = io.readLine() ?: return null
            val selected = Currency.fromSelection(input)
            if (selected != null) {
                return selected
            }
            io.println("Invalid selection '$input'. Choose 1-4 or BRL, EUR, GBP, USD.")
        }
    }
}
