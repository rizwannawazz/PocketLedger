package com.example.data.local

import androidx.room.withTransaction
import com.example.domain.CurrencyFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

data class FinancialSummary(
    val savingsPaisa: Long = 0L,
    val totalReceivablesPaisa: Long = 0L,
    val totalFinancialPositionPaisa: Long = 0L
)

sealed class TransactionExecutionResult {
    data class Success(val transaction: TransactionEntity) : TransactionExecutionResult()
    data class RequiresOverpaymentConfirmation(
        val personName: String,
        val outstandingPaisa: Long,
        val repaymentPaisa: Long
    ) : TransactionExecutionResult()
    data class Error(val message: String) : TransactionExecutionResult()
}

sealed class PersonMutationResult {
    data class Success(val person: PersonEntity) : PersonMutationResult()
    data class Error(val message: String) : PersonMutationResult()
}

class LedgerRepository(
    private val database: LedgerDatabase,
    private val dao: LedgerDao = database.ledgerDao()
) {
    val peopleFlow: Flow<List<PersonEntity>> = dao.observeAllPeople()
    val transactionsFlow: Flow<List<TransactionEntity>> = dao.observeAllTransactions()
    val auditLogsFlow: Flow<List<AuditLogEntity>> = dao.observeRecentAuditLogs()

    val financialSummaryFlow: Flow<FinancialSummary> = combine(
        dao.observeAccountBalance(),
        dao.observeAllPeople()
    ) { balance, people ->
        val savings = balance?.savingsPaisa ?: 0L
        val receivables = people.sumOf { it.outstandingPaisa }
        FinancialSummary(
            savingsPaisa = savings,
            totalReceivablesPaisa = receivables,
            totalFinancialPositionPaisa = savings + receivables
        )
    }

    fun observePerson(personId: Long): Flow<PersonEntity?> = dao.observePerson(personId)

    fun observeTransactionsForPerson(personId: Long): Flow<List<TransactionEntity>> =
        dao.observeTransactionsForPerson(personId)

    fun observeSavingsTransactions(): Flow<List<TransactionEntity>> =
        dao.observeAllTransactions().map { list ->
            list.filter { tx ->
                tx.type == TransactionType.SAVINGS_ADD ||
                    tx.type == TransactionType.SAVINGS_WITHDRAW ||
                    tx.type == TransactionType.LENT ||
                    tx.type == TransactionType.RETURNED ||
                    tx.type == TransactionType.REVERSAL ||
                    (tx.type == TransactionType.OPENING_BALANCE && tx.personId == null)
            }
        }

    /**
     * One-time idempotent initialization of opening financial records:
     * Savings: PKR 224,000
     * Receivables: Jack 76,000; Khadija 20,000; Matt 12,000; Abbu 50,000 (Total 158,000)
     * Total Financial Position: PKR 382,000
     * Guaranteed never to duplicate or overwrite existing records on restart.
     */
    suspend fun ensureInitialDataSeeded() {
        database.withTransaction {
            val seeded = dao.getMetadata(KEY_OPENING_SEEDED)
            if (seeded?.value == "true") return@withTransaction

            val existingBalance = dao.getAccountBalance()
            val txCount = dao.getTransactionCount()
            val peopleCount = dao.getPeopleCount()
            if (existingBalance != null || txCount > 0 || peopleCount > 0) {
                dao.upsertMetadata(
                    DatabaseMetadataEntity(
                        key = KEY_OPENING_SEEDED,
                        value = "true",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                return@withTransaction
            }

            val now = System.currentTimeMillis()
            val savingsOpening = CurrencyFormatter.pkrToPaisa(224_000L)
            dao.upsertAccountBalance(
                AccountBalanceEntity(
                    id = 1,
                    savingsPaisa = savingsOpening,
                    updatedAt = now
                )
            )

            val openingTxId = dao.insertTransaction(
                TransactionEntity(
                    txCode = "TX-0001",
                    type = TransactionType.OPENING_BALANCE,
                    personId = null,
                    personNameSnapshot = null,
                    amountPaisa = savingsOpening,
                    description = "Initial opening savings balance",
                    savingsBeforePaisa = 0L,
                    savingsAfterPaisa = savingsOpening,
                    receivableBeforePaisa = null,
                    receivableAfterPaisa = null,
                    status = TransactionStatus.ACTIVE,
                    idempotencyKey = "opening-savings-seed",
                    createdAt = now - 5_000L
                )
            )
            dao.insertTransactionEntries(
                listOf(
                    TransactionEntryEntity(
                        transactionId = openingTxId,
                        accountType = AccountType.SAVINGS,
                        personId = null,
                        entrySide = EntrySide.DEBIT,
                        amountPaisa = savingsOpening,
                        balanceBeforePaisa = 0L,
                        balanceAfterPaisa = savingsOpening,
                        createdAt = now - 5_000L
                    )
                )
            )

            val initialReceivables = listOf(
                Triple("Jack", 76_000L, "Initial receivable opening balance"),
                Triple("Khadija", 20_000L, "Initial receivable opening balance"),
                Triple("Matt", 12_000L, "Initial receivable opening balance"),
                Triple("Abbu", 50_000L, "Initial receivable opening balance")
            )

            initialReceivables.forEachIndexed { index, (name, amountPkr, note) ->
                val amountPaisa = CurrencyFormatter.pkrToPaisa(amountPkr)
                val ts = now - (4 - index) * 1_000L
                val personId = dao.insertPerson(
                    PersonEntity(
                        name = name,
                        notes = "Opening ledger account",
                        totalLentPaisa = amountPaisa,
                        totalReturnedPaisa = 0L,
                        outstandingPaisa = amountPaisa,
                        createdAt = ts,
                        updatedAt = ts
                    )
                )
                val txCode = "TX-${(index + 2).toString().padStart(4, '0')}"
                val txId = dao.insertTransaction(
                    TransactionEntity(
                        txCode = txCode,
                        type = TransactionType.OPENING_BALANCE,
                        personId = personId,
                        personNameSnapshot = name,
                        amountPaisa = amountPaisa,
                        description = note,
                        savingsBeforePaisa = savingsOpening,
                        savingsAfterPaisa = savingsOpening,
                        receivableBeforePaisa = 0L,
                        receivableAfterPaisa = amountPaisa,
                        status = TransactionStatus.ACTIVE,
                        idempotencyKey = "opening-person-seed-${name.lowercase()}",
                        createdAt = ts
                    )
                )
                dao.insertTransactionEntries(
                    listOf(
                        TransactionEntryEntity(
                            transactionId = txId,
                            accountType = AccountType.RECEIVABLE,
                            personId = personId,
                            entrySide = EntrySide.DEBIT,
                            amountPaisa = amountPaisa,
                            balanceBeforePaisa = 0L,
                            balanceAfterPaisa = amountPaisa,
                            createdAt = ts
                        )
                    )
                )
            }

            dao.insertAuditLog(
                AuditLogEntity(
                    action = "INIT_OPENING_BALANCE",
                    entityType = "SYSTEM",
                    entityId = null,
                    summary = "Initialized opening balances (Savings Rs. 224,000, Receivables Rs. 158,000)",
                    details = "Total Financial Position: Rs. 382,000 across 4 receivable accounts.",
                    createdAt = now
                )
            )
            dao.upsertMetadata(
                DatabaseMetadataEntity(
                    key = KEY_SCHEMA_VERSION,
                    value = "1",
                    updatedAt = now
                )
            )
            dao.upsertMetadata(
                DatabaseMetadataEntity(
                    key = KEY_OPENING_SEEDED,
                    value = "true",
                    updatedAt = now
                )
            )
        }
    }

    suspend fun addPerson(name: String, notes: String = ""): PersonMutationResult {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return PersonMutationResult.Error("Person name cannot be empty.")
        }
        return database.withTransaction {
            val existing = dao.getPersonByName(trimmed)
            if (existing != null) {
                return@withTransaction PersonMutationResult.Error("\"${existing.name}\" already exists.")
            }
            val now = System.currentTimeMillis()
            val id = dao.insertPerson(
                PersonEntity(
                    name = trimmed,
                    notes = notes.trim(),
                    createdAt = now,
                    updatedAt = now
                )
            )
            val created = dao.getPersonById(id)!!
            dao.insertAuditLog(
                AuditLogEntity(
                    action = "ADD_PERSON",
                    entityType = "PERSON",
                    entityId = id,
                    summary = "Created account for $trimmed",
                    details = if (notes.isNotBlank()) "Notes: ${notes.trim()}" else "No initial notes",
                    createdAt = now
                )
            )
            PersonMutationResult.Success(created)
        }
    }

    suspend fun updatePerson(personId: Long, newName: String, newNotes: String): PersonMutationResult {
        val trimmedName = newName.trim()
        if (trimmedName.isEmpty()) {
            return PersonMutationResult.Error("Person name cannot be empty.")
        }
        return database.withTransaction {
            val person = dao.getPersonById(personId)
                ?: return@withTransaction PersonMutationResult.Error("Person account not found.")
            val conflict = dao.getPersonByName(trimmedName)
            if (conflict != null && conflict.id != personId) {
                return@withTransaction PersonMutationResult.Error("Another account named \"${conflict.name}\" already exists.")
            }
            val now = System.currentTimeMillis()
            val updated = person.copy(
                name = trimmedName,
                notes = newNotes.trim(),
                updatedAt = now
            )
            dao.updatePerson(updated)
            dao.insertAuditLog(
                AuditLogEntity(
                    action = "RENAME_PERSON",
                    entityType = "PERSON",
                    entityId = personId,
                    summary = "Updated ${person.name} -> $trimmedName",
                    details = "Previous name: ${person.name}; Notes updated.",
                    createdAt = now
                )
            )
            PersonMutationResult.Success(updated)
        }
    }

    suspend fun executeTransaction(
        type: TransactionType,
        amountPaisa: Long,
        personId: Long? = null,
        description: String = "",
        allowOverpayment: Boolean = false,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): TransactionExecutionResult {
        if (amountPaisa <= 0L) {
            return TransactionExecutionResult.Error("Amount must be greater than zero.")
        }
        if (type != TransactionType.LENT &&
            type != TransactionType.RETURNED &&
            type != TransactionType.SAVINGS_ADD &&
            type != TransactionType.SAVINGS_WITHDRAW
        ) {
            return TransactionExecutionResult.Error("Unsupported transaction type.")
        }

        return database.withTransaction {
            val existingDup = dao.getTransactionByIdempotencyKey(idempotencyKey)
            if (existingDup != null) {
                return@withTransaction TransactionExecutionResult.Success(existingDup)
            }
            executeTransactionInternal(
                type = type,
                amountPaisa = amountPaisa,
                personId = personId,
                description = description,
                allowOverpayment = allowOverpayment,
                idempotencyKey = idempotencyKey
            )
        }
    }

    private suspend fun executeTransactionInternal(
        type: TransactionType,
        amountPaisa: Long,
        personId: Long?,
        description: String,
        allowOverpayment: Boolean,
        idempotencyKey: String
    ): TransactionExecutionResult {
        val now = System.currentTimeMillis()
        val currentBalance = dao.getAccountBalance()
            ?: AccountBalanceEntity(id = 1, savingsPaisa = 0L, updatedAt = now).also {
                dao.upsertAccountBalance(it)
            }
        val savingsBefore = currentBalance.savingsPaisa

        val person = if (type == TransactionType.LENT || type == TransactionType.RETURNED) {
            if (personId == null) {
                return TransactionExecutionResult.Error("Please select a person for this transaction.")
            }
            dao.getPersonById(personId)
                ?: return TransactionExecutionResult.Error("Selected person account not found.")
        } else {
            null
        }

        when (type) {
            TransactionType.LENT -> {
                if (amountPaisa > savingsBefore) {
                    return TransactionExecutionResult.Error(
                        "Insufficient savings. Available: ${CurrencyFormatter.formatPkr(savingsBefore)}."
                    )
                }
            }
            TransactionType.SAVINGS_WITHDRAW -> {
                if (amountPaisa > savingsBefore) {
                    return TransactionExecutionResult.Error(
                        "Cannot withdraw more than current savings (${CurrencyFormatter.formatPkr(savingsBefore)})."
                    )
                }
            }
            TransactionType.RETURNED -> {
                val outstanding = person!!.outstandingPaisa
                if (amountPaisa > outstanding && !allowOverpayment) {
                    return TransactionExecutionResult.RequiresOverpaymentConfirmation(
                        personName = person.name,
                        outstandingPaisa = outstanding,
                        repaymentPaisa = amountPaisa
                    )
                }
            }
            else -> Unit
        }

        val savingsAfter = when (type) {
            TransactionType.LENT, TransactionType.SAVINGS_WITHDRAW -> savingsBefore - amountPaisa
            TransactionType.RETURNED, TransactionType.SAVINGS_ADD -> savingsBefore + amountPaisa
            else -> savingsBefore
        }

        val receivableBefore = person?.outstandingPaisa
        val receivableAfter = when (type) {
            TransactionType.LENT -> receivableBefore!! + amountPaisa
            TransactionType.RETURNED -> receivableBefore!! - amountPaisa
            else -> null
        }

        val nextNum = (dao.getMaxTransactionId() ?: 0L) + 1L
        val txCode = "TX-${nextNum.toString().padStart(4, '0')}"
        val resolvedDesc = description.trim().ifEmpty {
            when (type) {
                TransactionType.LENT -> "Lent to ${person!!.name}"
                TransactionType.RETURNED -> "Repayment from ${person!!.name}"
                TransactionType.SAVINGS_ADD -> "Added to savings"
                TransactionType.SAVINGS_WITHDRAW -> "Withdrawn from savings"
                else -> type.label
            }
        }

        val txId = dao.insertTransaction(
            TransactionEntity(
                txCode = txCode,
                type = type,
                personId = person?.id,
                personNameSnapshot = person?.name,
                amountPaisa = amountPaisa,
                description = resolvedDesc,
                savingsBeforePaisa = savingsBefore,
                savingsAfterPaisa = savingsAfter,
                receivableBeforePaisa = receivableBefore,
                receivableAfterPaisa = receivableAfter,
                status = TransactionStatus.ACTIVE,
                idempotencyKey = idempotencyKey,
                createdAt = now
            )
        )

        dao.upsertAccountBalance(
            currentBalance.copy(savingsPaisa = savingsAfter, updatedAt = now)
        )

        val entries = mutableListOf<TransactionEntryEntity>()
        when (type) {
            TransactionType.LENT -> {
                val p = person!!
                dao.updatePerson(
                    p.copy(
                        totalLentPaisa = p.totalLentPaisa + amountPaisa,
                        outstandingPaisa = receivableAfter!!,
                        updatedAt = now
                    )
                )
                entries += TransactionEntryEntity(
                    transactionId = txId,
                    accountType = AccountType.SAVINGS,
                    personId = null,
                    entrySide = EntrySide.CREDIT,
                    amountPaisa = amountPaisa,
                    balanceBeforePaisa = savingsBefore,
                    balanceAfterPaisa = savingsAfter,
                    createdAt = now
                )
                entries += TransactionEntryEntity(
                    transactionId = txId,
                    accountType = AccountType.RECEIVABLE,
                    personId = p.id,
                    entrySide = EntrySide.DEBIT,
                    amountPaisa = amountPaisa,
                    balanceBeforePaisa = receivableBefore!!,
                    balanceAfterPaisa = receivableAfter,
                    createdAt = now
                )
            }
            TransactionType.RETURNED -> {
                val p = person!!
                dao.updatePerson(
                    p.copy(
                        totalReturnedPaisa = p.totalReturnedPaisa + amountPaisa,
                        outstandingPaisa = receivableAfter!!,
                        updatedAt = now
                    )
                )
                entries += TransactionEntryEntity(
                    transactionId = txId,
                    accountType = AccountType.SAVINGS,
                    personId = null,
                    entrySide = EntrySide.DEBIT,
                    amountPaisa = amountPaisa,
                    balanceBeforePaisa = savingsBefore,
                    balanceAfterPaisa = savingsAfter,
                    createdAt = now
                )
                entries += TransactionEntryEntity(
                    transactionId = txId,
                    accountType = AccountType.RECEIVABLE,
                    personId = p.id,
                    entrySide = EntrySide.CREDIT,
                    amountPaisa = amountPaisa,
                    balanceBeforePaisa = receivableBefore!!,
                    balanceAfterPaisa = receivableAfter,
                    createdAt = now
                )
            }
            TransactionType.SAVINGS_ADD -> {
                entries += TransactionEntryEntity(
                    transactionId = txId,
                    accountType = AccountType.SAVINGS,
                    personId = null,
                    entrySide = EntrySide.DEBIT,
                    amountPaisa = amountPaisa,
                    balanceBeforePaisa = savingsBefore,
                    balanceAfterPaisa = savingsAfter,
                    createdAt = now
                )
            }
            TransactionType.SAVINGS_WITHDRAW -> {
                entries += TransactionEntryEntity(
                    transactionId = txId,
                    accountType = AccountType.SAVINGS,
                    personId = null,
                    entrySide = EntrySide.CREDIT,
                    amountPaisa = amountPaisa,
                    balanceBeforePaisa = savingsBefore,
                    balanceAfterPaisa = savingsAfter,
                    createdAt = now
                )
            }
            else -> Unit
        }
        dao.insertTransactionEntries(entries)

        dao.insertAuditLog(
            AuditLogEntity(
                action = "CREATE_TX",
                entityType = "TRANSACTION",
                entityId = txId,
                summary = "$txCode • ${type.label} (${CurrencyFormatter.formatPkr(amountPaisa)})",
                details = "Savings: ${CurrencyFormatter.formatPkr(savingsBefore)} -> ${CurrencyFormatter.formatPkr(savingsAfter)}",
                createdAt = now
            )
        )

        val inserted = dao.getTransactionById(txId)!!
        return TransactionExecutionResult.Success(inserted)
    }

    suspend fun reverseTransaction(txId: Long, reason: String = "User reversed transaction"): TransactionExecutionResult {
        return database.withTransaction {
            reverseTransactionInternal(txId, reason)
        }
    }

    private suspend fun reverseTransactionInternal(
        txId: Long,
        reason: String
    ): TransactionExecutionResult {
        val original = dao.getTransactionById(txId)
            ?: return TransactionExecutionResult.Error("Transaction not found.")
        if (original.status == TransactionStatus.REVERSED) {
            return TransactionExecutionResult.Error("Transaction ${original.txCode} is already reversed.")
        }
        if (original.type == TransactionType.OPENING_BALANCE || original.type == TransactionType.REVERSAL) {
            return TransactionExecutionResult.Error("${original.type.label} entries cannot be reversed.")
        }

        val now = System.currentTimeMillis()
        val currentBalance = dao.getAccountBalance()
            ?: return TransactionExecutionResult.Error("Account balance missing.")
        val savingsBefore = currentBalance.savingsPaisa

        val savingsDelta = when (original.type) {
            TransactionType.LENT, TransactionType.SAVINGS_WITHDRAW -> +original.amountPaisa
            TransactionType.RETURNED, TransactionType.SAVINGS_ADD -> -original.amountPaisa
            else -> 0L
        }
        val savingsAfter = savingsBefore + savingsDelta
        if (savingsAfter < 0L) {
            return TransactionExecutionResult.Error(
                "Cannot reverse ${original.txCode}: reversing would make savings negative."
            )
        }

        val person = original.personId?.let { dao.getPersonById(it) }
        val receivableBefore = person?.outstandingPaisa
        val receivableAfter = when (original.type) {
            TransactionType.LENT -> receivableBefore!! - original.amountPaisa
            TransactionType.RETURNED -> receivableBefore!! + original.amountPaisa
            else -> null
        }

        val nextNum = (dao.getMaxTransactionId() ?: 0L) + 1L
        val reversalCode = "TX-${nextNum.toString().padStart(4, '0')}"

        val reversalTxId = dao.insertTransaction(
            TransactionEntity(
                txCode = reversalCode,
                type = TransactionType.REVERSAL,
                personId = original.personId,
                personNameSnapshot = original.personNameSnapshot,
                amountPaisa = original.amountPaisa,
                description = "Reversal of ${original.txCode}: $reason",
                savingsBeforePaisa = savingsBefore,
                savingsAfterPaisa = savingsAfter,
                receivableBeforePaisa = receivableBefore,
                receivableAfterPaisa = receivableAfter,
                status = TransactionStatus.ACTIVE,
                reversesTxId = original.id,
                idempotencyKey = "rev-${original.id}-${UUID.randomUUID()}",
                createdAt = now
            )
        )

        dao.updateTransaction(
            original.copy(
                status = TransactionStatus.REVERSED,
                reversedByTxId = reversalTxId
            )
        )
        dao.upsertAccountBalance(
            currentBalance.copy(savingsPaisa = savingsAfter, updatedAt = now)
        )

        val entries = mutableListOf<TransactionEntryEntity>()
        entries += TransactionEntryEntity(
            transactionId = reversalTxId,
            accountType = AccountType.SAVINGS,
            personId = null,
            entrySide = if (savingsDelta >= 0L) EntrySide.DEBIT else EntrySide.CREDIT,
            amountPaisa = original.amountPaisa,
            balanceBeforePaisa = savingsBefore,
            balanceAfterPaisa = savingsAfter,
            createdAt = now
        )

        if (person != null && receivableAfter != null) {
            val updatedPerson = when (original.type) {
                TransactionType.LENT -> person.copy(
                    totalLentPaisa = (person.totalLentPaisa - original.amountPaisa).coerceAtLeast(0L),
                    outstandingPaisa = receivableAfter,
                    updatedAt = now
                )
                TransactionType.RETURNED -> person.copy(
                    totalReturnedPaisa = (person.totalReturnedPaisa - original.amountPaisa).coerceAtLeast(0L),
                    outstandingPaisa = receivableAfter,
                    updatedAt = now
                )
                else -> person
            }
            dao.updatePerson(updatedPerson)
            entries += TransactionEntryEntity(
                transactionId = reversalTxId,
                accountType = AccountType.RECEIVABLE,
                personId = person.id,
                entrySide = if (original.type == TransactionType.LENT) EntrySide.CREDIT else EntrySide.DEBIT,
                amountPaisa = original.amountPaisa,
                balanceBeforePaisa = receivableBefore!!,
                balanceAfterPaisa = receivableAfter,
                createdAt = now
            )
        }
        dao.insertTransactionEntries(entries)

        dao.insertAuditLog(
            AuditLogEntity(
                action = "REVERSE_TX",
                entityType = "TRANSACTION",
                entityId = original.id,
                summary = "Reversed ${original.txCode} via $reversalCode",
                details = "Restored savings from ${CurrencyFormatter.formatPkr(savingsBefore)} to ${CurrencyFormatter.formatPkr(savingsAfter)}",
                createdAt = now
            )
        )

        return TransactionExecutionResult.Success(dao.getTransactionById(reversalTxId)!!)
    }

    /**
     * Ledger-safe edit:
     * Never silently overwrites financial figures.
     * - If only the description changed, updates the description and logs the prior text in AuditLog.
     * - If amount or person changed, atomically reverses the original transaction and posts the new corrected transaction.
     */
    suspend fun editTransaction(
        txId: Long,
        newAmountPaisa: Long,
        newPersonId: Long?,
        newDescription: String,
        allowOverpayment: Boolean = false
    ): TransactionExecutionResult {
        if (newAmountPaisa <= 0L) {
            return TransactionExecutionResult.Error("Amount must be greater than zero.")
        }
        return database.withTransaction {
            val original = dao.getTransactionById(txId)
                ?: return@withTransaction TransactionExecutionResult.Error("Transaction not found.")
            if (original.status == TransactionStatus.REVERSED) {
                return@withTransaction TransactionExecutionResult.Error("Cannot edit a reversed transaction.")
            }
            if (original.type == TransactionType.OPENING_BALANCE || original.type == TransactionType.REVERSAL) {
                return@withTransaction TransactionExecutionResult.Error("${original.type.label} transactions cannot be edited.")
            }

            val trimmedDesc = newDescription.trim().ifEmpty { original.description }
            if (original.amountPaisa == newAmountPaisa && original.personId == newPersonId) {
                val updated = original.copy(description = trimmedDesc)
                dao.updateTransaction(updated)
                dao.insertAuditLog(
                    AuditLogEntity(
                        action = "EDIT_TX",
                        entityType = "TRANSACTION",
                        entityId = original.id,
                        summary = "Edited description of ${original.txCode}",
                        details = "Previous: \"${original.description}\" -> New: \"$trimmedDesc\"",
                        createdAt = System.currentTimeMillis()
                    )
                )
                return@withTransaction TransactionExecutionResult.Success(updated)
            }

            val reversalResult = reverseTransactionInternal(
                txId = txId,
                reason = "Edited to ${CurrencyFormatter.formatPkr(newAmountPaisa)}"
            )
            if (reversalResult is TransactionExecutionResult.Error) {
                return@withTransaction reversalResult
            }

            val replacementResult = executeTransactionInternal(
                type = original.type,
                amountPaisa = newAmountPaisa,
                personId = newPersonId,
                description = trimmedDesc,
                allowOverpayment = allowOverpayment,
                idempotencyKey = "edit-${original.id}-${UUID.randomUUID()}"
            )
            if (replacementResult !is TransactionExecutionResult.Success) {
                // Throwing inside withTransaction rolls back the reversal atomically!
                val message = when (replacementResult) {
                    is TransactionExecutionResult.Error -> replacementResult.message
                    is TransactionExecutionResult.RequiresOverpaymentConfirmation ->
                        "OVERPAYMENT_REQUIRED:${replacementResult.personName}:${replacementResult.outstandingPaisa}:${replacementResult.repaymentPaisa}"
                    else -> "Edit failed"
                }
                throw LedgerRollbackException(message, replacementResult)
            }

            dao.insertAuditLog(
                AuditLogEntity(
                    action = "EDIT_TX",
                    entityType = "TRANSACTION",
                    entityId = replacementResult.transaction.id,
                    summary = "Edited ${original.txCode} -> ${replacementResult.transaction.txCode}",
                    details = "Old amount: ${CurrencyFormatter.formatPkr(original.amountPaisa)}, New amount: ${CurrencyFormatter.formatPkr(newAmountPaisa)}",
                    createdAt = System.currentTimeMillis()
                )
            )
            replacementResult
        }
    }

    suspend fun safeEditTransaction(
        txId: Long,
        newAmountPaisa: Long,
        newPersonId: Long?,
        newDescription: String,
        allowOverpayment: Boolean = false
    ): TransactionExecutionResult {
        return try {
            editTransaction(txId, newAmountPaisa, newPersonId, newDescription, allowOverpayment)
        } catch (ex: LedgerRollbackException) {
            ex.result
        }
    }

    suspend fun getEntriesForTransaction(txId: Long): List<TransactionEntryEntity> =
        dao.getEntriesForTransaction(txId)

    suspend fun getSnapshot(): Pair<FinancialSummary, List<PersonEntity>> {
        val balance = dao.getAccountBalance()?.savingsPaisa ?: 0L
        val people = dao.getAllPeopleSync()
        val receivables = people.sumOf { it.outstandingPaisa }
        return FinancialSummary(
            savingsPaisa = balance,
            totalReceivablesPaisa = receivables,
            totalFinancialPositionPaisa = balance + receivables
        ) to people
    }

    companion object {
        const val KEY_OPENING_SEEDED = "opening_balance_seeded"
        const val KEY_SCHEMA_VERSION = "schema_version"
        const val KEY_LAST_BACKUP_AT = "last_backup_at"
    }
}

private class LedgerRollbackException(
    message: String,
    val result: TransactionExecutionResult
) : RuntimeException(message)
