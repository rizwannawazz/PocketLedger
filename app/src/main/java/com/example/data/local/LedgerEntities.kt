package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class TransactionType(val label: String) {
    LENT("Money Lent"),
    RETURNED("Money Returned"),
    SAVINGS_ADD("Added to Savings"),
    SAVINGS_WITHDRAW("Withdrawn from Savings"),
    OPENING_BALANCE("Opening Balance"),
    REVERSAL("Reversal")
}

enum class TransactionStatus {
    ACTIVE,
    REVERSED
}

enum class AccountType {
    SAVINGS,
    RECEIVABLE
}

enum class EntrySide {
    DEBIT,
    CREDIT
}

@Entity(tableName = "account_balances")
data class AccountBalanceEntity(
    @PrimaryKey val id: Int = 1,
    val savingsPaisa: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "people",
    indices = [Index(value = ["name"])]
)
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val notes: String = "",
    val totalLentPaisa: Long = 0L,
    val totalReturnedPaisa: Long = 0L,
    val outstandingPaisa: Long = 0L,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["txCode"], unique = true),
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["personId"]),
        Index(value = ["createdAt"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val txCode: String,
    val type: TransactionType,
    val personId: Long? = null,
    val personNameSnapshot: String? = null,
    val amountPaisa: Long,
    val description: String,
    val savingsBeforePaisa: Long,
    val savingsAfterPaisa: Long,
    val receivableBeforePaisa: Long? = null,
    val receivableAfterPaisa: Long? = null,
    val status: TransactionStatus = TransactionStatus.ACTIVE,
    val reversedByTxId: Long? = null,
    val reversesTxId: Long? = null,
    val idempotencyKey: String,
    val createdAt: Long
)

@Entity(
    tableName = "transaction_entries",
    indices = [Index(value = ["transactionId"]), Index(value = ["personId"])]
)
data class TransactionEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val accountType: AccountType,
    val personId: Long? = null,
    val entrySide: EntrySide,
    val amountPaisa: Long,
    val balanceBeforePaisa: Long,
    val balanceAfterPaisa: Long,
    val createdAt: Long
)

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["createdAt"])]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val action: String,
    val entityType: String,
    val entityId: Long? = null,
    val summary: String,
    val details: String,
    val createdAt: Long
)

@Entity(tableName = "database_metadata")
data class DatabaseMetadataEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long
)

class LedgerTypeConverters {
    @TypeConverter
    fun fromTransactionType(type: TransactionType): String = type.name

    @TypeConverter
    fun toTransactionType(raw: String): TransactionType = TransactionType.valueOf(raw)

    @TypeConverter
    fun fromTransactionStatus(status: TransactionStatus): String = status.name

    @TypeConverter
    fun toTransactionStatus(raw: String): TransactionStatus = TransactionStatus.valueOf(raw)

    @TypeConverter
    fun fromAccountType(accountType: AccountType): String = accountType.name

    @TypeConverter
    fun toAccountType(raw: String): AccountType = AccountType.valueOf(raw)

    @TypeConverter
    fun fromEntrySide(side: EntrySide): String = side.name

    @TypeConverter
    fun toEntrySide(raw: String): EntrySide = EntrySide.valueOf(raw)
}
