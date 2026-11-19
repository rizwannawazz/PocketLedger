package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PersonEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.CurrencyFormatter
import com.example.ui.LedgerUiState
import com.example.ui.components.PersonAvatarCircle
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLedgerColors

@Composable
fun DashboardScreen(
    uiState: LedgerUiState,
    onToggleMask: () -> Unit,
    onOpenVaultSettings: () -> Unit,
    onNavigateToSavings: () -> Unit,
    onNavigateToReceivables: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onOpenPersonDetail: (Long) -> Unit,
    onQuickTransaction: (TransactionType) -> Unit,
    onSelectTransaction: (TransactionEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    val summary = uiState.summary
    val masked = uiState.balancesMasked
    val activeBorrowers = uiState.people.filter { it.outstandingPaisa > 0L }
    val recentTransactions = uiState.transactions.take(5)

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = stringResource(R.string.offline_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onToggleMask,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_mask_button")
                        ) {
                            Icon(
                                imageVector = if (masked) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (masked) "Show balances" else "Hide balances"
                            )
                        }
                        IconButton(
                            onClick = onOpenVaultSettings,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_vault_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = "Backup and Security"
                            )
                        }
                    }
                }
            }

            // Total Financial Position Hero Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hero_financial_position_card"),
                    shape = MaterialTheme.shapes.large,
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(ledgerColors.heroStart, ledgerColors.heroEnd)
                                )
                            )
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_vault_bg),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .alpha(0.24f)
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.total_financial_position),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White.copy(alpha = 0.86f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "Savings + Receivables",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(
                                text = CurrencyFormatter.formatPkr(summary.totalFinancialPositionPaisa, masked),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                modifier = Modifier.testTag("total_financial_position_value")
                            )

                            // 4 Quick Action Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HeroQuickActionButton(
                                    icon = Icons.Default.Add,
                                    label = "Add",
                                    tag = "quick_add_savings",
                                    onClick = { onQuickTransaction(TransactionType.SAVINGS_ADD) },
                                    modifier = Modifier.weight(1f)
                                )
                                HeroQuickActionButton(
                                    icon = Icons.Default.Remove,
                                    label = "Withdraw",
                                    tag = "quick_withdraw_savings",
                                    onClick = { onQuickTransaction(TransactionType.SAVINGS_WITHDRAW) },
                                    modifier = Modifier.weight(1f)
                                )
                                HeroQuickActionButton(
                                    icon = Icons.Default.ArrowUpward,
                                    label = "Lend",
                                    tag = "quick_lend_money",
                                    onClick = { onQuickTransaction(TransactionType.LENT) },
                                    modifier = Modifier.weight(1f)
                                )
                                HeroQuickActionButton(
                                    icon = Icons.Default.ArrowDownward,
                                    label = "Repay",
                                    tag = "quick_return_money",
                                    onClick = { onQuickTransaction(TransactionType.RETURNED) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Dual Metric Cards: Current Savings & Total Receivables
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SummaryMetricCard(
                        title = stringResource(R.string.current_savings),
                        amount = CurrencyFormatter.formatPkr(summary.savingsPaisa, masked),
                        subtitle = "Combined cash & vault",
                        icon = Icons.Default.AccountBalanceWallet,
                        accentColor = ledgerColors.inflow,
                        containerColor = ledgerColors.inflowContainer,
                        testTag = "dashboard_savings_card",
                        onClick = onNavigateToSavings,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        title = stringResource(R.string.total_receivables),
                        amount = CurrencyFormatter.formatPkr(summary.totalReceivablesPaisa, masked),
                        subtitle = "${activeBorrowers.size} active accounts",
                        icon = Icons.Default.People,
                        accentColor = ledgerColors.lent,
                        containerColor = ledgerColors.lentContainer,
                        testTag = "dashboard_receivables_card",
                        onClick = onNavigateToReceivables,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Savings & Receivables Overview Ring Chart
            item {
                SavingsReceivablesOverviewCard(
                    savingsPaisa = summary.savingsPaisa,
                    receivablesPaisa = summary.totalReceivablesPaisa,
                    masked = masked
                )
            }

            // Outstanding Amounts by Person
            item {
                SectionHeaderRow(
                    title = stringResource(R.string.outstanding_by_person),
                    actionLabel = "All People",
                    onAction = onNavigateToReceivables
                )
            }

            if (activeBorrowers.isEmpty()) {
                item {
                    EmptySectionCard("No active receivables. Everyone is settled up!")
                }
            } else {
                items(activeBorrowers, key = { "person_${it.id}" }) { person ->
                    PersonOutstandingSummaryRow(
                        person = person,
                        masked = masked,
                        onClick = { onOpenPersonDetail(person.id) }
                    )
                }
            }

            // Recent Transactions
            item {
                SectionHeaderRow(
                    title = stringResource(R.string.recent_transactions),
                    actionLabel = "Full History",
                    onAction = onNavigateToHistory
                )
            }

            if (recentTransactions.isEmpty()) {
                item {
                    EmptySectionCard("No transactions recorded yet.")
                }
            } else {
                items(recentTransactions, key = { "recent_${it.id}" }) { tx ->
                    TransactionRowCard(
                        tx = tx,
                        masked = masked,
                        onClick = { onSelectTransaction(tx) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroQuickActionButton(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .testTag(tag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.16f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SummaryMetricCard(
    title: String,
    amount: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    Card(
        modifier = modifier
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ledgerColors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(containerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = amount,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SavingsReceivablesOverviewCard(
    savingsPaisa: Long,
    receivablesPaisa: Long,
    masked: Boolean
) {
    val ledgerColors = LocalLedgerColors.current
    val total = (savingsPaisa + receivablesPaisa).coerceAtLeast(1L)
    val savingsRatio = (savingsPaisa.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val receivablesRatio = (receivablesPaisa.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val savingsPct = (savingsRatio * 100f).toInt()
    val receivablesPct = 100 - savingsPct

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ledgerColors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(modifier = Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                val inflowColor = ledgerColors.inflow
                val lentColor = ledgerColors.lent
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = stroke
                    )
                    if (savingsPaisa + receivablesPaisa > 0L) {
                        drawArc(
                            color = inflowColor,
                            startAngle = -90f,
                            sweepAngle = 360f * savingsRatio,
                            useCenter = false,
                            style = stroke
                        )
                        drawArc(
                            color = lentColor,
                            startAngle = -90f + 360f * savingsRatio,
                            sweepAngle = 360f * receivablesRatio,
                            useCenter = false,
                            style = stroke
                        )
                    }
                }
                Text(
                    text = "$savingsPct%",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.savings_and_receivables_overview),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                OverviewLegendRow(
                    dotColor = ledgerColors.inflow,
                    label = "Savings ($savingsPct%)",
                    value = CurrencyFormatter.formatPkr(savingsPaisa, masked)
                )
                OverviewLegendRow(
                    dotColor = ledgerColors.lent,
                    label = "Receivables ($receivablesPct%)",
                    value = CurrencyFormatter.formatPkr(receivablesPaisa, masked)
                )
            }
        }
    }
}

@Composable
private fun OverviewLegendRow(dotColor: Color, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
private fun PersonOutstandingSummaryRow(
    person: PersonEntity,
    masked: Boolean,
    onClick: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_person_${person.name}")
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ledgerColors.cardBorder.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PersonAvatarCircle(name = person.name)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = person.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (masked) "Lent: •••• • Repaid: ••••"
                    else "Lent: ${CurrencyFormatter.formatPkr(person.totalLentPaisa)} • Repaid: ${CurrencyFormatter.formatPkr(person.totalReturnedPaisa)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = CurrencyFormatter.formatPkr(person.outstandingPaisa, masked),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = ledgerColors.lent
                )
                Text(
                    text = "Outstanding",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        TextButton(
            onClick = onAction,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Text(actionLabel)
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = actionLabel,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun EmptySectionCard(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}
