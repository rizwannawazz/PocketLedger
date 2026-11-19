package com.example.data.local

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.example.domain.DateTimeFormatterUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class BackupPreview(
    val exportedAt: Long,
    val schemaVersion: Int,
    val savingsPaisa: Long,
    val totalReceivablesPaisa: Long,
    val peopleCount: Int,
    val transactionCount: Int,
    val checksumVerified: Boolean,
    val rawJson: String
)

sealed class BackupParseResult {
    data class Valid(val preview: BackupPreview) : BackupParseResult()
    data class Invalid(val error: String) : BackupParseResult()
}

class BackupManager(
    private val context: Context,
    private val database: LedgerDatabase,
    private val dao: LedgerDao = database.ledgerDao()
) {
    suspend fun exportToJson(): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val balance = dao.getAccountBalance() ?: AccountBalanceEntity(1, 0L, now)
        val people = dao.getAllPeopleSync()
        val transactions = dao.getAllTransactionsSync()
        val entries = dao.getAllTransactionEntriesSync()
        val auditLogs = dao.getAllAuditLogsSync()
        val metadata = dao.getAllMetadataSync()

        val payload = JSONObject().apply {
            put("app", "PocketLedger")
            put("schemaVersion", 1)
            put("exportedAt", now)
            put(
                "accountBalance",
                JSONObject().apply {
                    put("id", balance.id)
                    put("savingsPaisa", balance.savingsPaisa)
                    put("updatedAt", balance.updatedAt)
                }
            )
            put(
                "people",
                JSONArray().apply {
                    people.forEach { p ->
                        put(
                            JSONObject().apply {
                                put("id", p.id)
                                put("name", p.name)
                                put("notes", p.notes)
                                put("totalLentPaisa", p.totalLentPaisa)
                                put("totalReturnedPaisa", p.totalReturnedPaisa)
                                put("outstandingPaisa", p.outstandingPaisa)
                                put("createdAt", p.createdAt)
                                put("updatedAt", p.updatedAt)
                            }
                        )
                    }
                }
            )
            put(
                "transactions",
                JSONArray().apply {
                    transactions.forEach { tx ->
                        put(
                            JSONObject().apply {
                                put("id", tx.id)
                                put("txCode", tx.txCode)
                                put("type", tx.type.name)
                                put("personId", tx.personId ?: JSONObject.NULL)
                                put("personNameSnapshot", tx.personNameSnapshot ?: JSONObject.NULL)
                                put("amountPaisa", tx.amountPaisa)
                                put("description", tx.description)
                                put("savingsBeforePaisa", tx.savingsBeforePaisa)
                                put("savingsAfterPaisa", tx.savingsAfterPaisa)
                                put("receivableBeforePaisa", tx.receivableBeforePaisa ?: JSONObject.NULL)
                                put("receivableAfterPaisa", tx.receivableAfterPaisa ?: JSONObject.NULL)
                                put("status", tx.status.name)
                                put("reversedByTxId", tx.reversedByTxId ?: JSONObject.NULL)
                                put("reversesTxId", tx.reversesTxId ?: JSONObject.NULL)
                                put("idempotencyKey", tx.idempotencyKey)
                                put("createdAt", tx.createdAt)
                            }
                        )
                    }
                }
            )
            put(
                "transactionEntries",
                JSONArray().apply {
                    entries.forEach { e ->
                        put(
                            JSONObject().apply {
                                put("id", e.id)
                                put("transactionId", e.transactionId)
                                put("accountType", e.accountType.name)
                                put("personId", e.personId ?: JSONObject.NULL)
                                put("entrySide", e.entrySide.name)
                                put("amountPaisa", e.amountPaisa)
                                put("balanceBeforePaisa", e.balanceBeforePaisa)
                                put("balanceAfterPaisa", e.balanceAfterPaisa)
                                put("createdAt", e.createdAt)
                            }
                        )
                    }
                }
            )
            put(
                "auditLogs",
                JSONArray().apply {
                    auditLogs.forEach { log ->
                        put(
                            JSONObject().apply {
                                put("id", log.id)
                                put("action", log.action)
                                put("entityType", log.entityType)
                                put("entityId", log.entityId ?: JSONObject.NULL)
                                put("summary", log.summary)
                                put("details", log.details)
                                put("createdAt", log.createdAt)
                            }
                        )
                    }
                }
            )
            put(
                "metadata",
                JSONArray().apply {
                    metadata.forEach { m ->
                        put(
                            JSONObject().apply {
                                put("key", m.key)
                                put("value", m.value)
                                put("updatedAt", m.updatedAt)
                            }
                        )
                    }
                }
            )
        }

        val checksum = sha256(payload.toString())
        val root = JSONObject().apply {
            put("integrity", JSONObject().apply {
                put("algorithm", "SHA-256")
                put("checksum", checksum)
            })
            put("payload", payload)
        }

        database.withTransaction {
            dao.upsertMetadata(
                DatabaseMetadataEntity(
                    key = LedgerRepository.KEY_LAST_BACKUP_AT,
                    value = now.toString(),
                    updatedAt = now
                )
            )
            dao.insertAuditLog(
                AuditLogEntity(
                    action = "BACKUP_EXPORT",
                    entityType = "SYSTEM",
                    entityId = null,
                    summary = "Exported local JSON backup (${transactions.size} transactions)",
                    details = "People: ${people.size}, Savings: ${balance.savingsPaisa / 100} PKR",
                    createdAt = now
                )
            )
        }

        root.toString(2)
    }

    suspend fun writeBackupToUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val json = exportToJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Unable to open destination file for writing.")
        }
    }

    suspend fun createShareableBackupUri(): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val json = exportToJson()
            val dir = File(context.cacheDir, "backups").apply { mkdirs() }
            val file = File(dir, "pocketledger_backup_${DateTimeFormatterUtil.formatFileTimestamp()}.json")
            file.writeText(json, Charsets.UTF_8)
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }
    }

    suspend fun readAndValidateBackupUri(uri: Uri): BackupParseResult = withContext(Dispatchers.IO) {
        try {
            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: return@withContext BackupParseResult.Invalid("Could not read selected backup file.")
            validateBackupJson(raw)
        } catch (ex: Exception) {
            BackupParseResult.Invalid("Failed to read backup: ${ex.localizedMessage ?: "Invalid file"}")
        }
    }

    fun validateBackupJson(rawJson: String): BackupParseResult {
        return try {
            val root = JSONObject(rawJson)
            val integrity = root.optJSONObject("integrity")
            val payload = root.optJSONObject("payload")
                ?: return BackupParseResult.Invalid("Missing backup payload section.")

            if (payload.optString("app") != "PocketLedger") {
                return BackupParseResult.Invalid("This file is not a valid PocketLedger backup.")
            }
            val schemaVersion = payload.optInt("schemaVersion", -1)
            if (schemaVersion != 1) {
                return BackupParseResult.Invalid("Unsupported backup schema version ($schemaVersion).")
            }

            val expectedChecksum = integrity?.optString("checksum").orEmpty()
            val actualChecksum = sha256(payload.toString())
            val checksumVerified = expectedChecksum.isNotEmpty() && expectedChecksum == actualChecksum

            val balanceObj = payload.optJSONObject("accountBalance")
                ?: return BackupParseResult.Invalid("Missing account balance in backup.")
            val savingsPaisa = balanceObj.getLong("savingsPaisa")
            if (savingsPaisa < 0L) {
                return BackupParseResult.Invalid("Backup contains invalid negative savings.")
            }

            val peopleArr = payload.getJSONArray("people")
            var totalReceivables = 0L
            for (i in 0 until peopleArr.length()) {
                val p = peopleArr.getJSONObject(i)
                if (p.getString("name").isBlank()) {
                    return BackupParseResult.Invalid("Backup contains a person with an empty name.")
                }
                totalReceivables += p.getLong("outstandingPaisa")
            }

            val txArr = payload.getJSONArray("transactions")
            val seenCodes = HashSet<String>()
            for (i in 0 until txArr.length()) {
                val tx = txArr.getJSONObject(i)
                val code = tx.getString("txCode")
                if (!seenCodes.add(code)) {
                    return BackupParseResult.Invalid("Backup contains duplicate transaction ID ($code).")
                }
                TransactionType.valueOf(tx.getString("type"))
                TransactionStatus.valueOf(tx.getString("status"))
            }

            BackupParseResult.Valid(
                BackupPreview(
                    exportedAt = payload.optLong("exportedAt", System.currentTimeMillis()),
                    schemaVersion = schemaVersion,
                    savingsPaisa = savingsPaisa,
                    totalReceivablesPaisa = totalReceivables,
                    peopleCount = peopleArr.length(),
                    transactionCount = txArr.length(),
                    checksumVerified = checksumVerified,
                    rawJson = rawJson
                )
            )
        } catch (ex: Exception) {
            BackupParseResult.Invalid("Corrupted or invalid JSON backup (${ex.localizedMessage ?: "parse error"}). ")
        }
    }

    suspend fun restoreFromBackup(rawJson: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val validation = validateBackupJson(rawJson)
            if (validation is BackupParseResult.Invalid) {
                error(validation.error)
            }

            val root = JSONObject(rawJson)
            val payload = root.getJSONObject("payload")
            val balanceObj = payload.getJSONObject("accountBalance")
            val peopleArr = payload.getJSONArray("people")
            val txArr = payload.getJSONArray("transactions")
            val entriesArr = payload.optJSONArray("transactionEntries") ?: JSONArray()
            val auditArr = payload.optJSONArray("auditLogs") ?: JSONArray()
            val metaArr = payload.optJSONArray("metadata") ?: JSONArray()

            val balance = AccountBalanceEntity(
                id = 1,
                savingsPaisa = balanceObj.getLong("savingsPaisa"),
                updatedAt = balanceObj.optLong("updatedAt", System.currentTimeMillis())
            )

            val people = buildList {
                for (i in 0 until peopleArr.length()) {
                    val o = peopleArr.getJSONObject(i)
                    add(
                        PersonEntity(
                            id = o.getLong("id"),
                            name = o.getString("name"),
                            notes = o.optString("notes", ""),
                            totalLentPaisa = o.getLong("totalLentPaisa"),
                            totalReturnedPaisa = o.getLong("totalReturnedPaisa"),
                            outstandingPaisa = o.getLong("outstandingPaisa"),
                            createdAt = o.getLong("createdAt"),
                            updatedAt = o.getLong("updatedAt")
                        )
                    )
                }
            }

            val seenKeys = HashSet<String>()
            val transactions = buildList {
                for (i in 0 until txArr.length()) {
                    val o = txArr.getJSONObject(i)
                    val key = o.getString("idempotencyKey")
                    if (!seenKeys.add(key)) continue
                    add(
                        TransactionEntity(
                            id = o.getLong("id"),
                            txCode = o.getString("txCode"),
                            type = TransactionType.valueOf(o.getString("type")),
                            personId = o.optNullableLong("personId"),
                            personNameSnapshot = o.optNullableString("personNameSnapshot"),
                            amountPaisa = o.getLong("amountPaisa"),
                            description = o.getString("description"),
                            savingsBeforePaisa = o.getLong("savingsBeforePaisa"),
                            savingsAfterPaisa = o.getLong("savingsAfterPaisa"),
                            receivableBeforePaisa = o.optNullableLong("receivableBeforePaisa"),
                            receivableAfterPaisa = o.optNullableLong("receivableAfterPaisa"),
                            status = TransactionStatus.valueOf(o.getString("status")),
                            reversedByTxId = o.optNullableLong("reversedByTxId"),
                            reversesTxId = o.optNullableLong("reversesTxId"),
                            idempotencyKey = key,
                            createdAt = o.getLong("createdAt")
                        )
                    )
                }
            }

            val entries = buildList {
                for (i in 0 until entriesArr.length()) {
                    val o = entriesArr.getJSONObject(i)
                    add(
                        TransactionEntryEntity(
                            id = o.getLong("id"),
                            transactionId = o.getLong("transactionId"),
                            accountType = AccountType.valueOf(o.getString("accountType")),
                            personId = o.optNullableLong("personId"),
                            entrySide = EntrySide.valueOf(o.getString("entrySide")),
                            amountPaisa = o.getLong("amountPaisa"),
                            balanceBeforePaisa = o.getLong("balanceBeforePaisa"),
                            balanceAfterPaisa = o.getLong("balanceAfterPaisa"),
                            createdAt = o.getLong("createdAt")
                        )
                    )
                }
            }

            val auditLogs = buildList {
                for (i in 0 until auditArr.length()) {
                    val o = auditArr.getJSONObject(i)
                    add(
                        AuditLogEntity(
                            id = o.getLong("id"),
                            action = o.getString("action"),
                            entityType = o.getString("entityType"),
                            entityId = o.optNullableLong("entityId"),
                            summary = o.getString("summary"),
                            details = o.getString("details"),
                            createdAt = o.getLong("createdAt")
                        )
                    )
                }
            }

            val metadata = buildList {
                for (i in 0 until metaArr.length()) {
                    val o = metaArr.getJSONObject(i)
                    add(
                        DatabaseMetadataEntity(
                            key = o.getString("key"),
                            value = o.getString("value"),
                            updatedAt = o.getLong("updatedAt")
                        )
                    )
                }
            }

            database.withTransaction {
                dao.deleteAllTransactionEntries()
                dao.deleteAllTransactions()
                dao.deleteAllPeople()
                dao.deleteAllAccountBalances()
                dao.deleteAllAuditLogs()
                dao.deleteAllMetadata()

                dao.upsertAccountBalance(balance)
                if (people.isNotEmpty()) dao.insertPeople(people)
                if (transactions.isNotEmpty()) dao.insertTransactions(transactions)
                if (entries.isNotEmpty()) dao.insertTransactionEntries(entries)
                if (auditLogs.isNotEmpty()) dao.insertAuditLogs(auditLogs)
                if (metadata.isNotEmpty()) dao.insertAllMetadata(metadata)

                val now = System.currentTimeMillis()
                dao.upsertMetadata(
                    DatabaseMetadataEntity(
                        key = LedgerRepository.KEY_OPENING_SEEDED,
                        value = "true",
                        updatedAt = now
                    )
                )
                dao.insertAuditLog(
                    AuditLogEntity(
                        action = "BACKUP_RESTORE",
                        entityType = "SYSTEM",
                        entityId = null,
                        summary = "Restored offline backup (${transactions.size} transactions, ${people.size} people)",
                        details = "Savings restored to ${balance.savingsPaisa / 100} PKR",
                        createdAt = now
                    )
                )
            }
            Unit
        }
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (isNull(key) || !has(key)) null else optLong(key)

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key) || !has(key)) null else optString(key)
}
