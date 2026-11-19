package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountType
import com.example.data.local.EntrySide
import com.example.data.local.PersonEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionEntryEntity
import com.example.data.local.TransactionStatus
import com.example.data.local.TransactionType
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeFormatterUtil
import com.example.ui.PendingOverpayment
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLedgerColors

@Composable
fun TransactionTypeBadge(type: TransactionType): Triple<ImageVector, Color, Color> {
    val ledgerColors = LocalLedgerColors.current
    return when (type) {
        TransactionType.SAVINGS_ADD -> Triple(
            Icons.Default.AddCircle,
            ledgerColors.inflow,
            ledgerColors.inflowContainer
        )
        TransactionType.SAVINGS_WITHDRAW -> Triple(
            Icons.Default.RemoveCircle,
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer
        )
        TransactionType.LENT -> Triple(
            Icons.Default.ArrowUpward,
            ledgerColors.lent,
            ledgerColors.lentContainer
        )
        TransactionType.RETURNED -> Triple(
            Icons.Default.ArrowDownward,
            ledgerColors.inflow,
            ledgerColors.inflowContainer
        )
        TransactionType.OPENING_BALANCE -> Triple(
            Icons.Default.History,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer
        )
        TransactionType.REVERSAL -> Triple(
            Icons.Default.Undo,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
fun TransactionRowCard(
    tx: TransactionEntity,
    masked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    val (icon, tint, containerColor) = TransactionTypeBadge(tx.type)
    val isReversed = tx.status == TransactionStatus.REVERSED

    val isPositiveForSavings = tx.type == TransactionType.SAVINGS_ADD ||
        tx.type == TransactionType.RETURNED ||
        tx.type == TransactionType.OPENING_BALANCE ||
        (tx.type == TransactionType.REVERSAL && tx.savingsAfterPaisa >= tx.savingsBeforePaisa)

    val amountColor = when {
        isReversed -> MaterialTheme.colorScheme.onSurfaceVariant
        tx.type == TransactionType.LENT -> ledgerColors.lent
        isPositiveForSavings -> ledgerColors.inflow
        else -> MaterialTheme.colorScheme.error
    }

    val amountPrefix = when (tx.type) {
        TransactionType.SAVINGS_ADD, TransactionType.RETURNED -> "+"
        TransactionType.SAVINGS_WITHDRAW, TransactionType.LENT -> "-"
        TransactionType.OPENING_BALANCE -> ""
        TransactionType.REVERSAL -> if (tx.savingsAfterPaisa >= tx.savingsBeforePaisa) "+" else "-"
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tx_row_${tx.txCode}")
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isReversed) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(1.dp, ledgerColors.cardBorder.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(containerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tx.type.label,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tx.personNameSnapshot ?: tx.type.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (isReversed) TextDecoration.LineThrough else TextDecoration.None
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = tx.txCode,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (isReversed) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "REVERSED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "${tx.type.label} • ${tx.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = DateTimeFormatterUtil.formatShortDate(tx.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (masked) "Rs. ••••" else "$amountPrefix${CurrencyFormatter.formatPkr(tx.amountPaisa)}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = amountColor,
                    textDecoration = if (isReversed) TextDecoration.LineThrough else TextDecoration.None
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (masked) "Bal: ••••" else "Bal: ${CurrencyFormatter.formatPkr(tx.savingsAfterPaisa)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionFormSheet(
    initialType: TransactionType,
    initialPersonId: Long?,
    currentSavingsPaisa: Long,
    people: List<PersonEntity>,
    onDismiss: () -> Unit,
    onAddPersonQuick: (String, String) -> Unit,
    onSubmit: (type: TransactionType, amountPaisa: Long, personId: Long?, description: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember { mutableStateOf(initialType) }
    var amountText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedPersonId by remember { mutableStateOf(initialPersonId ?: people.firstOrNull()?.id) }
    var personMenuExpanded by remember { mutableStateOf(false) }
    var showQuickAddPerson by remember { mutableStateOf(false) }
    var newPersonName by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val ledgerColors = LocalLedgerColors.current
    val needsPerson = selectedType == TransactionType.LENT || selectedType == TransactionType.RETURNED
    val selectedPerson = people.firstOrNull { it.id == selectedPersonId }
    val parsedAmountPaisa = CurrencyFormatter.parsePkrToPaisa(amountText)

    val simulatedSavingsAfter = parsedAmountPaisa?.let { amt ->
        when (selectedType) {
            TransactionType.LENT, TransactionType.SAVINGS_WITHDRAW -> currentSavingsPaisa - amt
            TransactionType.RETURNED, TransactionType.SAVINGS_ADD -> currentSavingsPaisa + amt
            else -> currentSavingsPaisa
        }
    }
    val simulatedReceivableAfter = if (needsPerson && selectedPerson != null && parsedAmountPaisa != null) {
        when (selectedType) {
            TransactionType.LENT -> selectedPerson.outstandingPaisa + parsedAmountPaisa
            TransactionType.RETURNED -> selectedPerson.outstandingPaisa - parsedAmountPaisa
            else -> null
        }
    } else null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Record Transaction",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            // Type selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    TransactionType.LENT to "Lend",
                    TransactionType.RETURNED to "Return",
                    TransactionType.SAVINGS_ADD to "Add Savings",
                    TransactionType.SAVINGS_WITHDRAW to "Withdraw"
                ).forEach { (type, label) ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = {
                            selectedType = type
                            localError = null
                        },
                        label = { Text(label) },
                        modifier = Modifier.testTag("tx_type_${type.name}")
                    )
                }
            }

            if (needsPerson) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExposedDropdownMenuBox(
                        expanded = personMenuExpanded,
                        onExpandedChange = { personMenuExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = selectedPerson?.let {
                                "${it.name} (${CurrencyFormatter.formatPkr(it.outstandingPaisa)})"
                            } ?: "Select person",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Person Account") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = personMenuExpanded)
                            },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("tx_person_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = personMenuExpanded,
                            onDismissRequest = { personMenuExpanded = false }
                        ) {
                            people.forEach { person ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(person.name, fontWeight = FontWeight.Medium)
                                            Text(
                                                CurrencyFormatter.formatPkr(person.outstandingPaisa),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedPersonId = person.id
                                        personMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { showQuickAddPerson = !showQuickAddPerson },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("+ New")
                    }
                }

                if (showQuickAddPerson) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newPersonName,
                            onValueChange = { newPersonName = it },
                            label = { Text("New person name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (newPersonName.isNotBlank()) {
                                    onAddPersonQuick(newPersonName.trim(), "")
                                    newPersonName = ""
                                    showQuickAddPerson = false
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Save")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = it
                    localError = null
                },
                label = { Text("Amount (PKR)") },
                placeholder = { Text("e.g. 5000") },
                prefix = { Text("Rs. ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_amount_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("1000", "5000", "10000", "25000", "50000").forEach { preset ->
                    AssistChip(
                        onClick = {
                            amountText = preset
                            localError = null
                        },
                        label = { Text("Rs. ${CurrencyFormatter.formatPkr(preset.toLong() * 100L).removePrefix("Rs. ")}") }
                    )
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Note / Description (optional)") },
                placeholder = { Text("e.g. Monthly savings or short loan") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_description_input")
            )

            // Live Balance Impact Preview Card
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, ledgerColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Balance Impact Preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Savings", style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                CurrencyFormatter.formatPkr(currentSavingsPaisa),
                                style = MaterialTheme.typography.labelSmall
                            )
                            if (simulatedSavingsAfter != null) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "to",
                                    modifier = Modifier
                                        .padding(horizontal = 6.dp)
                                        .size(14.dp)
                                )
                                Text(
                                    text = CurrencyFormatter.formatPkr(simulatedSavingsAfter),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (simulatedSavingsAfter < 0L) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        ledgerColors.inflow
                                    }
                                )
                            }
                        }
                    }

                    if (needsPerson && selectedPerson != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${selectedPerson.name} Receivable", style = MaterialTheme.typography.bodyMedium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    CurrencyFormatter.formatPkr(selectedPerson.outstandingPaisa),
                                    style = MaterialTheme.typography.labelSmall
                                )
                                if (simulatedReceivableAfter != null) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "to",
                                        modifier = Modifier
                                            .padding(horizontal = 6.dp)
                                            .size(14.dp)
                                    )
                                    Text(
                                        text = CurrencyFormatter.formatPkr(simulatedReceivableAfter),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = ledgerColors.lent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (localError != null) {
                Text(
                    text = localError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val amt = parsedAmountPaisa
                        if (amt == null || amt <= 0L) {
                            localError = "Enter a valid positive PKR amount."
                            return@Button
                        }
                        if (needsPerson && selectedPersonId == null) {
                            localError = "Please select or add a person."
                            return@Button
                        }
                        if ((selectedType == TransactionType.LENT || selectedType == TransactionType.SAVINGS_WITHDRAW) &&
                            amt > currentSavingsPaisa
                        ) {
                            localError = "Insufficient savings (${CurrencyFormatter.formatPkr(currentSavingsPaisa)} available)."
                            return@Button
                        }
                        onSubmit(
                            selectedType,
                            amt,
                            if (needsPerson) selectedPersonId else null,
                            description
                        )
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .minimumInteractiveComponentSize()
                        .testTag("tx_submit_button")
                ) {
                    Text("Save Transaction")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailSheet(
    tx: TransactionEntity,
    entries: List<TransactionEntryEntity>,
    people: List<PersonEntity>,
    onDismiss: () -> Unit,
    onEdit: (txId: Long, newAmountPaisa: Long, newPersonId: Long?, newDescription: String) -> Unit,
    onReverse: (txId: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showEditMode by remember { mutableStateOf(false) }
    var showEditConfirm by remember { mutableStateOf(false) }
    var showReverseConfirm by remember { mutableStateOf(false) }

    var editAmount by remember(tx.id) { mutableStateOf(CurrencyFormatter.paisaToEditableString(tx.amountPaisa)) }
    var editDesc by remember(tx.id) { mutableStateOf(tx.description) }
    var editPersonId by remember(tx.id) { mutableStateOf(tx.personId) }
    var personExpanded by remember { mutableStateOf(false) }
    var editError by remember { mutableStateOf<String?>(null) }

    val canMutate = tx.status == TransactionStatus.ACTIVE &&
        tx.type != TransactionType.OPENING_BALANCE &&
        tx.type != TransactionType.REVERSAL

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${tx.txCode} • ${tx.type.label}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = DateTimeFormatterUtil.formatDateTime(tx.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (tx.status == TransactionStatus.ACTIVE) {
                        LocalLedgerColors.current.inflowContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                ) {
                    Text(
                        text = tx.status.name,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider()

            DetailMetricRow("Amount", CurrencyFormatter.formatPkr(tx.amountPaisa))
            tx.personNameSnapshot?.let { DetailMetricRow("Person", it) }
            DetailMetricRow("Description", tx.description)
            DetailMetricRow(
                "Savings Before -> After",
                "${CurrencyFormatter.formatPkr(tx.savingsBeforePaisa)} -> ${CurrencyFormatter.formatPkr(tx.savingsAfterPaisa)}"
            )
            if (tx.receivableBeforePaisa != null && tx.receivableAfterPaisa != null) {
                DetailMetricRow(
                    "Receivable Before -> After",
                    "${CurrencyFormatter.formatPkr(tx.receivableBeforePaisa)} -> ${CurrencyFormatter.formatPkr(tx.receivableAfterPaisa)}"
                )
            }

            if (entries.isNotEmpty()) {
                Text(
                    text = "Ledger Double Entries",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
                entries.forEach { e ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${e.accountType.name} (${e.entrySide.name})",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = "${CurrencyFormatter.formatPkr(e.balanceBeforePaisa)} -> ${CurrencyFormatter.formatPkr(e.balanceAfterPaisa)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            if (showEditMode && canMutate) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Edit Transaction (Ledger-Safe)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Changing amount or person creates an atomic reversal + replacement entry to preserve audit integrity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (tx.type == TransactionType.LENT || tx.type == TransactionType.RETURNED) {
                    val chosen = people.firstOrNull { it.id == editPersonId }
                    ExposedDropdownMenuBox(
                        expanded = personExpanded,
                        onExpandedChange = { personExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = chosen?.name ?: "Select person",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Person") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(personExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = personExpanded,
                            onDismissRequest = { personExpanded = false }
                        ) {
                            people.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.name) },
                                    onClick = {
                                        editPersonId = p.id
                                        personExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = editAmount,
                    onValueChange = {
                        editAmount = it
                        editError = null
                    },
                    label = { Text("New Amount (PKR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editDesc,
                    onValueChange = { editDesc = it },
                    label = { Text("Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (editError != null) {
                    Text(
                        text = editError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showEditMode = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val parsed = CurrencyFormatter.parsePkrToPaisa(editAmount)
                            if (parsed == null || parsed <= 0L) {
                                editError = "Enter a valid positive amount."
                            } else {
                                showEditConfirm = true
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Apply Edit")
                    }
                }
            } else if (canMutate) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showEditMode = true },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("edit_tx_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit")
                    }
                    Button(
                        onClick = { showReverseConfirm = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("reverse_tx_button")
                    ) {
                        Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reverse")
                    }
                }
            }
        }
    }

    if (showEditConfirm) {
        AlertDialog(
            onDismissRequest = { showEditConfirm = false },
            title = { Text("Confirm Ledger Edit") },
            text = {
                Text("Save changes to ${tx.txCode}? Original ledger history will remain auditable.")
            },
            confirmButton = {
                Button(onClick = {
                    showEditConfirm = false
                    val parsed = CurrencyFormatter.parsePkrToPaisa(editAmount) ?: return@Button
                    onEdit(tx.id, parsed, editPersonId, editDesc)
                }) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showReverseConfirm) {
        AlertDialog(
            onDismissRequest = { showReverseConfirm = false },
            title = { Text("Reverse ${tx.txCode}?") },
            text = {
                Text("This will post an immutable compensating reversal entry of ${CurrencyFormatter.formatPkr(tx.amountPaisa)} and restore prior balances.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReverseConfirm = false
                        onReverse(tx.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Reverse Transaction")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReverseConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DetailMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
fun OverpaymentConfirmationDialog(
    pending: PendingOverpayment,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Repayment Exceeds Receivable") },
        text = {
            Text(
                "${pending.personName} currently owes ${CurrencyFormatter.formatPkr(pending.outstandingPaisa)}, " +
                    "which is less than the repayment of ${CurrencyFormatter.formatPkr(pending.repaymentPaisa)}.\n\n" +
                    "Do you explicitly confirm recording this overpayment?"
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("Confirm Repayment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun PersonAvatarCircle(name: String, modifier: Modifier = Modifier) {
    val initials = name.trim()
        .split(Regex("\\s+"))
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifEmpty { "?" }

    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        if (initials == "?") {
            Icon(Icons.Default.Person, contentDescription = name, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}
