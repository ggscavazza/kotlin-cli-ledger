package dev.fuxi.ledger.cli

import dev.fuxi.ledger.domain.CommandResult
import dev.fuxi.ledger.domain.CompleteTaskResult
import dev.fuxi.ledger.domain.Currency
import dev.fuxi.ledger.domain.LedgerState
import dev.fuxi.ledger.domain.TaskStatus
import dev.fuxi.ledger.domain.TransactionType
import dev.fuxi.ledger.domain.addTask
import dev.fuxi.ledger.domain.addTransaction
import dev.fuxi.ledger.domain.calculateSummary
import dev.fuxi.ledger.domain.completeTask
import dev.fuxi.ledger.domain.listTasks
import dev.fuxi.ledger.domain.listTransactions
import dev.fuxi.ledger.domain.normalizeCategory
import dev.fuxi.ledger.domain.removeTask
import dev.fuxi.ledger.domain.removeTransaction
import dev.fuxi.ledger.domain.toCurrency
import dev.fuxi.ledger.domain.toFormattedDate
import dev.fuxi.ledger.persistence.JsonLedgerRepository
import dev.fuxi.ledger.persistence.LedgerRepository
import dev.fuxi.ledger.persistence.LoadResult
import dev.fuxi.ledger.persistence.SaveResult
import java.math.BigDecimal
import java.nio.file.Path
import java.nio.file.Paths
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeParseException

/**
 * Primary application seam for parsing and dispatching CLI commands.
 */
class LedgerCli(
    private val defaultDataFile: Path = defaultLedgerPath(),
    private val repository: LedgerRepository = JsonLedgerRepository(),
    private val io: ConsoleIO = SystemConsoleIO(),
    private val envProvider: (String) -> String? = System::getenv,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    fun run(args: List<String>): CommandResult {
        val parsed =
            parseGlobalOptions(args) ?: return CommandResult.Failure.ValidationError(
                "Missing value for --data-file.",
            )
        val (dataFile, remainingArgs) = parsed
        val command = remainingArgs.firstOrNull()?.lowercase()

        return when (command) {
            "help", "--help", "-h" -> CommandResult.Success(HELP_TEXT)
            null -> handleNoCommand(dataFile)
            "init" -> handleInit(dataFile, remainingArgs.drop(1))
            "config" -> handleConfig(dataFile, remainingArgs.drop(1))
            "task" -> handleTask(dataFile, remainingArgs.drop(1))
            "tx" -> handleTransaction(dataFile, remainingArgs.drop(1))
            "summary" -> handleSummary(dataFile, remainingArgs.drop(1))
            else -> CommandResult.Failure.UnknownCommand(remainingArgs.first())
        }
    }

    private fun handleNoCommand(dataFile: Path): CommandResult {
        if (!io.isInteractive) {
            return CommandResult.Success(HELP_TEXT)
        }
        return when (val load = repository.load(dataFile)) {
            is LoadResult.Loaded -> {
                if (load.state == null) {
                    runInteractiveOnboarding(dataFile)
                } else {
                    CommandResult.Success(HELP_TEXT)
                }
            }
            is LoadResult.Corrupted -> CommandResult.Failure.StorageError(load.path.toString(), load.reason)
            is LoadResult.IoError -> CommandResult.Failure.StorageError(load.path.toString(), load.reason)
        }
    }

    private fun handleInit(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val selectedCurrency =
            when (val currencyArg = extractFlagValue(args, "--currency")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError(
                        "Missing value for --currency. Supported: BRL, EUR, GBP, USD.",
                    )
                is FlagParseResult.Present -> {
                    Currency.fromCode(currencyArg.value)
                        ?: return CommandResult.Failure.ValidationError(
                            "Unsupported currency '${currencyArg.value}'. Supported: BRL, EUR, GBP, USD.",
                        )
                }
                FlagParseResult.Absent -> {
                    if (!io.isInteractive) {
                        return CommandResult.Failure.ValidationError(
                            "Non-interactive mode requires --currency <BRL|EUR|GBP|USD>.",
                        )
                    }
                    OnboardingRunner(io).promptCurrency()
                        ?: return CommandResult.Failure.OnboardingAborted
                }
            }

        return when (val load = repository.load(dataFile)) {
            is LoadResult.Corrupted -> CommandResult.Failure.StorageError(load.path.toString(), load.reason)
            is LoadResult.IoError -> CommandResult.Failure.StorageError(load.path.toString(), load.reason)
            is LoadResult.Loaded -> {
                val force = args.contains("--force")
                val existing = load.state
                if (existing != null && existing.transactions.isNotEmpty() && existing.currency != selectedCurrency && !force) {
                    return CommandResult.Failure.CurrencyChangeRequiresForce(existing.currency, selectedCurrency)
                }
                val newState = existing?.copy(currency = selectedCurrency) ?: LedgerState(currency = selectedCurrency)
                persist(dataFile, newState, "Ledger initialized with currency ${selectedCurrency.code} (${selectedCurrency.symbol}).")
            }
        }
    }

    private fun handleConfig(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        if (args.firstOrNull()?.lowercase() != "currency") {
            return CommandResult.Failure.ValidationError("Usage: ledger config currency <BRL|EUR|GBP|USD> [--force]")
        }
        val codeArg = args.getOrNull(1)
        val requested =
            Currency.fromCode(codeArg)
                ?: return CommandResult.Failure.ValidationError(
                    "Invalid or missing currency '${codeArg.orEmpty()}'. Supported: BRL, EUR, GBP, USD.",
                )
        val force = args.contains("--force")

        return when (val stateResult = loadExistingState(dataFile)) {
            is StateLoadOutcome.Error -> stateResult.failure
            is StateLoadOutcome.Ready -> {
                val current = stateResult.state
                if (current.transactions.isNotEmpty() && current.currency != requested && !force) {
                    return CommandResult.Failure.CurrencyChangeRequiresForce(current.currency, requested)
                }
                val updated = current.copy(currency = requested)
                persist(dataFile, updated, "Display currency updated to ${requested.code} (${requested.symbol}).")
            }
        }
    }

    private fun handleTask(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val sub = args.firstOrNull()?.lowercase()
        val tail = args.drop(1)
        return when (sub) {
            "add" -> handleTaskAdd(dataFile, tail)
            "list" -> handleTaskList(dataFile, tail)
            "done" -> handleTaskDone(dataFile, tail)
            "rm" -> handleTaskRemove(dataFile, tail)
            else ->
                CommandResult.Failure.ValidationError(
                    "Usage: ledger task <add|list|done|rm> [options]",
                )
        }
    }

    private fun handleTaskAdd(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val title =
            extractPositionalTitle(args)
                ?: return CommandResult.Failure.ValidationError("Task title cannot be blank.")
        val category =
            when (val flag = extractFlagValue(args, "--category")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --category.")
                FlagParseResult.Absent -> "General"
                is FlagParseResult.Present -> normalizeCategory(flag.value)
            }
        val dueDate =
            when (val flag = extractFlagValue(args, "--due")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --due (expected YYYY-MM-DD).")
                FlagParseResult.Absent -> null
                is FlagParseResult.Present ->
                    parseLocalDate(flag.value)
                        ?: return CommandResult.Failure.ValidationError(
                            "Invalid --due date '${flag.value}'. Expected ISO-8601 format YYYY-MM-DD.",
                        )
            }

        return when (val outcome = loadOrOnboard(dataFile)) {
            is StateLoadOutcome.Error -> outcome.failure
            is StateLoadOutcome.Ready -> {
                val today = LocalDate.now(clock)
                val (updatedState, created) = addTask(outcome.state, title, category, today, dueDate)
                val dueSuffix = created.dueDate?.let { " (due ${it.toFormattedDate(updatedState.currency)})" }.orEmpty()
                persist(
                    dataFile,
                    updatedState,
                    "Added task #${created.id}: ${created.title} [${created.category}]$dueSuffix",
                )
            }
        }
    }

    private fun handleTaskList(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val statusFilter =
            when (val flag = extractFlagValue(args, "--status")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --status (PENDING or DONE).")
                FlagParseResult.Absent -> null
                is FlagParseResult.Present ->
                    parseTaskStatus(flag.value)
                        ?: return CommandResult.Failure.ValidationError(
                            "Invalid --status '${flag.value}'. Use PENDING or DONE.",
                        )
            }
        val categoryFilter =
            when (val flag = extractFlagValue(args, "--category")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --category.")
                FlagParseResult.Absent -> null
                is FlagParseResult.Present -> flag.value
            }
        val monthFilter =
            when (val flag = extractFlagValue(args, "--month")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --month (expected YYYY-MM).")
                FlagParseResult.Absent -> null
                is FlagParseResult.Present ->
                    parseYearMonth(flag.value)
                        ?: return CommandResult.Failure.ValidationError(
                            "Invalid --month '${flag.value}'. Expected YYYY-MM.",
                        )
            }

        return when (val outcome = loadOrOnboard(dataFile)) {
            is StateLoadOutcome.Error -> outcome.failure
            is StateLoadOutcome.Ready -> {
                val state = outcome.state
                val matched = listTasks(state.tasks, statusFilter, categoryFilter, monthFilter)
                if (matched.isEmpty()) {
                    return CommandResult.Success("No tasks found.")
                }
                val lines =
                    matched.joinToString("\n") { task ->
                        val createdFormatted = task.createdAt.toFormattedDate(state.currency)
                        val duePart = task.dueDate?.let { " | due: ${it.toFormattedDate(state.currency)}" }.orEmpty()
                        "#${task.id} [${task.status}] ${task.title} (${task.category}) | created: $createdFormatted$duePart"
                    }
                CommandResult.Success(lines)
            }
        }
    }

    private fun handleTaskDone(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val id =
            args.firstOrNull()?.toIntOrNull()
                ?: return CommandResult.Failure.ValidationError("Usage: ledger task done <id>")
        return when (val outcome = loadOrOnboard(dataFile)) {
            is StateLoadOutcome.Error -> outcome.failure
            is StateLoadOutcome.Ready -> {
                when (val result = completeTask(outcome.state, id, LocalDate.now(clock))) {
                    is CompleteTaskResult.NotFound -> CommandResult.Failure.TaskNotFound(id)
                    is CompleteTaskResult.AlreadyCompleted -> CommandResult.Failure.TaskAlreadyCompleted(id)
                    is CompleteTaskResult.Updated ->
                        persist(dataFile, result.state, "Completed task #${result.task.id}: ${result.task.title}")
                }
            }
        }
    }

    private fun handleTaskRemove(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val id =
            args.firstOrNull()?.toIntOrNull()
                ?: return CommandResult.Failure.ValidationError("Usage: ledger task rm <id>")
        return when (val outcome = loadOrOnboard(dataFile)) {
            is StateLoadOutcome.Error -> outcome.failure
            is StateLoadOutcome.Ready -> {
                val updated =
                    removeTask(outcome.state, id)
                        ?: return CommandResult.Failure.TaskNotFound(id)
                persist(dataFile, updated, "Removed task #$id.")
            }
        }
    }

    private fun handleTransaction(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val sub = args.firstOrNull()?.lowercase()
        val tail = args.drop(1)
        return when (sub) {
            "add" -> handleTransactionAdd(dataFile, tail)
            "list" -> handleTransactionList(dataFile, tail)
            "rm" -> handleTransactionRemove(dataFile, tail)
            else ->
                CommandResult.Failure.ValidationError(
                    "Usage: ledger tx <add|list|rm> [options]",
                )
        }
    }

    private fun handleTransactionAdd(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val type =
            when (val flag = extractFlagValue(args, "--type")) {
                FlagParseResult.Absent, FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing --type <income|expense>.")
                is FlagParseResult.Present ->
                    parseTransactionType(flag.value)
                        ?: return CommandResult.Failure.ValidationError(
                            "Invalid --type '${flag.value}'. Use income or expense.",
                        )
            }
        val amount =
            when (val flag = extractFlagValue(args, "--amount")) {
                FlagParseResult.Absent, FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing --amount <positive number>.")
                is FlagParseResult.Present ->
                    parsePositiveAmount(flag.value)
                        ?: return CommandResult.Failure.ValidationError(
                            "Invalid --amount '${flag.value}'. Amount must be strictly greater than 0.",
                        )
            }
        val description =
            when (val flag = extractFlagValue(args, "--desc")) {
                FlagParseResult.Absent, FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing --desc <description>.")
                is FlagParseResult.Present ->
                    flag.value.trim().takeIf { it.isNotEmpty() }
                        ?: return CommandResult.Failure.ValidationError("Description cannot be blank.")
            }
        val category =
            when (val flag = extractFlagValue(args, "--category")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --category.")
                FlagParseResult.Absent -> "General"
                is FlagParseResult.Present -> normalizeCategory(flag.value)
            }
        val date =
            when (val flag = extractFlagValue(args, "--date")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --date (expected YYYY-MM-DD).")
                FlagParseResult.Absent -> LocalDate.now(clock)
                is FlagParseResult.Present ->
                    parseLocalDate(flag.value)
                        ?: return CommandResult.Failure.ValidationError(
                            "Invalid --date '${flag.value}'. Expected ISO-8601 format YYYY-MM-DD.",
                        )
            }

        return when (val outcome = loadOrOnboard(dataFile)) {
            is StateLoadOutcome.Error -> outcome.failure
            is StateLoadOutcome.Ready -> {
                val (updated, created) = addTransaction(outcome.state, type, amount, category, description, date)
                persist(
                    dataFile,
                    updated,
                    "Recorded ${created.type} #${created.id}: ${created.amount.toCurrency(updated.currency)} " +
                        "(${created.category}) - ${created.description} on ${created.date.toFormattedDate(updated.currency)}",
                )
            }
        }
    }

    private fun handleTransactionList(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val typeFilter =
            when (val flag = extractFlagValue(args, "--type")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --type (income or expense).")
                FlagParseResult.Absent -> null
                is FlagParseResult.Present ->
                    parseTransactionType(flag.value)
                        ?: return CommandResult.Failure.ValidationError(
                            "Invalid --type '${flag.value}'. Use income or expense.",
                        )
            }
        val categoryFilter =
            when (val flag = extractFlagValue(args, "--category")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --category.")
                FlagParseResult.Absent -> null
                is FlagParseResult.Present -> flag.value
            }
        val monthFilter =
            when (val flag = extractFlagValue(args, "--month")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --month (expected YYYY-MM).")
                FlagParseResult.Absent -> null
                is FlagParseResult.Present ->
                    parseYearMonth(flag.value)
                        ?: return CommandResult.Failure.ValidationError(
                            "Invalid --month '${flag.value}'. Expected YYYY-MM.",
                        )
            }

        return when (val outcome = loadOrOnboard(dataFile)) {
            is StateLoadOutcome.Error -> outcome.failure
            is StateLoadOutcome.Ready -> {
                val state = outcome.state
                val matched = listTransactions(state.transactions, typeFilter, categoryFilter, monthFilter)
                if (matched.isEmpty()) {
                    return CommandResult.Success("No transactions found.")
                }
                val lines =
                    matched.joinToString("\n") { tx ->
                        "#${tx.id} [${tx.type}] ${tx.amount.toCurrency(state.currency)} | ${tx.category} | " +
                            "${tx.description} | ${tx.date.toFormattedDate(state.currency)}"
                    }
                CommandResult.Success(lines)
            }
        }
    }

    private fun handleTransactionRemove(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val id =
            args.firstOrNull()?.toIntOrNull()
                ?: return CommandResult.Failure.ValidationError("Usage: ledger tx rm <id>")
        return when (val outcome = loadOrOnboard(dataFile)) {
            is StateLoadOutcome.Error -> outcome.failure
            is StateLoadOutcome.Ready -> {
                val updated =
                    removeTransaction(outcome.state, id)
                        ?: return CommandResult.Failure.TransactionNotFound(id)
                persist(dataFile, updated, "Removed transaction #$id.")
            }
        }
    }

    private fun handleSummary(
        dataFile: Path,
        args: List<String>,
    ): CommandResult {
        val monthFilter =
            when (val flag = extractFlagValue(args, "--month")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --month (expected YYYY-MM).")
                FlagParseResult.Absent -> null
                is FlagParseResult.Present ->
                    parseYearMonth(flag.value)
                        ?: return CommandResult.Failure.ValidationError(
                            "Invalid --month '${flag.value}'. Expected YYYY-MM.",
                        )
            }
        val categoryFilter =
            when (val flag = extractFlagValue(args, "--category")) {
                FlagParseResult.MissingValue ->
                    return CommandResult.Failure.ValidationError("Missing value for --category.")
                FlagParseResult.Absent -> null
                is FlagParseResult.Present -> flag.value
            }

        return when (val outcome = loadOrOnboard(dataFile)) {
            is StateLoadOutcome.Error -> outcome.failure
            is StateLoadOutcome.Ready -> {
                val state = outcome.state
                val filtered =
                    listTransactions(
                        transactions = state.transactions,
                        category = categoryFilter,
                        month = monthFilter,
                    )
                val summary = calculateSummary(filtered)
                val output =
                    """
                    Balance Summary (${state.currency.code}) - ${summary.transactionCount} transaction(s)
                      Income:      ${summary.totalIncome.toCurrency(state.currency)}
                      Expenses:    ${summary.totalExpenses.toCurrency(state.currency)}
                      Net Balance: ${summary.netBalance.toCurrency(state.currency)}
                    """.trimIndent()
                CommandResult.Success(output)
            }
        }
    }

    private fun loadExistingState(dataFile: Path): StateLoadOutcome =
        when (val load = repository.load(dataFile)) {
            is LoadResult.Corrupted ->
                StateLoadOutcome.Error(CommandResult.Failure.StorageError(load.path.toString(), load.reason))
            is LoadResult.IoError ->
                StateLoadOutcome.Error(CommandResult.Failure.StorageError(load.path.toString(), load.reason))
            is LoadResult.Loaded -> {
                val current = load.state
                if (current == null) {
                    StateLoadOutcome.Error(CommandResult.Failure.NotInitialized)
                } else {
                    StateLoadOutcome.Ready(current)
                }
            }
        }

    private fun loadOrOnboard(dataFile: Path): StateLoadOutcome =
        when (val load = repository.load(dataFile)) {
            is LoadResult.Corrupted ->
                StateLoadOutcome.Error(CommandResult.Failure.StorageError(load.path.toString(), load.reason))
            is LoadResult.IoError ->
                StateLoadOutcome.Error(CommandResult.Failure.StorageError(load.path.toString(), load.reason))
            is LoadResult.Loaded -> {
                val current = load.state
                if (current != null) {
                    StateLoadOutcome.Ready(current)
                } else if (!io.isInteractive) {
                    StateLoadOutcome.Error(CommandResult.Failure.NotInitialized)
                } else {
                    val selected = OnboardingRunner(io).promptCurrency()
                    if (selected == null) {
                        StateLoadOutcome.Error(CommandResult.Failure.OnboardingAborted)
                    } else {
                        val initialized = LedgerState(currency = selected)
                        when (val save = repository.save(dataFile, initialized)) {
                            SaveResult.Saved -> StateLoadOutcome.Ready(initialized)
                            is SaveResult.IoError ->
                                StateLoadOutcome.Error(
                                    CommandResult.Failure.StorageError(save.path.toString(), save.reason),
                                )
                        }
                    }
                }
            }
        }

    private fun runInteractiveOnboarding(dataFile: Path): CommandResult {
        val selected = OnboardingRunner(io).promptCurrency() ?: return CommandResult.Failure.OnboardingAborted
        val state = LedgerState(currency = selected)
        return persist(
            dataFile,
            state,
            "Ledger initialized with currency ${selected.code} (${selected.symbol}). Run 'help' for commands.",
        )
    }

    private fun persist(
        dataFile: Path,
        state: LedgerState,
        successMessage: String,
    ): CommandResult =
        when (val save = repository.save(dataFile, state)) {
            SaveResult.Saved -> CommandResult.Success(successMessage)
            is SaveResult.IoError -> CommandResult.Failure.StorageError(save.path.toString(), save.reason)
        }

    private fun parseGlobalOptions(args: List<String>): Pair<Path, List<String>>? {
        var customPath: Path? = null
        val remaining = mutableListOf<String>()
        var index = 0
        while (index < args.size) {
            val arg = args[index]
            if (arg == "--data-file") {
                val next = args.getOrNull(index + 1) ?: return null
                customPath = Paths.get(next)
                index += 2
            } else {
                remaining.add(arg)
                index += 1
            }
        }
        val envPath = envProvider("LEDGER_DATA_FILE")?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }
        val resolvedPath = customPath ?: envPath ?: defaultDataFile
        return resolvedPath to remaining
    }

    private fun extractPositionalTitle(args: List<String>): String? {
        val title = args.firstOrNull()?.takeIf { !it.startsWith("--") }?.trim()
        return title?.takeIf { it.isNotEmpty() }
    }

    private fun extractFlagValue(
        args: List<String>,
        flag: String,
    ): FlagParseResult {
        val idx = args.indexOf(flag)
        if (idx == -1) return FlagParseResult.Absent
        val value = args.getOrNull(idx + 1)?.takeIf { !it.startsWith("--") }
        return if (value == null) FlagParseResult.MissingValue else FlagParseResult.Present(value)
    }

    private fun parseLocalDate(raw: String): LocalDate? =
        try {
            LocalDate.parse(raw.trim())
        } catch (_: DateTimeParseException) {
            null
        }

    private fun parseYearMonth(raw: String): YearMonth? =
        try {
            YearMonth.parse(raw.trim())
        } catch (_: DateTimeParseException) {
            null
        }

    private fun parseTaskStatus(raw: String): TaskStatus? =
        when (raw.trim().uppercase()) {
            "PENDING" -> TaskStatus.PENDING
            "DONE" -> TaskStatus.DONE
            else -> null
        }

    private fun parseTransactionType(raw: String): TransactionType? =
        when (raw.trim().uppercase()) {
            "INCOME" -> TransactionType.INCOME
            "EXPENSE" -> TransactionType.EXPENSE
            else -> null
        }

    private fun parsePositiveAmount(raw: String): BigDecimal? {
        val parsed = raw.trim().toBigDecimalOrNull() ?: return null
        return parsed.takeIf { it > BigDecimal.ZERO }
    }

    private sealed interface StateLoadOutcome {
        data class Ready(
            val state: LedgerState,
        ) : StateLoadOutcome

        data class Error(
            val failure: CommandResult.Failure,
        ) : StateLoadOutcome
    }

    private sealed interface FlagParseResult {
        data object Absent : FlagParseResult

        data object MissingValue : FlagParseResult

        data class Present(
            val value: String,
        ) : FlagParseResult
    }

    companion object {
        fun defaultLedgerPath(): Path = Paths.get(System.getProperty("user.home"), ".kotlin-cli-ledger", "ledger.json")

        private val HELP_TEXT =
            """
            kotlin-cli-ledger - Personal ToDo & Expense Ledger CLI

            Usage:
              ledger <command> [options]

            Global Options:
              --data-file <path>   Override JSON storage file path (or set LEDGER_DATA_FILE)

            Commands:
              init      Initialize ledger and select display currency (BRL, EUR, GBP, USD)
              config    Update ledger configuration (e.g., config currency <CODE> [--force])
              task      Manage tasks (add, list, done, rm)
              tx        Manage financial transactions (add, list, rm)
              summary   Show income, expenses, and net balance summary
              help      Show this help message
            """.trimIndent()
    }
}
