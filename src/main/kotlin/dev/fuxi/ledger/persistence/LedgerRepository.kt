package dev.fuxi.ledger.persistence

import dev.fuxi.ledger.domain.LedgerState
import java.nio.file.Path

sealed interface LoadResult {
    data class Loaded(
        val state: LedgerState?,
    ) : LoadResult

    data class Corrupted(
        val path: Path,
        val reason: String,
    ) : LoadResult

    data class IoError(
        val path: Path,
        val reason: String,
    ) : LoadResult
}

sealed interface SaveResult {
    data object Saved : SaveResult

    data class IoError(
        val path: Path,
        val reason: String,
    ) : SaveResult
}

interface LedgerRepository {
    fun load(path: Path): LoadResult

    fun save(
        path: Path,
        state: LedgerState,
    ): SaveResult
}
