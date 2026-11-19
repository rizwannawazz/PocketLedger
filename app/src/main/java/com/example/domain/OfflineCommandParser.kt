package com.example.domain

import com.example.data.local.PersonEntity
import com.example.data.local.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode

sealed class ParsedCommandResult {
    data class TransactionPreview(
        val type: TransactionType,
        val amountPaisa: Long,
        val matchedPerson: PersonEntity?,
        val proposedNewPersonName: String?,
        val description: String,
        val rawCommand: String
    ) : ParsedCommandResult()

    sealed class BalanceQuery : ParsedCommandResult() {
        data object Savings : BalanceQuery()
        data object TotalReceivables : BalanceQuery()
        data object TotalFinancialPosition : BalanceQuery()
        data class PersonReceivable(val person: PersonEntity) : BalanceQuery()
        data class PersonNotFound(val queriedName: String) : BalanceQuery()
    }

    data class NeedsClarification(
        val message: String,
        val suggestions: List<String> = emptyList()
    ) : ParsedCommandResult()

    data class Unsupported(
        val message: String
    ) : ParsedCommandResult()
}

/**
 * 100% Offline deterministic Roman Urdu & English transaction parser.
 * Zero network calls, zero external LLM dependencies.
 * Never directly modifies the database — always returns a structured preview or read-only query.
 */
object OfflineCommandParser {

    private val lendKeywords = listOf(
        "udhar", "udhaar", "qarz", "loan", "lend", "lent", "liye nahi",
        "aur diye", "ko diye", "rupay diye", "rupees diye", "given to", "give to"
    )

    private val returnKeywords = listOf(
        "wapis", "wapas", "vapasi", "wapsi", "return", "returned", "repay",
        "repaid", "repayment", "paid back", "gave back", "chukaya", "wapis kar", "lotaye"
    )

    private val savingsAddKeywords = listOf(
        "add", "deposit", "jama", "daal", "dal", "save", "saved", "rakh", "rakho",
        "shamil", "increase savings", "bharo"
    )

    private val savingsWithdrawKeywords = listOf(
        "withdraw", "nikal", "nikaal", "nikalo", "nikal lo", "minus", "deduct",
        "kam karo", "cut", "pull", "take out"
    )

    private val savingsWords = listOf("savings", "saving", "bachat", "vault", "balance")

    private val queryWords = listOf(
        "kitna", "kitni", "kitne", "kya hai", "batao", "batayen", "show",
        "check", "how much", "what is", "total", "status", "owes", "owe", "?"
    )

    private val stopWords = setOf(
        "ko", "ne", "se", "mein", "me", "main", "ka", "ki", "ke", "aur", "rupay",
        "rupees", "rs", "pkr", "udhar", "udhaar", "diye", "diya", "wapis", "wapas",
        "kar", "liye", "add", "karo", "nikal", "lo", "total", "kitna", "kitni",
        "hai", "hain", "batao", "kya", "meri", "mere", "savings", "saving", "financial",
        "position", "receivable", "receivables", "to", "from", "for", "lent", "lend",
        "returned", "return", "repaid", "paid", "back", "please", "pls", "the", "a",
        "my", "is", "how", "much", "does", "owe", "withdraw", "deposit", "hazar", "lakh"
    )

    fun parse(input: String, people: List<PersonEntity>): ParsedCommandResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return ParsedCommandResult.NeedsClarification(
                message = "Please enter a command in English or Roman Urdu.",
                suggestions = listOf(
                    "Jack ko 5000 rupay udhar diye",
                    "Jack ne 10000 wapis kar diye",
                    "Savings mein 15000 add karo"
                )
            )
        }

        val normalized = trimmed.lowercase()
            .replace("rs.", " ")
            .replace("pkr", " ")
            .replace(Regex("[?!.,]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        val matchedPerson = findBestMatchingPerson(normalized, people)
        val amountPaisa = extractAmountPaisa(normalized)

        val hasQuerySignal = queryWords.any { containsPhrase(normalized, it) } || trimmed.endsWith("?")
        val hasLendSignal = lendKeywords.any { containsPhrase(normalized, it) } ||
            (Regex("\\bko\\b.*\\bdiye\\b").containsMatchIn(normalized) && !returnKeywords.any { containsPhrase(normalized, it) })
        val hasReturnSignal = returnKeywords.any { containsPhrase(normalized, it) }
        val hasSavingsWord = savingsWords.any { containsPhrase(normalized, it) }
        val hasAddSignal = savingsAddKeywords.any { containsPhrase(normalized, it) }
        val hasWithdrawSignal = savingsWithdrawKeywords.any { containsPhrase(normalized, it) }

        // 1. Balance / Status Queries (when no amount is being transacted)
        if (hasQuerySignal && amountPaisa == null) {
            if (containsPhrase(normalized, "financial position") ||
                containsPhrase(normalized, "net worth") ||
                containsPhrase(normalized, "total position")
            ) {
                return ParsedCommandResult.BalanceQuery.TotalFinancialPosition
            }
            if (containsPhrase(normalized, "receivable") || containsPhrase(normalized, "receivables") ||
                (containsPhrase(normalized, "udhar") && matchedPerson == null && !containsPhrase(normalized, "ka "))
            ) {
                return ParsedCommandResult.BalanceQuery.TotalReceivables
            }
            if (matchedPerson != null) {
                return ParsedCommandResult.BalanceQuery.PersonReceivable(matchedPerson)
            }
            if (hasSavingsWord) {
                return ParsedCommandResult.BalanceQuery.Savings
            }
            // Check if user queried an unknown person's balance e.g. "Zain ka total udhar kitna hai?"
            val unknownName = extractCandidatePersonName(trimmed)
            if (unknownName != null) {
                return ParsedCommandResult.BalanceQuery.PersonNotFound(unknownName)
            }
            return ParsedCommandResult.NeedsClarification(
                message = "Which balance would you like to check?",
                suggestions = listOf(
                    "Meri total savings batao",
                    "Total financial position kya hai?",
                    "Jack ka total udhar kitna hai?"
                )
            )
        }

        // 2. Savings Add / Withdraw
        if (hasSavingsWord && !hasLendSignal && !hasReturnSignal) {
            if (hasAddSignal && !hasWithdrawSignal) {
                return if (amountPaisa != null) {
                    ParsedCommandResult.TransactionPreview(
                        type = TransactionType.SAVINGS_ADD,
                        amountPaisa = amountPaisa,
                        matchedPerson = null,
                        proposedNewPersonName = null,
                        description = trimmed,
                        rawCommand = trimmed
                    )
                } else {
                    ParsedCommandResult.NeedsClarification(
                        message = "How much would you like to add to Savings?",
                        suggestions = listOf("Savings mein 10000 add karo", "Add 5000 to savings")
                    )
                }
            }
            if (hasWithdrawSignal && !hasAddSignal) {
                return if (amountPaisa != null) {
                    ParsedCommandResult.TransactionPreview(
                        type = TransactionType.SAVINGS_WITHDRAW,
                        amountPaisa = amountPaisa,
                        matchedPerson = null,
                        proposedNewPersonName = null,
                        description = trimmed,
                        rawCommand = trimmed
                    )
                } else {
                    ParsedCommandResult.NeedsClarification(
                        message = "How much would you like to withdraw from Savings?",
                        suggestions = listOf("Savings se 5000 nikal lo", "Withdraw 5000 from savings")
                    )
                }
            }
            return ParsedCommandResult.NeedsClarification(
                message = "Do you want to add money to Savings or withdraw from Savings?",
                suggestions = listOf("Savings mein 10000 add karo", "Savings se 5000 nikal lo")
            )
        }

        // 3. Lending or Repayment
        if (hasLendSignal || hasReturnSignal) {
            val txType = when {
                hasReturnSignal && !hasLendSignal -> TransactionType.RETURNED
                hasLendSignal && !hasReturnSignal -> TransactionType.LENT
                else -> return ParsedCommandResult.NeedsClarification(
                    message = "Is this money lent to someone or returned by someone?",
                    suggestions = listOf("Jack ko 5000 udhar diye", "Jack ne 5000 wapis kar diye")
                )
            }

            if (amountPaisa == null) {
                val targetName = matchedPerson?.name ?: extractCandidatePersonName(trimmed) ?: "this person"
                val verb = if (txType == TransactionType.LENT) "udhar diye" else "wapis kar diye"
                return ParsedCommandResult.NeedsClarification(
                    message = "What amount should be recorded for $targetName?",
                    suggestions = listOf("$targetName ${if (txType == TransactionType.LENT) "ko" else "ne"} 5000 $verb")
                )
            }

            if (matchedPerson != null) {
                return ParsedCommandResult.TransactionPreview(
                    type = txType,
                    amountPaisa = amountPaisa,
                    matchedPerson = matchedPerson,
                    proposedNewPersonName = null,
                    description = trimmed,
                    rawCommand = trimmed
                )
            }

            val candidateName = extractCandidatePersonName(trimmed)
            if (candidateName != null) {
                return ParsedCommandResult.TransactionPreview(
                    type = txType,
                    amountPaisa = amountPaisa,
                    matchedPerson = null,
                    proposedNewPersonName = candidateName,
                    description = trimmed,
                    rawCommand = trimmed
                )
            }

            return ParsedCommandResult.NeedsClarification(
                message = "Which person is involved in this ${txType.label.lowercase()} transaction?",
                suggestions = people.take(3).map { p ->
                    if (txType == TransactionType.LENT) {
                        "${p.name} ko ${amountPaisa / 100} udhar diye"
                    } else {
                        "${p.name} ne ${amountPaisa / 100} wapis kar diye"
                    }
                }
            )
        }

        // 4. Ambiguous person + amount without clear lend/return verb
        if (matchedPerson != null && amountPaisa != null) {
            val displayAmt = amountPaisa / 100
            return ParsedCommandResult.NeedsClarification(
                message = "Did you lend Rs. $displayAmt to ${matchedPerson.name}, or did ${matchedPerson.name} return it?",
                suggestions = listOf(
                    "${matchedPerson.name} ko $displayAmt udhar diye",
                    "${matchedPerson.name} ne $displayAmt wapis kar diye"
                )
            )
        }

        // 5. Unsupported or unrecognized command (never guess!)
        return ParsedCommandResult.Unsupported(
            message = "I only support offline Savings, Lending (Receivables), Repayments, and Balance queries in Roman Urdu or English. Try one of the examples below."
        )
    }

    private fun containsPhrase(haystack: String, phrase: String): Boolean {
        val pattern = Regex("(^|\\s)${Regex.escape(phrase)}(\\s|$)")
        return pattern.containsMatchIn(haystack)
    }

    private fun findBestMatchingPerson(normalized: String, people: List<PersonEntity>): PersonEntity? {
        // Match longest names first to avoid partial collisions
        return people.sortedByDescending { it.name.length }
            .firstOrNull { person ->
                val target = person.name.lowercase().trim()
                target.isNotEmpty() && containsPhrase(normalized, target)
            }
    }

    private fun extractCandidatePersonName(original: String): String? {
        // Look for patterns like "<Name> ko" or "<Name> ne" or "<Name> ka" or "to <Name>" or "from <Name>"
        val romanPattern = Regex("\\b([A-Za-z]{2,})\\s+(?:ko|ne|ka|ki)\\b", RegexOption.IGNORE_CASE)
        val romanMatch = romanPattern.find(original)?.groupValues?.getOrNull(1)
        if (romanMatch != null && romanMatch.lowercase() !in stopWords) {
            return romanMatch.replaceFirstChar { it.uppercase() }
        }

        val englishPattern = Regex("\\b(?:to|from)\\s+([A-Za-z]{2,})\\b", RegexOption.IGNORE_CASE)
        val engMatch = englishPattern.find(original)?.groupValues?.getOrNull(1)
        if (engMatch != null && engMatch.lowercase() !in stopWords) {
            return engMatch.replaceFirstChar { it.uppercase() }
        }

        return null
    }

    internal fun extractAmountPaisa(normalized: String): Long? {
        // Handle "1.5 lakh", "2 lac", "10 hazar", "5k", or plain comma/decimal numbers
        val unitRegex = Regex("\\b(\\d+(?:,\\d{3})*(?:\\.\\d+)?)\\s*(k|hazar|thousand|lakh|lac)\\b")
        val unitMatch = unitRegex.find(normalized)
        if (unitMatch != null) {
            val numberStr = unitMatch.groupValues[1].replace(",", "")
            val unit = unitMatch.groupValues[2]
            val multiplier = when (unit) {
                "k", "hazar", "thousand" -> BigDecimal(1_000)
                "lakh", "lac" -> BigDecimal(100_000)
                else -> BigDecimal.ONE
            }
            return runCatching {
                BigDecimal(numberStr)
                    .multiply(multiplier)
                    .multiply(BigDecimal(100))
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact()
            }.getOrNull()?.takeIf { it > 0L }
        }

        val plainRegex = Regex("\\b(\\d{1,3}(?:,\\d{3})+|\\d+(?:\\.\\d{1,2})?)\\b")
        val plainMatch = plainRegex.find(normalized) ?: return null
        return CurrencyFormatter.parsePkrToPaisa(plainMatch.groupValues[1])
    }
}
