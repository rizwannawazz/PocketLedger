package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    // Account Balance
    @Query("SELECT * FROM account_balances WHERE id = 1")
    fun observeAccountBalance(): Flow<AccountBalanceEntity?>

    @Query("SELECT * FROM account_balances WHERE id = 1")
    suspend fun getAccountBalance(): AccountBalanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccountBalance(balance: AccountBalanceEntity)

    // People
    @Query("SELECT * FROM people ORDER BY outstandingPaisa DESC, name ASC")
    fun observeAllPeople(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people ORDER BY name ASC")
    suspend fun getAllPeopleSync(): List<PersonEntity>

    @Query("SELECT * FROM people WHERE id = :personId")
    fun observePerson(personId: Long): Flow<PersonEntity?>

    @Query("SELECT * FROM people WHERE id = :personId")
    suspend fun getPersonById(personId: Long): PersonEntity?

    @Query("SELECT * FROM people WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun getPersonByName(name: String): PersonEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPerson(person: PersonEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeople(people: List<PersonEntity>)

    @Update
    suspend fun updatePerson(person: PersonEntity)

    // Transactions
    @Query("SELECT * FROM transactions ORDER BY createdAt DESC, id DESC")
    fun observeAllTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE personId = :personId ORDER BY createdAt DESC, id DESC")
    fun observeTransactionsForPerson(personId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY createdAt ASC, id ASC")
    suspend fun getAllTransactionsSync(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :txId")
    suspend fun getTransactionById(txId: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getTransactionByIdempotencyKey(key: String): TransactionEntity?

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun getTransactionCount(): Int

    @Query("SELECT COUNT(*) FROM people")
    suspend fun getPeopleCount(): Int

    @Query("SELECT MAX(id) FROM transactions")
    suspend fun getMaxTransactionId(): Long?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransaction(tx: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(txs: List<TransactionEntity>)

    @Update
    suspend fun updateTransaction(tx: TransactionEntity)

    // Transaction Entries
    @Query("SELECT * FROM transaction_entries WHERE transactionId = :txId ORDER BY id ASC")
    suspend fun getEntriesForTransaction(txId: Long): List<TransactionEntryEntity>

    @Query("SELECT * FROM transaction_entries ORDER BY id ASC")
    suspend fun getAllTransactionEntriesSync(): List<TransactionEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactionEntries(entries: List<TransactionEntryEntity>)

    // Audit Logs
    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC, id DESC LIMIT 100")
    fun observeRecentAuditLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY id ASC")
    suspend fun getAllAuditLogsSync(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLogs(logs: List<AuditLogEntity>)

    // Metadata
    @Query("SELECT * FROM database_metadata WHERE `key` = :key")
    suspend fun getMetadata(key: String): DatabaseMetadataEntity?

    @Query("SELECT * FROM database_metadata")
    suspend fun getAllMetadataSync(): List<DatabaseMetadataEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadata(metadata: DatabaseMetadataEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllMetadata(items: List<DatabaseMetadataEntity>)

    // Full Wipe for Backup Restore
    @Query("DELETE FROM transaction_entries")
    suspend fun deleteAllTransactionEntries()

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    @Query("DELETE FROM people")
    suspend fun deleteAllPeople()

    @Query("DELETE FROM account_balances")
    suspend fun deleteAllAccountBalances()

    @Query("DELETE FROM audit_logs")
    suspend fun deleteAllAuditLogs()

    @Query("DELETE FROM database_metadata")
    suspend fun deleteAllMetadata()
}
