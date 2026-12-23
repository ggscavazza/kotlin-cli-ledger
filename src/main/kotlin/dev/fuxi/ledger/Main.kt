package dev.fuxi.ledger

import dev.fuxi.ledger.cli.LedgerCli
import dev.fuxi.ledger.domain.CommandResult
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    val result = LedgerCli().run(args.toList())
    when (result) {
        is CommandResult.Success -> println(result.message)
        is CommandResult.Failure -> {
            System.err.println(result.message)
            exitProcess(1)
        }
    }
}
