package dev.fuxi.ledger.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

fun normalizeCategory(raw: String?): String = raw?.trim()?.takeIf { it.isNotEmpty() } ?: "General"

sealed interface CompleteTaskResult {
    data class Updated(
        val state: LedgerState,
        val task: Task,
    ) : CompleteTaskResult

    data class NotFound(
        val id: Int,
    ) : CompleteTaskResult

    data class AlreadyCompleted(
        val id: Int,
    ) : CompleteTaskResult
}

data class BalanceSummary(
    val totalIncome: BigDecimal,
    val totalExpenses: BigDecimal,
    val netBalance: BigDecimal,
    val transactionCount: Int,
)

fun addTask(
    state: LedgerState,
    title: String,
    category: String,
    createdAt: LocalDate,
    dueDate: LocalDate?,
): Pair<LedgerState, Task> {
    val task =
        Task(
            id = state.nextTaskId,
            title = title.trim(),
            category = normalizeCategory(category),
            status = TaskStatus.PENDING,
            createdAt = createdAt,
            dueDate = dueDate,
        )
    val nextState =
        state.copy(
            tasks = state.tasks + task,
            nextTaskId = state.nextTaskId + 1,
        )
    return nextState to task
}

fun listTasks(
    tasks: List<Task>,
    status: TaskStatus? = null,
    category: String? = null,
    month: YearMonth? = null,
): List<Task> =
    tasks.filter { task ->
        val matchesStatus = status == null || task.status == status
        val matchesCategory = category == null || task.category.equals(category.trim(), ignoreCase = true)
        val matchesMonth = month == null || YearMonth.from(task.createdAt) == month
        matchesStatus && matchesCategory && matchesMonth
    }

fun completeTask(
    state: LedgerState,
    id: Int,
    completedAt: LocalDate,
): CompleteTaskResult {
    val target = state.tasks.firstOrNull { it.id == id } ?: return CompleteTaskResult.NotFound(id)
    if (target.status == TaskStatus.DONE) {
        return CompleteTaskResult.AlreadyCompleted(id)
    }
    val completed =
        target.copy(
            status = TaskStatus.DONE,
            completedAt = completedAt,
        )
    val updatedTasks = state.tasks.map { if (it.id == id) completed else it }
    return CompleteTaskResult.Updated(state.copy(tasks = updatedTasks), completed)
}

fun removeTask(
    state: LedgerState,
    id: Int,
): LedgerState? {
    if (state.tasks.none { it.id == id }) return null
    return state.copy(tasks = state.tasks.filterNot { it.id == id })
}

fun addTransaction(
    state: LedgerState,
    type: TransactionType,
    amount: BigDecimal,
    category: String,
    description: String,
    date: LocalDate,
): Pair<LedgerState, Transaction> {
    val transaction =
        Transaction(
            id = state.nextTransactionId,
            type = type,
            amount = amount,
            category = normalizeCategory(category),
            description = description.trim(),
            date = date,
        )
    val nextState =
        state.copy(
            transactions = state.transactions + transaction,
            nextTransactionId = state.nextTransactionId + 1,
        )
    return nextState to transaction
}

fun listTransactions(
    transactions: List<Transaction>,
    type: TransactionType? = null,
    category: String? = null,
    month: YearMonth? = null,
): List<Transaction> =
    transactions.filter { tx ->
        val matchesType = type == null || tx.type == type
        val matchesCategory = category == null || tx.category.equals(category.trim(), ignoreCase = true)
        val matchesMonth = month == null || YearMonth.from(tx.date) == month
        matchesType && matchesCategory && matchesMonth
    }

fun removeTransaction(
    state: LedgerState,
    id: Int,
): LedgerState? {
    if (state.transactions.none { it.id == id }) return null
    return state.copy(transactions = state.transactions.filterNot { it.id == id })
}

fun calculateSummary(transactions: List<Transaction>): BalanceSummary {
    val income =
        transactions
            .filter { it.type == TransactionType.INCOME }
            .fold(BigDecimal.ZERO) { acc, tx -> acc + tx.amount }
    val expenses =
        transactions
            .filter { it.type == TransactionType.EXPENSE }
            .fold(BigDecimal.ZERO) { acc, tx -> acc + tx.amount }
    return BalanceSummary(
        totalIncome = income,
        totalExpenses = expenses,
        netBalance = income - expenses,
        transactionCount = transactions.size,
    )
}
