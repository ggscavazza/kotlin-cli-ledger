package dev.fuxi.ledger

import dev.fuxi.ledger.cli.LedgerCli
import dev.fuxi.ledger.domain.CommandResult
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class LedgerCliSummaryTest {
    @TempDir
    lateinit var tempDir: Path

    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC)

    private fun initializedUsdCli(dataFile: Path): LedgerCli =
        LedgerCli(defaultDataFile = dataFile, clock = fixedClock).also { cli ->
            assertTrue(cli.run(listOf("init", "--currency", "USD")) is CommandResult.Success)
        }

    @Test
    fun `summary computes exact BigDecimal income, expenses, and net balance`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedUsdCli(dataFile)
        cli.run(listOf("tx", "add", "--type", "income", "--amount", "100.10", "--category", "Work", "--desc", "A", "--date", "2026-12-01"))
        cli.run(listOf("tx", "add", "--type", "income", "--amount", "200.20", "--category", "Work", "--desc", "B", "--date", "2026-12-05"))
        cli.run(listOf("tx", "add", "--type", "expense", "--amount", "50.05", "--category", "Food", "--desc", "C", "--date", "2026-12-08"))
        cli.run(listOf("tx", "add", "--type", "expense", "--amount", "25.10", "--category", "Food", "--desc", "D", "--date", "2026-12-10"))

        val summary = cli.run(listOf("summary")) as CommandResult.Success

        assertTrue(summary.message.contains("$300.30"), "Expected $300.30 in:\n${summary.message}")
        assertTrue(summary.message.contains("$75.15"), "Expected $75.15 in:\n${summary.message}")
        assertTrue(summary.message.contains("$225.15"), "Expected $225.15 in:\n${summary.message}")
    }

    @Test
    fun `summary filters by month and case-insensitive category`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedUsdCli(dataFile)
        cli.run(
            listOf(
                "tx",
                "add",
                "--type",
                "income",
                "--amount",
                "500.00",
                "--category",
                "Salary",
                "--desc",
                "Dec",
                "--date",
                "2026-12-01",
            ),
        )
        cli.run(
            listOf(
                "tx",
                "add",
                "--type",
                "expense",
                "--amount",
                "80.00",
                "--category",
                "Food",
                "--desc",
                "Dec Food",
                "--date",
                "2026-12-03",
            ),
        )
        cli.run(
            listOf(
                "tx",
                "add",
                "--type",
                "expense",
                "--amount",
                "200.00",
                "--category",
                "Food",
                "--desc",
                "Nov Food",
                "--date",
                "2026-11-20",
            ),
        )

        val decSummary = cli.run(listOf("summary", "--month", "2026-12")) as CommandResult.Success
        assertTrue(decSummary.message.contains("$500.00"))
        assertTrue(decSummary.message.contains("$80.00"))
        assertTrue(decSummary.message.contains("$420.00"))

        val foodSummary = cli.run(listOf("summary", "--category", "food")) as CommandResult.Success
        assertTrue(foodSummary.message.contains("$0.00"))
        assertTrue(foodSummary.message.contains("$280.00"))
    }

    @Test
    fun `summary on empty result returns zero totals and rejects invalid month`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedUsdCli(dataFile)

        val emptySummary = cli.run(listOf("summary")) as CommandResult.Success
        assertTrue(emptySummary.message.contains("$0.00"))

        val badMonth = cli.run(listOf("summary", "--month", "12-2026"))
        assertTrue(badMonth is CommandResult.Failure.ValidationError)
    }
}
