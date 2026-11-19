package com.example.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.ThemePreference
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionEntryEntity
import com.example.data.local.TransactionType
import com.example.domain.DateTimeFormatterUtil
import com.example.ui.components.OverpaymentConfirmationDialog
import com.example.ui.components.PinLockScreen
import com.example.ui.components.TransactionDetailSheet
import com.example.ui.components.TransactionFormSheet
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.PersonDetailScreen
import com.example.ui.screens.ReceivablesScreen
import com.example.ui.screens.SavingsScreen
import com.example.ui.screens.VaultSettingsScreen
import com.example.ui.theme.PocketLedgerTheme
import kotlinx.coroutines.launch

object Routes {
    const val ROUTE_DASHBOARD = "dashboard"
    const val ROUTE_SAVINGS = "savings"
    const val ROUTE_RECEIVABLES = "receivables"
    const val ROUTE_ASSISTANT = "assistant"
    const val ROUTE_HISTORY = "history"
    const val ROUTE_VAULT_SETTINGS = "vault_settings"
    const val ROUTE_PERSON_DETAIL = "person_detail/{personId}"

    fun personDetail(personId: Long) = "person_detail/$personId"
}

private data class TopDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val topDestinations = listOf(
    TopDestination(
        route = Routes.ROUTE_DASHBOARD,
        label = "Overview",
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard
    ),
    TopDestination(
        route = Routes.ROUTE_SAVINGS,
        label = "Savings",
        selectedIcon = Icons.Filled.AccountBalanceWallet,
        unselectedIcon = Icons.Outlined.AccountBalanceWallet
    ),
    TopDestination(
        route = Routes.ROUTE_RECEIVABLES,
        label = "People",
        selectedIcon = Icons.Filled.People,
        unselectedIcon = Icons.Outlined.People
    ),
    TopDestination(
        route = Routes.ROUTE_ASSISTANT,
        label = "Assistant",
        selectedIcon = Icons.Filled.Chat,
        unselectedIcon = Icons.Outlined.Chat
    ),
    TopDestination(
        route = Routes.ROUTE_HISTORY,
        label = "History",
        selectedIcon = Icons.Filled.History,
        unselectedIcon = Icons.Outlined.History
    )
)

@Composable
fun PocketLedgerApp(
    viewModel: LedgerViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val overpaymentPrompt by viewModel.overpaymentPrompt.collectAsStateWithLifecycle()
    val backupPreview by viewModel.backupPreview.collectAsStateWithLifecycle()
    val assistantMessages by viewModel.assistantMessages.collectAsStateWithLifecycle()

    val systemDark = isSystemInDarkTheme()
    val useDark = when (uiState.securitySettings.themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    PocketLedgerTheme(darkTheme = useDark) {
        if (!uiState.isInitialized) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@PocketLedgerTheme
        }

        if (!uiState.isUnlocked) {
            PinLockScreen(onVerifyPin = viewModel::unlockWithPin)
            return@PocketLedgerTheme
        }

        val context = LocalContext.current
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()

        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val isTopDestination = topDestinations.any { it.route == currentRoute }

        var transactionFormInitial by remember { mutableStateOf<Pair<TransactionType, Long?>?>(null) }
        var selectedTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
        var selectedTransactionEntries by remember { mutableStateOf<List<TransactionEntryEntity>>(emptyList()) }

        val createBackupLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            if (uri != null) {
                viewModel.exportBackupToUri(uri)
            }
        }

        val openBackupLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                viewModel.inspectBackupUri(uri)
            }
        }

        LaunchedEffect(snackbarMessage, errorMessage) {
            val msg = errorMessage ?: snackbarMessage
            if (msg != null) {
                snackbarHostState.showSnackbar(msg)
                viewModel.clearFeedback()
            }
        }

        LaunchedEffect(selectedTransaction?.id) {
            val tx = selectedTransaction
            selectedTransactionEntries = if (tx != null) {
                viewModel.getEntriesForTransaction(tx.id)
            } else {
                emptyList()
            }
        }

        fun navigateTop(route: String) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                floatingActionButton = {
                    if (currentRoute == Routes.ROUTE_DASHBOARD ||
                        currentRoute == Routes.ROUTE_SAVINGS ||
                        currentRoute == Routes.ROUTE_RECEIVABLES
                    ) {
                        FloatingActionButton(
                            onClick = {
                                val defaultType = when (currentRoute) {
                                    Routes.ROUTE_SAVINGS -> TransactionType.SAVINGS_ADD
                                    Routes.ROUTE_RECEIVABLES -> TransactionType.LENT
                                    else -> TransactionType.LENT
                                }
                                transactionFormInitial = defaultType to null
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_new_transaction")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "New Transaction")
                        }
                    }
                },
                bottomBar = {
                    if (!useRail && isTopDestination) {
                        NavigationBar {
                            topDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTop(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail && isTopDestination) {
                        NavigationRail {
                            topDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTop(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = Routes.ROUTE_DASHBOARD,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                    ) {
                        composable(Routes.ROUTE_DASHBOARD) {
                            DashboardScreen(
                                uiState = uiState,
                                onToggleMask = viewModel::toggleBalancesMasked,
                                onOpenVaultSettings = {
                                    navController.navigate(Routes.ROUTE_VAULT_SETTINGS)
                                },
                                onNavigateToSavings = { navigateTop(Routes.ROUTE_SAVINGS) },
                                onNavigateToReceivables = { navigateTop(Routes.ROUTE_RECEIVABLES) },
                                onNavigateToHistory = { navigateTop(Routes.ROUTE_HISTORY) },
                                onOpenPersonDetail = { personId ->
                                    navController.navigate(Routes.personDetail(personId))
                                },
                                onQuickTransaction = { type ->
                                    transactionFormInitial = type to null
                                },
                                onSelectTransaction = { tx -> selectedTransaction = tx }
                            )
                        }

                        composable(Routes.ROUTE_SAVINGS) {
                            SavingsScreen(
                                uiState = uiState,
                                onAddMoney = {
                                    transactionFormInitial = TransactionType.SAVINGS_ADD to null
                                },
                                onWithdrawMoney = {
                                    transactionFormInitial = TransactionType.SAVINGS_WITHDRAW to null
                                },
                                onSelectTransaction = { tx -> selectedTransaction = tx }
                            )
                        }

                        composable(Routes.ROUTE_RECEIVABLES) {
                            ReceivablesScreen(
                                uiState = uiState,
                                onAddPerson = { name, notes -> viewModel.addPerson(name, notes) },
                                onOpenPersonDetail = { personId ->
                                    navController.navigate(Routes.personDetail(personId))
                                },
                                onQuickLend = { personId ->
                                    transactionFormInitial = TransactionType.LENT to personId
                                },
                                onQuickReturn = { personId ->
                                    transactionFormInitial = TransactionType.RETURNED to personId
                                }
                            )
                        }

                        composable(Routes.ROUTE_ASSISTANT) {
                            AssistantScreen(
                                messages = assistantMessages,
                                summary = uiState.summary,
                                masked = uiState.balancesMasked,
                                onSendMessage = viewModel::sendAssistantMessage,
                                onConfirmPreview = { msgId -> viewModel.confirmAssistantPreview(msgId) },
                                onCancelPreview = viewModel::cancelAssistantPreview
                            )
                        }

                        composable(Routes.ROUTE_HISTORY) {
                            HistoryScreen(
                                uiState = uiState,
                                onSelectTransaction = { tx -> selectedTransaction = tx }
                            )
                        }

                        composable(
                            route = Routes.ROUTE_PERSON_DETAIL,
                            arguments = listOf(navArgument("personId") { type = NavType.LongType })
                        ) { entry ->
                            val personId = entry.arguments?.getLong("personId") ?: 0L
                            val person = uiState.people.firstOrNull { it.id == personId }
                            val personTxs = remember(uiState.transactions, personId) {
                                uiState.transactions.filter { it.personId == personId }
                            }
                            PersonDetailScreen(
                                person = person,
                                transactions = personTxs,
                                masked = uiState.balancesMasked,
                                onBack = { navController.popBackStack() },
                                onEditPerson = { id, newName, newNotes ->
                                    viewModel.updatePerson(id, newName, newNotes)
                                },
                                onLend = { id ->
                                    transactionFormInitial = TransactionType.LENT to id
                                },
                                onReturn = { id ->
                                    transactionFormInitial = TransactionType.RETURNED to id
                                },
                                onSelectTransaction = { tx -> selectedTransaction = tx }
                            )
                        }

                        composable(Routes.ROUTE_VAULT_SETTINGS) {
                            VaultSettingsScreen(
                                uiState = uiState,
                                backupPreview = backupPreview,
                                onBack = { navController.popBackStack() },
                                onExportBackup = {
                                    val fileName = "pocketledger_backup_${DateTimeFormatterUtil.formatFileTimestamp()}.json"
                                    createBackupLauncher.launch(fileName)
                                },
                                onShareBackup = {
                                    viewModel.prepareShareBackup { shareUri ->
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/json"
                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                            putExtra(Intent.EXTRA_SUBJECT, "PocketLedger Offline Backup")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Share PocketLedger Backup")
                                        )
                                    }
                                },
                                onSelectRestoreBackup = {
                                    openBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                                onConfirmRestoreBackup = viewModel::confirmRestoreBackup,
                                onDismissBackupPreview = viewModel::dismissBackupPreview,
                                onSetPin = viewModel::setPin,
                                onDisablePin = viewModel::disablePin,
                                onSelectTheme = viewModel::setThemePreference
                            )
                        }
                    }
                }
            }
        }

        val formInitial = transactionFormInitial
        if (formInitial != null) {
            TransactionFormSheet(
                initialType = formInitial.first,
                initialPersonId = formInitial.second,
                currentSavingsPaisa = uiState.summary.savingsPaisa,
                people = uiState.people,
                onDismiss = { transactionFormInitial = null },
                onAddPersonQuick = { name, notes ->
                    viewModel.addPerson(name, notes)
                },
                onSubmit = { type, amountPaisa, personId, description ->
                    viewModel.submitTransaction(
                        type = type,
                        amountPaisa = amountPaisa,
                        personId = personId,
                        description = description,
                        onSuccess = {
                            coroutineScope.launch {
                                transactionFormInitial = null
                            }
                        }
                    )
                    transactionFormInitial = null
                }
            )
        }

        val activeTx = selectedTransaction
        if (activeTx != null) {
            TransactionDetailSheet(
                tx = activeTx,
                entries = selectedTransactionEntries,
                people = uiState.people,
                onDismiss = { selectedTransaction = null },
                onEdit = { txId, newAmount, newPersonId, newDesc ->
                    viewModel.editTransaction(txId, newAmount, newPersonId, newDesc) {
                        selectedTransaction = null
                    }
                    selectedTransaction = null
                },
                onReverse = { txId ->
                    viewModel.reverseTransaction(txId) {
                        selectedTransaction = null
                    }
                    selectedTransaction = null
                }
            )
        }

        val pendingOver = overpaymentPrompt
        if (pendingOver != null) {
            OverpaymentConfirmationDialog(
                pending = pendingOver,
                onConfirm = viewModel::confirmOverpayment,
                onDismiss = viewModel::dismissOverpayment
            )
        }
    }
}
