package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BackupManager
import com.example.data.local.BackupParseResult
import com.example.data.local.LedgerDatabase
import com.example.data.local.LedgerRepository
import com.example.data.local.TransactionExecutionResult
import com.example.data.local.TransactionType
import com.example.domain.CurrencyFormatter
import com.example.domain.OfflineCommandParser
import com.example.domain.ParsedCommandResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: LedgerDatabase
    private lateinit var repository: LedgerRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LedgerRepository(database)
        backupManager = BackupManager(context, database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `app name matches PocketLedger`() {
        assertEquals("PocketLedger", context.getString(R.string.app_name))
    }

    @Test
    fun `initial seed inserts opening balances once and never duplicates`() = runBlocking {
        repository.ensureInitialDataSeeded()
        repository.ensureInitialDataSeeded()

        val (summary, people) = repository.getSnapshot()
        assertEquals(CurrencyFormatter.pkrToPaisa(224_000L), summary.savingsPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(158_000L), summary.totalReceivablesPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(382_000L), summary.totalFinancialPositionPaisa)
        assertEquals(4, people.size)
        assertEquals(5, database.ledgerDao().getTransactionCount())
    }

    @Test
    fun `all four accounting scenarios calculate exact PKR balances`() = runBlocking {
        repository.ensureInitialDataSeeded()
        val jack = repository.getSnapshot().second.first { it.name == "Jack" }

        // Scenario 1: Lend Jack 5,000
        val res1 = repository.executeTransaction(
            type = TransactionType.LENT,
            amountPaisa = CurrencyFormatter.pkrToPaisa(5_000L),
            personId = jack.id,
            description = "Lent to Jack"
        )
        assertTrue(res1 is TransactionExecutionResult.Success)
        var (summary, people) = repository.getSnapshot()
        assertEquals(CurrencyFormatter.pkrToPaisa(219_000L), summary.savingsPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(81_000L), people.first { it.id == jack.id }.outstandingPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(382_000L), summary.totalFinancialPositionPaisa)

        // Scenario 2: Jack returns 10,000
        val res2 = repository.executeTransaction(
            type = TransactionType.RETURNED,
            amountPaisa = CurrencyFormatter.pkrToPaisa(10_000L),
            personId = jack.id,
            description = "Jack repaid"
        )
        assertTrue(res2 is TransactionExecutionResult.Success)
        val snap2 = repository.getSnapshot()
        summary = snap2.first
        people = snap2.second
        assertEquals(CurrencyFormatter.pkrToPaisa(229_000L), summary.savingsPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(71_000L), people.first { it.id == jack.id }.outstandingPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(382_000L), summary.totalFinancialPositionPaisa)

        // Scenario 3: Add 10,000 to savings
        val res3 = repository.executeTransaction(
            type = TransactionType.SAVINGS_ADD,
            amountPaisa = CurrencyFormatter.pkrToPaisa(10_000L),
            description = "Added to savings"
        )
        assertTrue(res3 is TransactionExecutionResult.Success)
        summary = repository.getSnapshot().first
        assertEquals(CurrencyFormatter.pkrToPaisa(239_000L), summary.savingsPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(392_000L), summary.totalFinancialPositionPaisa)

        // Scenario 4: Withdraw 5,000 from savings
        val res4 = repository.executeTransaction(
            type = TransactionType.SAVINGS_WITHDRAW,
            amountPaisa = CurrencyFormatter.pkrToPaisa(5_000L),
            description = "Withdrew from savings"
        )
        assertTrue(res4 is TransactionExecutionResult.Success)
        summary = repository.getSnapshot().first
        assertEquals(CurrencyFormatter.pkrToPaisa(234_000L), summary.savingsPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(387_000L), summary.totalFinancialPositionPaisa)
    }

    @Test
    fun `negative savings and unconfirmed overpayment are blocked and reversals restore state`() = runBlocking {
        repository.ensureInitialDataSeeded()
        val matt = repository.getSnapshot().second.first { it.name == "Matt" }

        // Cannot withdraw more than 224,000
        val negRes = repository.executeTransaction(
            type = TransactionType.SAVINGS_WITHDRAW,
            amountPaisa = CurrencyFormatter.pkrToPaisa(300_000L)
        )
        assertTrue(negRes is TransactionExecutionResult.Error)

        // Repayment exceeding Matt's 12,000 requires explicit confirmation
        val overRes = repository.executeTransaction(
            type = TransactionType.RETURNED,
            amountPaisa = CurrencyFormatter.pkrToPaisa(15_000L),
            personId = matt.id
        )
        assertTrue(overRes is TransactionExecutionResult.RequiresOverpaymentConfirmation)

        // Lend Matt 3,000 then reverse it
        val lendRes = repository.executeTransaction(
            type = TransactionType.LENT,
            amountPaisa = CurrencyFormatter.pkrToPaisa(3_000L),
            personId = matt.id,
            idempotencyKey = "unique-key-1"
        ) as TransactionExecutionResult.Success

        // Duplicate idempotency key returns original without double-applying
        repository.executeTransaction(
            type = TransactionType.LENT,
            amountPaisa = CurrencyFormatter.pkrToPaisa(3_000L),
            personId = matt.id,
            idempotencyKey = "unique-key-1"
        )
        assertEquals(CurrencyFormatter.pkrToPaisa(221_000L), repository.getSnapshot().first.savingsPaisa)

        val revRes = repository.reverseTransaction(lendRes.transaction.id)
        assertTrue(revRes is TransactionExecutionResult.Success)
        val (summary, people) = repository.getSnapshot()
        assertEquals(CurrencyFormatter.pkrToPaisa(224_000L), summary.savingsPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(12_000L), people.first { it.id == matt.id }.outstandingPaisa)
    }

    @Test
    fun `offline Roman Urdu and English parser interprets commands accurately`() = runBlocking {
        repository.ensureInitialDataSeeded()
        val people = repository.getSnapshot().second

        val lendCmd = OfflineCommandParser.parse("Jack ko 5000 rupay udhar diye.", people)
        assertTrue(lendCmd is ParsedCommandResult.TransactionPreview)
        lendCmd as ParsedCommandResult.TransactionPreview
        assertEquals(TransactionType.LENT, lendCmd.type)
        assertEquals("Jack", lendCmd.matchedPerson?.name)
        assertEquals(CurrencyFormatter.pkrToPaisa(5_000L), lendCmd.amountPaisa)

        val returnCmd = OfflineCommandParser.parse("Jack ne 10000 wapis kar diye.", people)
        assertTrue(returnCmd is ParsedCommandResult.TransactionPreview)
        returnCmd as ParsedCommandResult.TransactionPreview
        assertEquals(TransactionType.RETURNED, returnCmd.type)
        assertEquals(CurrencyFormatter.pkrToPaisa(10_000L), returnCmd.amountPaisa)

        val addCmd = OfflineCommandParser.parse("Savings mein 15000 add karo.", people)
        assertTrue(addCmd is ParsedCommandResult.TransactionPreview)
        addCmd as ParsedCommandResult.TransactionPreview
        assertEquals(TransactionType.SAVINGS_ADD, addCmd.type)
        assertEquals(CurrencyFormatter.pkrToPaisa(15_000L), addCmd.amountPaisa)

        val withdrawCmd = OfflineCommandParser.parse("Savings se 5000 nikal lo.", people)
        assertTrue(withdrawCmd is ParsedCommandResult.TransactionPreview)
        withdrawCmd as ParsedCommandResult.TransactionPreview
        assertEquals(TransactionType.SAVINGS_WITHDRAW, withdrawCmd.type)
        assertEquals(CurrencyFormatter.pkrToPaisa(5_000L), withdrawCmd.amountPaisa)

        val queryJack = OfflineCommandParser.parse("Jack ka total udhar kitna hai?", people)
        assertTrue(queryJack is ParsedCommandResult.BalanceQuery.PersonReceivable)

        val querySavings = OfflineCommandParser.parse("Meri total savings kitni hain?", people)
        assertTrue(querySavings is ParsedCommandResult.BalanceQuery.Savings)

        val queryTotal = OfflineCommandParser.parse("Total financial position kya hai?", people)
        assertTrue(queryTotal is ParsedCommandResult.BalanceQuery.TotalFinancialPosition)
    }

    @Test
    fun `backup export validates checksum and restores database cleanly`() = runBlocking {
        repository.ensureInitialDataSeeded()
        val jack = repository.getSnapshot().second.first { it.name == "Jack" }
        repository.executeTransaction(
            type = TransactionType.LENT,
            amountPaisa = CurrencyFormatter.pkrToPaisa(5_000L),
            personId = jack.id
        )

        val json = backupManager.exportToJson()
        val parsed = backupManager.validateBackupJson(json)
        assertTrue(parsed is BackupParseResult.Valid)
        parsed as BackupParseResult.Valid
        assertTrue(parsed.preview.checksumVerified)
        assertEquals(CurrencyFormatter.pkrToPaisa(219_000L), parsed.preview.savingsPaisa)

        // Mutate DB further, then restore from backup and verify rollback to 219,000
        repository.executeTransaction(
            type = TransactionType.SAVINGS_ADD,
            amountPaisa = CurrencyFormatter.pkrToPaisa(50_000L)
        )
        assertEquals(CurrencyFormatter.pkrToPaisa(269_000L), repository.getSnapshot().first.savingsPaisa)

        val restoreRes = backupManager.restoreFromBackup(json)
        assertTrue(restoreRes.isSuccess)
        val (restoredSummary, restoredPeople) = repository.getSnapshot()
        assertEquals(CurrencyFormatter.pkrToPaisa(219_000L), restoredSummary.savingsPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(81_000L), restoredPeople.first { it.name == "Jack" }.outstandingPaisa)
        assertEquals(CurrencyFormatter.pkrToPaisa(382_000L), restoredSummary.totalFinancialPositionPaisa)
    }
}
