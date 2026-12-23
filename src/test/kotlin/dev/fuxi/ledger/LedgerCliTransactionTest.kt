package dev.fuxi.ledger

import dev.fuxi.ledger.cli.LedgerCli
import dev.fuxi.ledger.domain.CommandResult
import dev.fuxi.ledger.domain.LedgerState
import dev.fuxi.ledger.domain.TransactionType
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class LedgerCliTransactionTest {
    @TempDir
    lateinit var tempDir: Path

    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC)
    private val json = Json { prettyPrint = true }

    private fun initializedCli(dataFile: Path): LedgerCli =
        LedgerCli(defaultDataFile = dataFile, clock = fixedClock).also { cli ->
            val initResult = cli.run(listOf("init", "--currency", "BRL"))
            assertTrue(initResult is CommandResult.Success)
        }

    @Test
    fun `tx add records income and expense with exact BigDecimal and defaults`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedCli(dataFile)

        val income =
            cli.run(
                listOf(
                    "tx",
                    "add",
                    "--type",
                    "income",
                    "--amount",
                    "2500.50",
                    "--category",
                    "Salary",
                    "--desc",
                    "Monthly salary",
                    "--date",
                    "2026-12-01",
                ),
            )
        val expense =
            cli.run(
                listOf(
                    "tx",
                    "add",
                    "--type",
                    "expense",
                    "--amount",
                    "45.90",
                    "--desc",
                    "Lunch",
                ),
            )

        assertTrue(income is CommandResult.Success, "Expected Success but got $income")
        assertTrue(expense is CommandResult.Success, "Expected Success but got $expense")

        val state = json.decodeFromString<LedgerState>(Files.readString(dataFile))
        assertEquals(2, state.transactions.size)
        assertEquals(TransactionType.INCOME, state.transactions[0].type)
        assertEquals(BigDecimal("2500.50"), state.transactions[0].amount)
        assertEquals(LocalDate.of(2026, 12, 1), state.transactions[0].date)

        assertEquals(TransactionType.EXPENSE, state.transactions[1].type)
        assertEquals("General", state.transactions[1].category)
        assertEquals(LocalDate.of(2026, 12, 22), state.transactions[1].date)
    }

    @Test
    fun `tx add rejects non-positive amounts, invalid types, blank desc, and bad dates`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedCli(dataFile)

        val invalidCases =
            listOf(
                listOf("tx", "add", "--type", "expense", "--amount", "0", "--desc", "Zero"),
                listOf("tx", "add", "--type", "expense", "--amount", "-10.00", "--desc", "Neg"),
                listOf("tx", "add", "--type", "expense", "--amount", "abc", "--desc", "NaN"),
                listOf("tx", "add", "--type", "transfer", "--amount", "10", "--desc", "Bad"),
                listOf("tx", "add", "--type", "expense", "--amount", "10", "--desc", "  "),
                listOf("tx", "add", "--type", "expense", "--amount", "10", "--desc", "Ok", "--date", "22/12/2026"),
            )
        invalidCases.forEach { args ->
            assertTrue(cli.run(args) is CommandResult.Failure.ValidationError, "Expected ValidationError for $args")
        }
    }

    @Test
    fun `tx list filters by type, case-insensitive category, and month with formatted currency`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedCli(dataFile)
        cli.run(
            listOf(
                "tx",
                "add",
                "--type",
                "income",
                "--amount",
                "2500.50",
                "--category",
                "Salary",
                "--desc",
                "Monthly salary",
                "--date",
                "2026-12-01",
            ),
        )
        cli.run(
            listOf("tx", "add", "--type", "expense", "--amount", "45.90", "--category", "Food", "--desc", "Lunch", "--date", "2026-12-10"),
        )
        cli.run(
            listOf(
                "tx",
                "add",
                "--type",
                "expense",
                "--amount",
                "120.00",
                "--category",
                "Food",
                "--desc",
                "November groceries",
                "--date",
                "2026-11-15",
            ),
        )

        val expenses = cli.run(listOf("tx", "list", "--type", "expense")) as CommandResult.Success
        assertTrue(expenses.message.contains("Lunch"))
        assertTrue(!expenses.message.contains("Monthly salary"))

        val salary = cli.run(listOf("tx", "list", "--category", "salary")) as CommandResult.Success
        assertTrue(salary.message.contains("Monthly salary"))
        assertTrue(salary.message.contains("R$"))
        assertTrue(salary.message.contains("2.500,50"))

        val dec = cli.run(listOf("tx", "list", "--month", "2026-12")) as CommandResult.Success
        assertTrue(dec.message.contains("Lunch"))
        assertTrue(!dec.message.contains("November groceries"))
    }

    @Test
    fun `tx rm deletes transaction without reusing its ID`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedCli(dataFile)
        cli.run(listOf("tx", "add", "--type", "expense", "--amount", "10.00", "--desc", "Coffee"))
        cli.run(listOf("tx", "add", "--type", "expense", "--amount", "20.00", "--desc", "Book"))

        val rmResult = cli.run(listOf("tx", "rm", "1"))
        assertTrue(rmResult is CommandResult.Success)

        cli.run(listOf("tx", "add", "--type", "income", "--amount", "100.00", "--desc", "Refund"))
        val state = json.decodeFromString<LedgerState>(Files.readString(dataFile))
        assertEquals(listOf(2, 3), state.transactions.map { it.id })
        assertEquals(4, state.nextTransactionId)

        assertEquals(CommandResult.Failure.TransactionNotFound(99), cli.run(listOf("tx", "rm", "99")))
    }
}
