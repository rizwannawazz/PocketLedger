package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.CurrencyFormatter
import com.example.ui.LedgerUiState
import com.example.ui.components.TransactionRowCard
import java.util.Calendar

enum class DateFilterOption(val label: String) {
    ALL("All Time"),
    TODAY("Today"),
    LAST_7_DAYS("7 Days"),
    LAST_30_DAYS("30 Days")
}

@Composable
fun HistoryScreen(
    uiState: LedgerUiState,
    onSelectTransaction: (TransactionEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<TransactionType?>(null) }
    var selectedPersonId by remember { mutableStateOf<Long?>(null) }
    var selectedDateFilter by remember { mutableStateOf(DateFilterOption.ALL) }
    var personMenuOpen by remember { mutableStateOf(false) }
    var dateMenuOpen by remember { mutableStateOf(false) }

    val masked = uiState.balancesMasked
    val selectedPerson = uiState.people.firstOrNull { it.id == selectedPersonId }

    val filteredTransactions = remember(
        uiState.transactions,
        searchQuery,
        selectedType,
        selectedPersonId,
        selectedDateFilter
    ) {
        val now = System.currentTimeMillis()
        val cutoff = when (selectedDateFilter) {
            DateFilterOption.ALL -> 0L
            DateFilterOption.TODAY -> {
                Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            DateFilterOption.LAST_7_DAYS -> now - 7L * 24L * 60L * 60L * 1000L
            DateFilterOption.LAST_30_DAYS -> now - 30L * 24L * 60L * 60L * 1000L
        }

        uiState.transactions.filter { tx ->
            val matchesType = selectedType == null || tx.type == selectedType
            val matchesPerson = selectedPersonId == null || tx.personId == selectedPersonId
            val matchesDate = tx.createdAt >= cutoff
            val matchesSearch = if (searchQuery.isBlank()) {
                true
            } else {
                tx.txCode.contains(searchQuery, ignoreCase = true) ||
                    tx.description.contains(searchQuery, ignoreCase = true) ||
                    (tx.personNameSnapshot?.contains(searchQuery, ignoreCase = true) == true) ||
                    (tx.amountPaisa / 100L).toString().contains(searchQuery.trim())
            }
            matchesType && matchesPerson && matchesDate && matchesSearch
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Transaction History",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${filteredTransactions.size} of ${uiState.transactions.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search TX ID, person, note, or amount...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_search_input")
                )
            }

            // Person & Date dropdown filters
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { personMenuOpen = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = selectedPerson?.name ?: "All People",
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = personMenuOpen,
                            onDismissRequest = { personMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All People") },
                                onClick = {
                                    selectedPersonId = null
                                    personMenuOpen = false
                                }
                            )
                            uiState.people.forEach { person ->
                                DropdownMenuItem(
                                    text = { Text(person.name) },
                                    onClick = {
                                        selectedPersonId = person.id
                                        personMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { dateMenuOpen = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = selectedDateFilter.label,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = dateMenuOpen,
                            onDismissRequest = { dateMenuOpen = false }
                        ) {
                            DateFilterOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        selectedDateFilter = option
                                        dateMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Transaction Type filter chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedType == null,
                        onClick = { selectedType = null },
                        label = { Text("All") }
                    )
                    listOf(
                        TransactionType.LENT to "Lent",
                        TransactionType.RETURNED to "Returned",
                        TransactionType.SAVINGS_ADD to "Added",
                        TransactionType.SAVINGS_WITHDRAW to "Withdrawn",
                        TransactionType.REVERSAL to "Reversals"
                    ).forEach { (type, label) ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedType = if (selectedType == type) null else type
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filteredTransactions.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No transactions match the active search or filters.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(filteredTransactions, key = { "hist_${it.id}" }) { tx ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TransactionRowCard(
                            tx = tx,
                            masked = masked,
                            onClick = { onSelectTransaction(tx) }
                        )
                        val recText = if (tx.receivableBeforePaisa != null && tx.receivableAfterPaisa != null) {
                            if (masked) "  •  Receivable: •••• -> ••••"
                            else "  •  Receivable: ${CurrencyFormatter.formatPkr(tx.receivableBeforePaisa)} -> ${CurrencyFormatter.formatPkr(tx.receivableAfterPaisa)}"
                        } else ""
                        val savText = if (masked) {
                            "Savings: •••• -> ••••"
                        } else {
                            "Savings: ${CurrencyFormatter.formatPkr(tx.savingsBeforePaisa)} -> ${CurrencyFormatter.formatPkr(tx.savingsAfterPaisa)}"
                        }
                        Text(
                            text = "$savText$recText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
