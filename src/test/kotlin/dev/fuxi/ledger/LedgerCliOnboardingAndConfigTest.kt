package dev.fuxi.ledger

import dev.fuxi.ledger.cli.ConsoleIO
import dev.fuxi.ledger.cli.LedgerCli
import dev.fuxi.ledger.domain.CommandResult
import dev.fuxi.ledger.domain.Currency
import dev.fuxi.ledger.domain.LedgerState
import dev.fuxi.ledger.domain.Transaction
import dev.fuxi.ledger.domain.TransactionType
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

class LedgerCliOnboardingAndConfigTest {
    @TempDir
    lateinit var tempDir: Path

    private val json = Json { prettyPrint = true }

    @Test
    fun `init with --currency persists selected currency to JSON file`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = LedgerCli(defaultDataFile = dataFile)

        val result = cli.run(listOf("init", "--currency", "BRL", "--data-file", dataFile.toString()))

        assertTrue(result is CommandResult.Success, "Expected Success but got $result")
        assertTrue(Files.exists(dataFile))
        val state = json.decodeFromString<LedgerState>(Files.readString(dataFile))
        assertEquals(Currency.BRL, state.currency)
    }

    @Test
    fun `init without --currency in interactive mode runs onboarding and persists choice`() {
        val dataFile = tempDir.resolve("ledger.json")
        val io = mockk<ConsoleIO>(relaxed = true)
        every { io.isInteractive } returns true
        every { io.readLine() } returns "3"

        val cli = LedgerCli(defaultDataFile = dataFile, io = io)
        val result = cli.run(listOf("init"))

        assertTrue(result is CommandResult.Success, "Expected Success but got $result")
        val state = json.decodeFromString<LedgerState>(Files.readString(dataFile))
        assertEquals(Currency.GBP, state.currency)
    }

    @Test
    fun `init without --currency in non-interactive mode fails with ValidationError without blocking`() {
        val dataFile = tempDir.resolve("ledger.json")
        val io = mockk<ConsoleIO>(relaxed = true)
        every { io.isInteractive } returns false

        val cli = LedgerCli(defaultDataFile = dataFile, io = io)
        val result = cli.run(listOf("init"))

        assertTrue(result is CommandResult.Failure.ValidationError, "Expected ValidationError but got $result")
    }

    @Test
    fun `config currency updates freely when no transactions exist`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = LedgerCli(defaultDataFile = dataFile)
        cli.run(listOf("init", "--currency", "BRL"))

        val result = cli.run(listOf("config", "currency", "EUR"))

        assertTrue(result is CommandResult.Success, "Expected Success but got $result")
        val state = json.decodeFromString<LedgerState>(Files.readString(dataFile))
        assertEquals(Currency.EUR, state.currency)
    }

    @Test
    fun `config currency requires --force when transactions already exist`() {
        val dataFile = tempDir.resolve("ledger.json")
        val initialState =
            LedgerState(
                currency = Currency.BRL,
                transactions =
                    listOf(
                        Transaction(
                            id = 1,
                            type = TransactionType.EXPENSE,
                            amount = BigDecimal("50.00"),
                            category = "Food",
                            description = "Lunch",
                            date = LocalDate.of(2026, 12, 22),
                        ),
                    ),
                nextTransactionId = 2,
            )
        Files.writeString(dataFile, json.encodeToString(initialState))

        val cli = LedgerCli(defaultDataFile = dataFile)
        val blocked = cli.run(listOf("config", "currency", "USD"))
        assertTrue(blocked is CommandResult.Failure.CurrencyChangeRequiresForce, "Expected CurrencyChangeRequiresForce but got $blocked")

        val stateAfterBlocked = json.decodeFromString<LedgerState>(Files.readString(dataFile))
        assertEquals(Currency.BRL, stateAfterBlocked.currency)

        val forced = cli.run(listOf("config", "currency", "USD", "--force"))
        assertTrue(forced is CommandResult.Success, "Expected Success with --force but got $forced")
        val stateAfterForce = json.decodeFromString<LedgerState>(Files.readString(dataFile))
        assertEquals(Currency.USD, stateAfterForce.currency)
    }

    @Test
    fun `LEDGER_DATA_FILE env var is used when --data-file is omitted`() {
        val envFile = tempDir.resolve("env-ledger.json")
        val fallbackFile = tempDir.resolve("fallback.json")
        val cli =
            LedgerCli(
                defaultDataFile = fallbackFile,
                envProvider = { key -> if (key == "LEDGER_DATA_FILE") envFile.toString() else null },
            )

        val result = cli.run(listOf("init", "--currency", "USD"))

        assertTrue(result is CommandResult.Success)
        assertTrue(Files.exists(envFile))
        assertTrue(!Files.exists(fallbackFile))
    }

    @Test
    fun `corrupted JSON returns StorageError naming the file path without overwriting it`() {
        val dataFile = tempDir.resolve("corrupted.json")
        val rawCorrupted = "{ not valid json"
        Files.writeString(dataFile, rawCorrupted)

        val cli = LedgerCli(defaultDataFile = dataFile)
        val result = cli.run(listOf("config", "currency", "EUR"))

        assertTrue(result is CommandResult.Failure.StorageError, "Expected StorageError but got $result")
        assertTrue(result.message.contains(dataFile.toString()), "Error should mention file path: ${result.message}")
        assertEquals(rawCorrupted, Files.readString(dataFile))
    }
}
