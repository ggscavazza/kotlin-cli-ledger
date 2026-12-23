package dev.fuxi.ledger.domain

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class Currency(
    val code: String,
    val symbol: String,
    val displayName: String,
    val locale: Locale,
) {
    BRL("BRL", "R$", "Brazilian Real", Locale("pt", "BR")),
    EUR("EUR", "€", "Euro", Locale("pt", "PT")),
    GBP("GBP", "£", "British Pound", Locale.UK),
    USD("USD", "$", "US Dollar", Locale.US),
    ;

    companion object {
        fun fromCode(raw: String?): Currency? {
            val normalized = raw?.trim()?.uppercase() ?: return null
            return entries.firstOrNull { it.code == normalized }
        }

        fun fromSelection(raw: String?): Currency? {
            val trimmed = raw?.trim() ?: return null
            val index = trimmed.toIntOrNull()
            if (index != null && index in 1..entries.size) {
                return entries[index - 1]
            }
            return fromCode(trimmed)
        }
    }
}
