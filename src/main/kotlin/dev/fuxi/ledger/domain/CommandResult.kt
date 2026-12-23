package dev.fuxi.ledger.domain

/**
 * Typed outcome of executing a CLI command, separating successful output
 * from domain, validation, or I/O failures without relying on exceptions.
 */
sealed interface CommandResult {
    val message: String

    data class Success(
        override val message: String,
    ) : CommandResult

    sealed interface Failure : CommandResult {
        data class UnknownCommand(
            val command: String,
        ) : Failure {
            override val message: String =
                "Unknown command '$command'. Run 'help' to see available commands."
        }

        data class ValidationError(
            override val message: String,
        ) : Failure

        data class CurrencyChangeRequiresForce(
            val current: Currency,
            val requested: Currency,
        ) : Failure {
            override val message: String =
                "Ledger already has transactions in ${current.code}. " +
                    "Changing to ${requested.code} updates display formatting only (no FX conversion). " +
                    "Re-run with --force to confirm."
        }

        data class StorageError(
            val path: String,
            val reason: String,
        ) : Failure {
            override val message: String =
                "Storage error at '$path': $reason"
        }

        data object OnboardingAborted : Failure {
            override val message: String =
                "Onboarding aborted before selecting a display currency."
        }

        data object NotInitialized : Failure {
            override val message: String =
                "Ledger is not initialized yet. Run 'init --currency <BRL|EUR|GBP|USD>' first."
        }

        data class TaskNotFound(
            val id: Int,
        ) : Failure {
            override val message: String = "Task #$id not found."
        }

        data class TaskAlreadyCompleted(
            val id: Int,
        ) : Failure {
            override val message: String = "Task #$id is already completed."
        }

        data class TransactionNotFound(
            val id: Int,
        ) : Failure {
            override val message: String = "Transaction #$id not found."
        }
    }
}
