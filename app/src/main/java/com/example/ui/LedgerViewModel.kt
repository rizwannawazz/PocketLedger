package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AuditLogEntity
import com.example.data.local.BackupManager
import com.example.data.local.BackupParseResult
import com.example.data.local.BackupPreview
import com.example.data.local.FinancialSummary
import com.example.data.local.LedgerDatabase
import com.example.data.local.LedgerRepository
import com.example.data.local.PersonEntity
import com.example.data.local.PersonMutationResult
import com.example.data.local.SecurityPreferences
import com.example.data.local.SecuritySettings
import com.example.data.local.ThemePreference
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionEntryEntity
import com.example.data.local.TransactionExecutionResult
import com.example.data.local.TransactionType
import com.example.domain.CurrencyFormatter
import com.example.domain.OfflineCommandParser
import com.example.domain.ParsedCommandResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class PendingOverpayment(
    val type: TransactionType,
    val personId: Long,
    val personName: String,
    val outstandingPaisa: Long,
    val repaymentPaisa: Long,
    val description: String,
    val editingTxId: Long? = null,
    val assistantMessageId: String? = null
)

enum class PreviewActionStatus {
    PENDING_CONFIRMATION,
    CONFIRMED,
    CANCELLED
}

data class AssistantChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val preview: ParsedCommandResult.TransactionPreview? = null,
    val previewStatus: PreviewActionStatus = PreviewActionStatus.PENDING_CONFIRMATION,
    val suggestions: List<String> = emptyList(),
    val balanceHighlightTitle: String? = null,
    val balanceHighlightValue: String? = null
)

data class LedgerUiState(
    val isInitialized: Boolean = false,
    val summary: FinancialSummary = FinancialSummary(),
    val people: List<PersonEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val savingsTransactions: List<TransactionEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val securitySettings: SecuritySettings = SecuritySettings(),
    val isUnlocked: Boolean = true,
    val balancesMasked: Boolean = false
)

class LedgerViewModel(application: Application) : AndroidViewModel(application) {
    private val database = LedgerDatabase.getInstance(application)
    private val repository = LedgerRepository(database)
    private val backupManager = BackupManager(application, database)
    private val securityPreferences = SecurityPreferences(application)

    private val _isInitialized = MutableStateFlow(false)
    private val _isUnlocked = MutableStateFlow(true)
    private val _balancesMasked = MutableStateFlow(false)
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _overpaymentPrompt = MutableStateFlow<PendingOverpayment?>(null)
    private val _backupPreview = MutableStateFlow<BackupPreview?>(null)
    private val _assistantMessages = MutableStateFlow(
        listOf(
            AssistantChatMessage(
                isUser = false,
                text = "Offline Transaction Assistant ready. Enter commands in Roman Urdu or English. Nothing is saved until you confirm the preview.",
                suggestions = listOf(
                    "Jack ko 5000 rupay udhar diye",
                    "Jack ne 10000 wapis kar diye",
                    "Savings mein 15000 add karo",
                    "Meri total savings batao"
                )
            )
        )
    )

    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()
    val overpaymentPrompt: StateFlow<PendingOverpayment?> = _overpaymentPrompt.asStateFlow()
    val backupPreview: StateFlow<BackupPreview?> = _backupPreview.asStateFlow()
    val assistantMessages: StateFlow<List<AssistantChatMessage>> = _assistantMessages.asStateFlow()

    private val baseDataFlow = combine(
        repository.financialSummaryFlow,
        repository.peopleFlow,
        repository.transactionsFlow,
        repository.savingsTransactionsFlowCompat(),
        repository.auditLogsFlow
    ) { summary, people, txs, savingsTxs, logs ->
        DataBundle(summary, people, txs, savingsTxs, logs)
    }

    val uiState: StateFlow<LedgerUiState> = combine(
        _isInitialized,
        baseDataFlow,
        securityPreferences.settingsFlow,
        _isUnlocked,
        _balancesMasked
    ) { initialized, bundle, secSettings, unlocked, masked ->
        LedgerUiState(
            isInitialized = initialized,
            summary = bundle.summary,
            people = bundle.people,
            transactions = bundle.transactions,
            savingsTransactions = bundle.savingsTransactions,
            auditLogs = bundle.auditLogs,
            securitySettings = secSettings,
            isUnlocked = unlocked,
            balancesMasked = masked
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LedgerUiState()
    )

    init {
        viewModelScope.launch {
            val sec = securityPreferences.settingsFlow.first()
            _isUnlocked.value = !sec.pinEnabled
            _balancesMasked.value = sec.maskBalancesOnStart
            repository.ensureInitialDataSeeded()
            _isInitialized.value = true
        }
    }

    fun clearFeedback() {
        _snackbarMessage.value = null
        _errorMessage.value = null
    }

    fun toggleBalancesMasked() {
        val next = !_balancesMasked.value
        _balancesMasked.value = next
        viewModelScope.launch {
            securityPreferences.setMaskBalancesOnStart(next)
        }
    }

    fun unlockWithPin(pin: String): Boolean {
        val current = uiState.value.securitySettings
        val valid = securityPreferences.verifyPin(pin, current)
        if (valid) {
            _isUnlocked.value = true
        }
        return valid
    }

    fun setPin(pin: String) {
        if (pin.length != 4 || !pin.all { it.isDigit() }) {
            _errorMessage.value = "PIN must be 4 digits."
            return
        }
        viewModelScope.launch {
            securityPreferences.setPin(pin)
            _isUnlocked.value = true
            _snackbarMessage.value = "App PIN lock enabled."
        }
    }

    fun disablePin() {
        viewModelScope.launch {
            securityPreferences.disablePin()
            _isUnlocked.value = true
            _snackbarMessage.value = "App PIN lock removed."
        }
    }

    fun setThemePreference(pref: ThemePreference) {
        viewModelScope.launch {
            securityPreferences.setThemePreference(pref)
        }
    }

    fun addPerson(name: String, notes: String, onCreated: ((PersonEntity) -> Unit)? = null) {
        viewModelScope.launch {
            when (val res = repository.addPerson(name, notes)) {
                is PersonMutationResult.Success -> {
                    _snackbarMessage.value = "${res.person.name} added to Receivables."
                    onCreated?.invoke(res.person)
                }
                is PersonMutationResult.Error -> _errorMessage.value = res.message
            }
        }
    }

    fun updatePerson(personId: Long, newName: String, newNotes: String, onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            when (val res = repository.updatePerson(personId, newName, newNotes)) {
                is PersonMutationResult.Success -> {
                    _snackbarMessage.value = "Updated ${res.person.name}."
                    onDone?.invoke()
                }
                is PersonMutationResult.Error -> _errorMessage.value = res.message
            }
        }
    }

    fun submitTransaction(
        type: TransactionType,
        amountPaisa: Long,
        personId: Long? = null,
        description: String = "",
        allowOverpayment: Boolean = false,
        onSuccess: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            when (
                val res = repository.executeTransaction(
                    type = type,
                    amountPaisa = amountPaisa,
                    personId = personId,
                    description = description,
                    allowOverpayment = allowOverpayment
                )
            ) {
                is TransactionExecutionResult.Success -> {
                    _snackbarMessage.value = "${res.transaction.txCode} saved (${CurrencyFormatter.formatPkr(amountPaisa)})."
                    onSuccess?.invoke()
                }
                is TransactionExecutionResult.RequiresOverpaymentConfirmation -> {
                    _overpaymentPrompt.value = PendingOverpayment(
                        type = type,
                        personId = personId!!,
                        personName = res.personName,
                        outstandingPaisa = res.outstandingPaisa,
                        repaymentPaisa = res.repaymentPaisa,
                        description = description
                    )
                }
                is TransactionExecutionResult.Error -> {
                    _errorMessage.value = res.message
                }
            }
        }
    }

    fun confirmOverpayment() {
        val pending = _overpaymentPrompt.value ?: return
        _overpaymentPrompt.value = null
        when {
            pending.assistantMessageId != null -> {
                confirmAssistantPreview(pending.assistantMessageId, allowOverpayment = true)
            }
            pending.editingTxId != null -> {
                editTransaction(
                    txId = pending.editingTxId,
                    newAmountPaisa = pending.repaymentPaisa,
                    newPersonId = pending.personId,
                    newDescription = pending.description,
                    allowOverpayment = true
                )
            }
            else -> {
                submitTransaction(
                    type = pending.type,
                    amountPaisa = pending.repaymentPaisa,
                    personId = pending.personId,
                    description = pending.description,
                    allowOverpayment = true
                )
            }
        }
    }

    fun dismissOverpayment() {
        _overpaymentPrompt.value = null
    }

    fun editTransaction(
        txId: Long,
        newAmountPaisa: Long,
        newPersonId: Long?,
        newDescription: String,
        allowOverpayment: Boolean = false,
        onSuccess: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            when (
                val res = repository.safeEditTransaction(
                    txId = txId,
                    newAmountPaisa = newAmountPaisa,
                    newPersonId = newPersonId,
                    newDescription = newDescription,
                    allowOverpayment = allowOverpayment
                )
            ) {
                is TransactionExecutionResult.Success -> {
                    _snackbarMessage.value = "Updated ledger (${res.transaction.txCode})."
                    onSuccess?.invoke()
                }
                is TransactionExecutionResult.RequiresOverpaymentConfirmation -> {
                    _overpaymentPrompt.value = PendingOverpayment(
                        type = TransactionType.RETURNED,
                        personId = newPersonId!!,
                        personName = res.personName,
                        outstandingPaisa = res.outstandingPaisa,
                        repaymentPaisa = res.repaymentPaisa,
                        description = newDescription,
                        editingTxId = txId
                    )
                }
                is TransactionExecutionResult.Error -> {
                    _errorMessage.value = res.message
                }
            }
        }
    }

    fun reverseTransaction(txId: Long, onSuccess: (() -> Unit)? = null) {
        viewModelScope.launch {
            when (val res = repository.reverseTransaction(txId)) {
                is TransactionExecutionResult.Success -> {
                    _snackbarMessage.value = "Transaction reversed (${res.transaction.txCode})."
                    onSuccess?.invoke()
                }
                is TransactionExecutionResult.Error -> _errorMessage.value = res.message
                else -> Unit
            }
        }
    }

    suspend fun getEntriesForTransaction(txId: Long): List<TransactionEntryEntity> =
        repository.getEntriesForTransaction(txId)

    // Offline AI / NLP Assistant
    fun sendAssistantMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        _assistantMessages.update { list ->
            list + AssistantChatMessage(isUser = true, text = text)
        }

        viewModelScope.launch {
            val (snapshot, people) = repository.getSnapshot()
            val parsed = OfflineCommandParser.parse(text, people)
            val reply = when (parsed) {
                is ParsedCommandResult.TransactionPreview -> {
                    val personDisplay = parsed.matchedPerson?.name
                        ?: parsed.proposedNewPersonName?.let { "$it (New Account)" }
                        ?: "Savings Vault"
                    AssistantChatMessage(
                        isUser = false,
                        text = "Preview prepared for $personDisplay. Review and confirm below to update your offline SQLite ledger.",
                        preview = parsed
                    )
                }
                is ParsedCommandResult.BalanceQuery.Savings -> {
                    AssistantChatMessage(
                        isUser = false,
                        text = "Your current combined Savings balance in SQLite is:",
                        balanceHighlightTitle = "Current Savings",
                        balanceHighlightValue = CurrencyFormatter.formatPkr(snapshot.savingsPaisa)
                    )
                }
                is ParsedCommandResult.BalanceQuery.TotalReceivables -> {
                    AssistantChatMessage(
                        isUser = false,
                        text = "Total outstanding Receivables across ${people.count { it.outstandingPaisa > 0L }} active people:",
                        balanceHighlightTitle = "Total Receivables",
                        balanceHighlightValue = CurrencyFormatter.formatPkr(snapshot.totalReceivablesPaisa)
                    )
                }
                is ParsedCommandResult.BalanceQuery.TotalFinancialPosition -> {
                    AssistantChatMessage(
                        isUser = false,
                        text = "Savings (${CurrencyFormatter.formatPkr(snapshot.savingsPaisa)}) + Receivables (${CurrencyFormatter.formatPkr(snapshot.totalReceivablesPaisa)}):",
                        balanceHighlightTitle = "Total Financial Position",
                        balanceHighlightValue = CurrencyFormatter.formatPkr(snapshot.totalFinancialPositionPaisa)
                    )
                }
                is ParsedCommandResult.BalanceQuery.PersonReceivable -> {
                    val p = parsed.person
                    AssistantChatMessage(
                        isUser = false,
                        text = "${p.name} — Total Lent: ${CurrencyFormatter.formatPkr(p.totalLentPaisa)}, Repaid: ${CurrencyFormatter.formatPkr(p.totalReturnedPaisa)}.",
                        balanceHighlightTitle = "${p.name}'s Outstanding Receivable",
                        balanceHighlightValue = CurrencyFormatter.formatPkr(p.outstandingPaisa)
                    )
                }
                is ParsedCommandResult.BalanceQuery.PersonNotFound -> {
                    AssistantChatMessage(
                        isUser = false,
                        text = "No account found for \"${parsed.queriedName}\" in your local database.",
                        suggestions = people.take(3).map { "${it.name} ka total udhar kitna hai?" }
                    )
                }
                is ParsedCommandResult.NeedsClarification -> {
                    AssistantChatMessage(
                        isUser = false,
                        text = parsed.message,
                        suggestions = parsed.suggestions
                    )
                }
                is ParsedCommandResult.Unsupported -> {
                    AssistantChatMessage(
                        isUser = false,
                        text = parsed.message,
                        suggestions = listOf(
                            "Jack ko 5000 rupay udhar diye",
                            "Savings mein 10000 add karo",
                            "Total financial position kya hai?"
                        )
                    )
                }
            }
            _assistantMessages.update { it + reply }
        }
    }

    fun confirmAssistantPreview(messageId: String, allowOverpayment: Boolean = false) {
        val msg = _assistantMessages.value.firstOrNull { it.id == messageId } ?: return
        val preview = msg.preview ?: return
        if (msg.previewStatus != PreviewActionStatus.PENDING_CONFIRMATION) return

        viewModelScope.launch {
            var resolvedPersonId = preview.matchedPerson?.id
            if (resolvedPersonId == null && preview.proposedNewPersonName != null) {
                when (val personRes = repository.addPerson(preview.proposedNewPersonName, "Created via Offline Assistant")) {
                    is PersonMutationResult.Success -> resolvedPersonId = personRes.person.id
                    is PersonMutationResult.Error -> {
                        _errorMessage.value = personRes.message
                        return@launch
                    }
                }
            }

            when (
                val res = repository.executeTransaction(
                    type = preview.type,
                    amountPaisa = preview.amountPaisa,
                    personId = resolvedPersonId,
                    description = preview.description,
                    allowOverpayment = allowOverpayment
                )
            ) {
                is TransactionExecutionResult.Success -> {
                    val (updatedSnapshot, _) = repository.getSnapshot()
                    _assistantMessages.update { list ->
                        list.map {
                            if (it.id == messageId) it.copy(previewStatus = PreviewActionStatus.CONFIRMED) else it
                        } + AssistantChatMessage(
                            isUser = false,
                            text = "Saved ${res.transaction.txCode} (${res.transaction.type.label}). Updated Savings: ${CurrencyFormatter.formatPkr(updatedSnapshot.savingsPaisa)} • Receivables: ${CurrencyFormatter.formatPkr(updatedSnapshot.totalReceivablesPaisa)}.",
                            balanceHighlightTitle = "Updated Financial Position",
                            balanceHighlightValue = CurrencyFormatter.formatPkr(updatedSnapshot.totalFinancialPositionPaisa)
                        )
                    }
                    _snackbarMessage.value = "${res.transaction.txCode} confirmed and saved."
                }
                is TransactionExecutionResult.RequiresOverpaymentConfirmation -> {
                    _overpaymentPrompt.value = PendingOverpayment(
                        type = preview.type,
                        personId = resolvedPersonId!!,
                        personName = res.personName,
                        outstandingPaisa = res.outstandingPaisa,
                        repaymentPaisa = res.repaymentPaisa,
                        description = preview.description,
                        assistantMessageId = messageId
                    )
                }
                is TransactionExecutionResult.Error -> {
                    _errorMessage.value = res.message
                    _assistantMessages.update { list ->
                        list + AssistantChatMessage(
                            isUser = false,
                            text = "Could not execute transaction: ${res.message}"
                        )
                    }
                }
            }
        }
    }

    fun cancelAssistantPreview(messageId: String) {
        _assistantMessages.update { list ->
            list.map {
                if (it.id == messageId) it.copy(previewStatus = PreviewActionStatus.CANCELLED) else it
            } + AssistantChatMessage(
                isUser = false,
                text = "Cancelled. No changes were written to your database."
            )
        }
    }

    // Backup & Restore
    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            backupManager.writeBackupToUri(uri)
                .onSuccess { _snackbarMessage.value = "Offline JSON backup saved to device." }
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Failed to save backup." }
        }
    }

    fun prepareShareBackup(onReady: (Uri) -> Unit) {
        viewModelScope.launch {
            backupManager.createShareableBackupUri()
                .onSuccess { onReady(it) }
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Failed to prepare backup file." }
        }
    }

    fun inspectBackupUri(uri: Uri) {
        viewModelScope.launch {
            when (val res = backupManager.readAndValidateBackupUri(uri)) {
                is BackupParseResult.Valid -> _backupPreview.value = res.preview
                is BackupParseResult.Invalid -> _errorMessage.value = res.error
            }
        }
    }

    fun confirmRestoreBackup() {
        val preview = _backupPreview.value ?: return
        _backupPreview.value = null
        viewModelScope.launch {
            backupManager.restoreFromBackup(preview.rawJson)
                .onSuccess { _snackbarMessage.value = "Backup restored successfully." }
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Backup restore failed." }
        }
    }

    fun dismissBackupPreview() {
        _backupPreview.value = null
    }
}

private data class DataBundle(
    val summary: FinancialSummary,
    val people: List<PersonEntity>,
    val transactions: List<TransactionEntity>,
    val savingsTransactions: List<TransactionEntity>,
    val auditLogs: List<AuditLogEntity>
)

private fun LedgerRepository.savingsTransactionsFlowCompat() = observeSavingsTransactions()
