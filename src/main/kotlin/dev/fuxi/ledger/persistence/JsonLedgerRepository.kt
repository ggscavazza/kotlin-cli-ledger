package dev.fuxi.ledger.persistence

import dev.fuxi.ledger.domain.LedgerState
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

class JsonLedgerRepository(
    private val json: Json =
        Json {
            prettyPrint = true
            ignoreUnknownKeys = true
        },
) : LedgerRepository {
    override fun load(path: Path): LoadResult {
        if (!Files.exists(path)) {
            return LoadResult.Loaded(null)
        }
        return try {
            val content = Files.readString(path)
            if (content.isBlank()) {
                LoadResult.Corrupted(path, "Ledger file is empty or corrupted.")
            } else {
                LoadResult.Loaded(json.decodeFromString<LedgerState>(content))
            }
        } catch (e: SerializationException) {
            LoadResult.Corrupted(path, e.message ?: "Invalid JSON format.")
        } catch (e: IllegalArgumentException) {
            LoadResult.Corrupted(path, e.message ?: "Invalid ledger data.")
        } catch (e: IOException) {
            LoadResult.IoError(path, e.message ?: "Unable to read ledger file.")
        }
    }

    override fun save(
        path: Path,
        state: LedgerState,
    ): SaveResult {
        val parent = path.toAbsolutePath().parent
        return try {
            if (parent != null) {
                Files.createDirectories(parent)
            }
            val tempFile =
                if (parent != null) {
                    Files.createTempFile(parent, "ledger-", ".tmp")
                } else {
                    Files.createTempFile("ledger-", ".tmp")
                }
            try {
                Files.writeString(tempFile, json.encodeToString(state))
                try {
                    Files.move(
                        tempFile,
                        path,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(tempFile, path, StandardCopyOption.REPLACE_EXISTING)
                }
                SaveResult.Saved
            } catch (e: IOException) {
                Files.deleteIfExists(tempFile)
                SaveResult.IoError(path, e.message ?: "Unable to write ledger file.")
            }
        } catch (e: IOException) {
            SaveResult.IoError(path, e.message ?: "Unable to prepare ledger directory.")
        }
    }
}
