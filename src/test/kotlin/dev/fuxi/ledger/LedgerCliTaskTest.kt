package dev.fuxi.ledger

import dev.fuxi.ledger.cli.LedgerCli
import dev.fuxi.ledger.domain.CommandResult
import dev.fuxi.ledger.domain.LedgerState
import dev.fuxi.ledger.domain.TaskStatus
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class LedgerCliTaskTest {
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
    fun `task add creates pending tasks with monotonic IDs and default General category`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedCli(dataFile)

        val first = cli.run(listOf("task", "add", "Study Kotlin", "--category", "Learning", "--due", "2026-12-30"))
        val second = cli.run(listOf("task", "add", "Buy coffee"))

        assertTrue(first is CommandResult.Success, "Expected Success but got $first")
        assertTrue(second is CommandResult.Success, "Expected Success but got $second")

        val state = json.decodeFromString<LedgerState>(Files.readString(dataFile))
        assertEquals(2, state.tasks.size)
        assertEquals(1, state.tasks[0].id)
        assertEquals("Learning", state.tasks[0].category)
        assertEquals(LocalDate.of(2026, 12, 30), state.tasks[0].dueDate)
        assertEquals(TaskStatus.PENDING, state.tasks[0].status)

        assertEquals(2, state.tasks[1].id)
        assertEquals("General", state.tasks[1].category)
        assertEquals(LocalDate.of(2026, 12, 22), state.tasks[1].createdAt)
    }

    @Test
    fun `task list filters by status, case-insensitive category, and month`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedCli(dataFile)
        cli.run(listOf("task", "add", "Study Kotlin", "--category", "Learning"))
        cli.run(listOf("task", "add", "Pay rent", "--category", "Bills"))
        cli.run(listOf("task", "done", "1"))

        val pendingOnly = cli.run(listOf("task", "list", "--status", "pending")) as CommandResult.Success
        assertTrue(pendingOnly.message.contains("Pay rent"))
        assertTrue(!pendingOnly.message.contains("Study Kotlin"))

        val learningOnly = cli.run(listOf("task", "list", "--category", "learning")) as CommandResult.Success
        assertTrue(learningOnly.message.contains("Study Kotlin"))
        assertTrue(!learningOnly.message.contains("Pay rent"))

        val decOnly = cli.run(listOf("task", "list", "--month", "2026-12")) as CommandResult.Success
        assertTrue(decOnly.message.contains("Study Kotlin"))
        assertTrue(decOnly.message.contains("Pay rent"))
    }

    @Test
    fun `task done transitions PENDING to DONE and rejects completing twice`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedCli(dataFile)
        cli.run(listOf("task", "add", "Write tests"))

        val doneResult = cli.run(listOf("task", "done", "1"))
        assertTrue(doneResult is CommandResult.Success)

        val state = json.decodeFromString<LedgerState>(Files.readString(dataFile))
        assertEquals(TaskStatus.DONE, state.tasks.single().status)
        assertEquals(LocalDate.of(2026, 12, 22), state.tasks.single().completedAt)

        val secondDone = cli.run(listOf("task", "done", "1"))
        assertEquals(CommandResult.Failure.TaskAlreadyCompleted(1), secondDone)
    }

    @Test
    fun `task rm removes task without ever reusing its ID`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedCli(dataFile)
        cli.run(listOf("task", "add", "First"))
        cli.run(listOf("task", "add", "Second"))

        val rmResult = cli.run(listOf("task", "rm", "2"))
        assertTrue(rmResult is CommandResult.Success)

        cli.run(listOf("task", "add", "Third"))
        val state = json.decodeFromString<LedgerState>(Files.readString(dataFile))
        assertEquals(listOf(1, 3), state.tasks.map { it.id })
        assertEquals(4, state.nextTaskId)

        assertEquals(CommandResult.Failure.TaskNotFound(99), cli.run(listOf("task", "done", "99")))
        assertEquals(CommandResult.Failure.TaskNotFound(99), cli.run(listOf("task", "rm", "99")))
    }

    @Test
    fun `task add rejects blank title or malformed due date`() {
        val dataFile = tempDir.resolve("ledger.json")
        val cli = initializedCli(dataFile)

        val blankTitle = cli.run(listOf("task", "add", "   "))
        assertTrue(blankTitle is CommandResult.Failure.ValidationError)

        val badDue = cli.run(listOf("task", "add", "Read docs", "--due", "30-12-2026"))
        assertTrue(badDue is CommandResult.Failure.ValidationError)
    }
}
