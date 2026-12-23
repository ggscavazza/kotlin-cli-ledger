@file:UseSerializers(
    BigDecimalAsStringSerializer::class,
    LocalDateAsIsoStringSerializer::class,
)

package dev.fuxi.ledger.domain

import dev.fuxi.ledger.persistence.BigDecimalAsStringSerializer
import dev.fuxi.ledger.persistence.LocalDateAsIsoStringSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.math.BigDecimal
import java.time.LocalDate

@Serializable
enum class TaskStatus {
    PENDING,
    DONE,
}

@Serializable
data class Task(
    val id: Int,
    val title: String,
    val category: String = "General",
    val status: TaskStatus = TaskStatus.PENDING,
    val createdAt: LocalDate,
    val dueDate: LocalDate? = null,
    val completedAt: LocalDate? = null,
)

@Serializable
enum class TransactionType {
    INCOME,
    EXPENSE,
}

@Serializable
data class Transaction(
    val id: Int,
    val type: TransactionType,
    val amount: BigDecimal,
    val category: String = "General",
    val description: String,
    val date: LocalDate,
)

@Serializable
data class LedgerState(
    val currency: Currency,
    val tasks: List<Task> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val nextTaskId: Int = 1,
    val nextTransactionId: Int = 1,
)
