package dev.fuxi.ledger

import dev.fuxi.ledger.cli.LedgerCli
import dev.fuxi.ledger.domain.CommandResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LedgerCliHelpTest {
    private val cli = LedgerCli()

    @Test
    fun `help command returns usage guide listing all subcommands`() {
        listOf(
            listOf("help"),
            listOf("--help"),
            listOf("-h"),
            emptyList(),
        ).forEach { args ->
            val result = cli.run(args)
            assertTrue(result is CommandResult.Success, "Expected Success for args=$args but got $result")
            val message = (result as CommandResult.Success).message
            assertTrue(message.contains("init"), "Usage should mention init")
            assertTrue(message.contains("config"), "Usage should mention config")
            assertTrue(message.contains("task"), "Usage should mention task")
            assertTrue(message.contains("tx"), "Usage should mention tx")
            assertTrue(message.contains("summary"), "Usage should mention summary")
        }
    }

    @Test
    fun `unknown command returns typed UnknownCommand failure suggesting help`() {
        val result = cli.run(listOf("unknown-cmd"))

        assertEquals(CommandResult.Failure.UnknownCommand("unknown-cmd"), result)
        val failure = result as CommandResult.Failure.UnknownCommand
        assertTrue(failure.message.contains("unknown-cmd"))
        assertTrue(failure.message.contains("help"))
    }
}
