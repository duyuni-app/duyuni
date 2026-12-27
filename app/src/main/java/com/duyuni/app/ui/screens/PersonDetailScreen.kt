package com.duyuni.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import com.duyuni.app.data.DebtRepository
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.duyuni.app.model.DebtStatus
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.duyuni.app.model.DueState
import com.duyuni.app.model.Person
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.model.TransactionType
import com.duyuni.app.model.TransactionWithRepayments
import com.duyuni.app.ui.theme.DebtDueSoonColor
import com.duyuni.app.ui.theme.DebtOverdueColor
import com.duyuni.app.ui.theme.DebtOwedToYouColor
import com.duyuni.app.ui.theme.DebtOwedToYouContainer
import com.duyuni.app.ui.theme.DebtSettledColor
import com.duyuni.app.ui.theme.DebtYouOweColor
import com.duyuni.app.ui.theme.DebtYouOweContainer
import com.duyuni.app.ui.components.AppBackground
import com.duyuni.app.util.AppPrivacyManager
import com.duyuni.app.util.Formatters
import com.duyuni.app.util.LocalStrings
import kotlin.math.abs

enum class TransactionFilter {
    ALL,
    ACTIVE,
    PAID
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDetailScreen(
    personWithBalance: PersonWithBalance,
    onBack: () -> Unit,
    onEditPerson: (Person) -> Unit,
    onDeletePerson: (String) -> Unit,
    onAddTransaction: (personId: String) -> Unit,
    onEditTransaction: (TransactionWithRepayments) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onRecordPayment: (TransactionWithRepayments) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val person = personWithBalance.person
    val isBalancesHidden by AppPrivacyManager.isBalancesHidden.collectAsStateWithLifecycle()

    var selectedFilter by rememberSaveable { mutableStateOf(TransactionFilter.ALL) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showDeletePersonConfirm by rememberSaveable { mutableStateOf(false) }
    var transactionToDelete by rememberSaveable { mutableStateOf<String?>(null) }

    val filteredTransactions = remember(personWithBalance.transactions, selectedFilter) {
        when (selectedFilter) {
            TransactionFilter.ALL -> personWithBalance.transactions
            TransactionFilter.ACTIVE -> personWithBalance.transactions.filter { it.computedStatus != DebtStatus.PAID }
            TransactionFilter.PAID -> personWithBalance.transactions.filter { it.computedStatus == DebtStatus.PAID }
        }
    }

    if (showDeletePersonConfirm) {
        AlertDialog(
            onDismissRequest = { showDeletePersonConfirm = false },
            title = { Text(strings.confirmDeletePersonTitle) },
            text = {
                Text(strings.confirmDeletePersonMessage)
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeletePersonConfirm = false
                        onDeletePerson(person.id)
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeletePersonConfirm = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (transactionToDelete != null) {
        AlertDialog(
            onDismissRequest = { transactionToDelete = null },
            title = { Text(strings.deleteTransactionConfirmTitle) },
            text = { Text(strings.deleteTransactionConfirmMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        val id = transactionToDelete
                        transactionToDelete = null
                        if (id != null) {
                            onDeleteTransaction(id)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_transaction_button")
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { transactionToDelete = null },
                    modifier = Modifier.testTag("cancel_delete_transaction_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = person.fullName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("person_detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = strings.moreOptions)
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(strings.editPerson) },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEditPerson(person)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.deletePerson, color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                menuExpanded = false
                                showDeletePersonConfirm = true
                            }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onAddTransaction(person.id) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_tx_for_person")
            ) {
                Icon(Icons.Default.Add, contentDescription = strings.addDebt)
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // PERSON BALANCE HERO CARD
            item {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = person.fullName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                if (person.phoneNumber.isNotBlank()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = person.phoneNumber,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            // Native Call & SMS Actions (Zero API cost)
                            if (person.phoneNumber.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IconButton(
                                        onClick = {
                                            val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                                                data = Uri.parse("tel:${person.phoneNumber}")
                                            }
                                            context.startActivity(dialIntent)
                                        },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                                            .testTag("person_call_button")
                                    ) {
                                        Icon(
                                            Icons.Default.Call,
                                            contentDescription = strings.callPerson,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                                data = Uri.parse("smsto:${person.phoneNumber}")
                                            }
                                            context.startActivity(smsIntent)
                                        },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                                            .testTag("person_sms_button")
                                    ) {
                                        Icon(
                                            Icons.Default.Message,
                                            contentDescription = strings.smsPerson,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (person.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${strings.notesLabel}: ${person.notes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(12.dp))

                        // NET BALANCE WITH THIS PERSON
                        val isMultiCurrency = personWithBalance.balancesByCurrency.size > 1

                        Text(
                            text = strings.netPersonBalance.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.outline
                        )

                        if (!isMultiCurrency) {
                            val single = personWithBalance.balancesByCurrency.firstOrNull()
                            val currCode = single?.currencyCode ?: "DZD"
                            val net = single?.netBalance ?: personWithBalance.netBalance
                            val isPositive = net > DebtRepository.MONEY_EPSILON
                            val isNegative = net < -DebtRepository.MONEY_EPSILON

                            val rawNet = when {
                                isPositive -> "+ ${Formatters.formatCurrency(net, currCode)}"
                                isNegative -> "- ${Formatters.formatCurrency(abs(net), currCode)}"
                                else -> Formatters.formatCurrency(0.0, currCode)
                            }
                            Text(
                                text = Formatters.maskIfHidden(rawNet, isBalancesHidden),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Black,
                                color = when {
                                    isPositive -> DebtOwedToYouColor
                                    isNegative -> DebtYouOweColor
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )

                            Text(
                                text = when {
                                    isPositive -> strings.netInYourFavor
                                    isNegative -> strings.netYouOwe
                                    else -> strings.netBalanced
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val nonZeroBalances = personWithBalance.balancesByCurrency.filter { abs(it.netBalance) > DebtRepository.MONEY_EPSILON }
                            if (nonZeroBalances.isEmpty()) {
                                Text(
                                    text = Formatters.maskIfHidden(Formatters.formatCurrency(0.0, "DZD"), isBalancesHidden),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.netBalanced,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    nonZeroBalances.forEach { bal ->
                                        val isPos = bal.netBalance > DebtRepository.MONEY_EPSILON
                                        val isNeg = bal.netBalance < -DebtRepository.MONEY_EPSILON
                                        val rawText = when {
                                            isPos -> "+ ${Formatters.formatCurrency(bal.netBalance, bal.currencyCode)}"
                                            isNeg -> "- ${Formatters.formatCurrency(abs(bal.netBalance), bal.currencyCode)}"
                                            else -> Formatters.formatCurrency(0.0, bal.currencyCode)
                                        }
                                        Text(
                                            text = Formatters.maskIfHidden(rawText, isBalancesHidden),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Black,
                                            color = when {
                                                isPos -> DebtOwedToYouColor
                                                isNeg -> DebtYouOweColor
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Sub totals: Lent vs Borrowed
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${strings.owedToYou}:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                if (!isMultiCurrency) {
                                    val single = personWithBalance.balancesByCurrency.firstOrNull()
                                    val currCode = single?.currencyCode ?: "DZD"
                                    val owed = single?.totalOwedToUser ?: personWithBalance.totalOwedToUser
                                    Text(
                                        text = Formatters.maskIfHidden(Formatters.formatCurrency(owed, currCode), isBalancesHidden),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DebtOwedToYouColor
                                    )
                                } else {
                                    val owedList = personWithBalance.balancesByCurrency.filter { it.totalOwedToUser > DebtRepository.MONEY_EPSILON }
                                    if (owedList.isEmpty()) {
                                        Text(
                                            text = Formatters.maskIfHidden(Formatters.formatCurrency(0.0, "DZD"), isBalancesHidden),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = DebtOwedToYouColor
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            owedList.forEach { bal ->
                                                Text(
                                                    text = Formatters.maskIfHidden(Formatters.formatCurrency(bal.totalOwedToUser, bal.currencyCode), isBalancesHidden),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = DebtOwedToYouColor
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "${strings.youOwe}:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline,
                                    textAlign = TextAlign.End
                                )
                                if (!isMultiCurrency) {
                                    val single = personWithBalance.balancesByCurrency.firstOrNull()
                                    val currCode = single?.currencyCode ?: "DZD"
                                    val owes = single?.totalUserOwes ?: personWithBalance.totalUserOwes
                                    Text(
                                        text = Formatters.maskIfHidden(Formatters.formatCurrency(owes, currCode), isBalancesHidden),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DebtYouOweColor,
                                        textAlign = TextAlign.End
                                    )
                                } else {
                                    val owesList = personWithBalance.balancesByCurrency.filter { it.totalUserOwes > DebtRepository.MONEY_EPSILON }
                                    if (owesList.isEmpty()) {
                                        Text(
                                            text = Formatters.maskIfHidden(Formatters.formatCurrency(0.0, "DZD"), isBalancesHidden),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = DebtYouOweColor,
                                            textAlign = TextAlign.End
                                        )
                                    } else {
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            owesList.forEach { bal ->
                                                Text(
                                                    text = Formatters.maskIfHidden(Formatters.formatCurrency(bal.totalUserOwes, bal.currencyCode), isBalancesHidden),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = DebtYouOweColor,
                                                    textAlign = TextAlign.End
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // FILTER TABS
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chipColors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    FilterChip(
                        selected = selectedFilter == TransactionFilter.ALL,
                        onClick = { selectedFilter = TransactionFilter.ALL },
                        colors = chipColors,
                        label = { Text("${strings.filterAll} (${personWithBalance.transactions.size})") }
                    )
                    FilterChip(
                        selected = selectedFilter == TransactionFilter.ACTIVE,
                        onClick = { selectedFilter = TransactionFilter.ACTIVE },
                        colors = chipColors,
                        label = {
                            Text(
                                "${strings.filterActive} (${personWithBalance.transactions.count { it.computedStatus != DebtStatus.PAID }})"
                            )
                        }
                    )
                    FilterChip(
                        selected = selectedFilter == TransactionFilter.PAID,
                        onClick = { selectedFilter = TransactionFilter.PAID },
                        colors = chipColors,
                        label = {
                            Text(
                                "${strings.filterPaid} (${personWithBalance.transactions.count { it.computedStatus == DebtStatus.PAID }})"
                            )
                        }
                    )
                }
            }

            // TRANSACTIONS LIST
            if (filteredTransactions.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = strings.noTransactionsForPerson,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = strings.recordLentSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredTransactions, key = { it.transaction.id }) { txWithRepayments ->
                    TransactionDetailCard(
                        txWithRepayments = txWithRepayments,
                        isBalancesHidden = isBalancesHidden,
                        onRecordPayment = { onRecordPayment(txWithRepayments) },
                        onEdit = { onEditTransaction(txWithRepayments) },
                        onDelete = { transactionToDelete = txWithRepayments.transaction.id }
                    )
                }
            }
        }
    }
}
}

@Composable
fun TransactionDetailCard(
    txWithRepayments: TransactionWithRepayments,
    isBalancesHidden: Boolean = false,
    onRecordPayment: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    val tx = txWithRepayments.transaction
    val isLent = tx.type == TransactionType.LENT
    var isHistoryExpanded by remember { mutableStateOf(false) }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tx_card_${tx.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (txWithRepayments.dueState == DueState.OVERDUE) DebtOverdueColor.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row: Type Badge + Due Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Type Badge
                Surface(
                    color = if (isLent) DebtOwedToYouContainer else DebtYouOweContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isLent) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                            contentDescription = null,
                            tint = if (isLent) DebtOwedToYouColor else DebtYouOweColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isLent) strings.recordLent else strings.recordBorrowed,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isLent) DebtOwedToYouColor else DebtYouOweColor
                        )
                    }
                }

                // Due State / Status Badge
                Surface(
                    color = when (txWithRepayments.computedStatus) {
                        DebtStatus.PAID -> DebtOwedToYouContainer
                        else -> when (txWithRepayments.dueState) {
                            DueState.OVERDUE -> DebtOverdueColor
                            DueState.DUE_TODAY -> DebtDueSoonColor
                            DueState.UPCOMING -> MaterialTheme.colorScheme.secondaryContainer
                            DueState.NO_DUE_DATE -> MaterialTheme.colorScheme.surfaceVariant
                            DueState.PAID -> DebtOwedToYouContainer
                        }
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = Formatters.getDueStatusText(
                            txWithRepayments.dueState,
                            txWithRepayments.daysDiff,
                            tx.dueDate,
                            strings
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            txWithRepayments.computedStatus == DebtStatus.PAID -> DebtOwedToYouColor
                            txWithRepayments.dueState == DueState.OVERDUE || txWithRepayments.dueState == DueState.DUE_TODAY -> Color.White
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Amount Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.originalAmount,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        text = Formatters.maskIfHidden(
                            Formatters.formatCurrency(tx.amount, tx.currencyCode),
                            isBalancesHidden
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isLent) DebtOwedToYouColor else DebtYouOweColor
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = strings.remainingAmount,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.End
                    )
                    Text(
                        text = Formatters.maskIfHidden(
                            Formatters.formatCurrency(txWithRepayments.remainingAmount, tx.currencyCode),
                            isBalancesHidden
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = if (txWithRepayments.computedStatus == DebtStatus.PAID) DebtSettledColor
                        else if (isLent) DebtOwedToYouColor else DebtYouOweColor,
                        textAlign = TextAlign.End
                    )
                }
            }

            // Dates info
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.transactionDateLabel}: ${Formatters.formatDate(tx.transactionDate)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (tx.dueDate != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${strings.dueDateLabel}: ${Formatters.formatDate(tx.dueDate)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Note
            if (tx.note.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "“${tx.note}”",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // REPAYMENT HISTORY ACCORDION (If repayments exist)
            if (txWithRepayments.repayments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isHistoryExpanded = !isHistoryExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${strings.repaymentsHistory} (${txWithRepayments.repayments.size}) • ${strings.repaidAmount}: ${
                            Formatters.maskIfHidden(
                                Formatters.formatCurrency(txWithRepayments.totalRepaid, tx.currencyCode),
                                isBalancesHidden
                            )
                        }",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (isHistoryExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                AnimatedVisibility(visible = isHistoryExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        txWithRepayments.repayments.forEach { rep ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = Formatters.maskIfHidden(
                                                Formatters.formatCurrency(rep.amount, tx.currencyCode),
                                                isBalancesHidden
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = DebtOwedToYouColor
                                        )
                                        if (rep.note.isNotBlank()) {
                                            Text(
                                                text = rep.note,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = Formatters.formatDate(rep.repaymentDate),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (txWithRepayments.computedStatus != DebtStatus.PAID) {
                    Button(
                        onClick = onRecordPayment,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("tx_record_payment_${tx.id}"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.recordPayment)
                    }
                } else {
                    Surface(
                        color = DebtOwedToYouContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp, horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = DebtOwedToYouColor, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.paidInFull, color = DebtOwedToYouColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("tx_edit_${tx.id}")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = strings.editTransaction)
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("tx_delete_${tx.id}")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = strings.deleteTransaction, tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
