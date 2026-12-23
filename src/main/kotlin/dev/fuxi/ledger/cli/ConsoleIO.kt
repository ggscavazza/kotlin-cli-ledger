package dev.fuxi.ledger.cli

interface ConsoleIO {
    val isInteractive: Boolean

    fun println(message: String)

    fun readLine(): String?
}

class SystemConsoleIO : ConsoleIO {
    override val isInteractive: Boolean
        get() = System.console() != null

    override fun println(message: String) {
        kotlin.io.println(message)
    }

    override fun readLine(): String? = readlnOrNull()
}
