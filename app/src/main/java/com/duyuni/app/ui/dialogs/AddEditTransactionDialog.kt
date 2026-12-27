package com.duyuni.app.ui.dialogs

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import com.duyuni.app.ui.components.DuyuniTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.duyuni.app.model.AppCurrency
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.model.TransactionType
import com.duyuni.app.ui.theme.DebtOwedToYouColor
import com.duyuni.app.ui.theme.DebtYouOweColor
import com.duyuni.app.util.AmountInput
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.Formatters
import com.duyuni.app.util.LocalStrings
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditTransactionDialog(
    transactionToEdit: DebtTransaction? = null,
    peopleList: List<PersonWithBalance>,
    preselectedPersonId: String? = null,
    defaultType: TransactionType = TransactionType.LENT,
    isSaving: Boolean = false,
    externalError: String? = null,
    onClearExternalError: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (
        personId: String,
        personName: String,
        type: TransactionType,
        amount: Double,
        date: Long,
        dueDate: Long?,
        reminderDays: Int?,
        note: String,
        currencyCode: String
    ) -> Unit,
    onAddNewPerson: ((firstName: String, lastName: String, phone: String, onCreated: (Person) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val strings = LocalStrings.current

    var selectedCurrency by rememberSaveable {
        mutableStateOf(transactionToEdit?.currencyCode ?: "DZD")
    }

    val appCurrency = AppCurrency.fromCode(selectedCurrency)
    val currentLang = AppLanguageManager.currentLanguage.value
    val currencySymbol = if (currentLang == AppLanguageManager.LANG_ARABIC) appCurrency.symbolAr else appCurrency.symbolEn
    val baseAmountLabel = strings.amountLabel.replace(Regex("\\s*\\([^)]*\\)"), "").trim()
    val amountInputLabel = "$baseAmountLabel ($currencySymbol) *"

    var selectedType by rememberSaveable {
        mutableStateOf(transactionToEdit?.type ?: defaultType)
    }

    var selectedPersonId by rememberSaveable {
        mutableStateOf(transactionToEdit?.personId ?: preselectedPersonId ?: peopleList.firstOrNull()?.person?.id)
    }
    val selectedPerson = if (selectedPersonId != null) {
        peopleList.find { it.person.id == selectedPersonId }
    } else {
        null
    }
    val isArchivedOwner = selectedPerson?.person?.isArchived == true &&
        (selectedPersonId == transactionToEdit?.personId || selectedPersonId == preselectedPersonId)
    val isPersonUnresolved = selectedPersonId != null && selectedPerson == null
    var personDropdownExpanded by remember { mutableStateOf(false) }

    var contactToConfirm by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    var showPermissionDeniedDialog by rememberSaveable { mutableStateOf(false) }
    var pendingPersonIdToSelect by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(peopleList, pendingPersonIdToSelect) {
        val targetId = pendingPersonIdToSelect
        if (targetId != null) {
            val found = peopleList.find { it.person.id == targetId }
            if (found != null) {
                selectedPersonId = found.person.id
                pendingPersonIdToSelect = null
            }
        }
    }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { contactUri: Uri? ->
        if (contactUri != null) {
            extractContactDetails(context, contactUri) { name, phone ->
                contactToConfirm = Pair(name, phone)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            contactPickerLauncher.launch(null)
        } else {
            showPermissionDeniedDialog = true
        }
    }

    val launchContactPicker = {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            contactPickerLauncher.launch(null)
        } else {
            permissionLauncher.launch(android.Manifest.permission.READ_CONTACTS)
        }
    }

    var amountText by rememberSaveable {
        mutableStateOf(
            if (transactionToEdit != null && transactionToEdit.amount.isFinite()) {
                transactionToEdit.amount.toBigDecimal().setScale(2, RoundingMode.HALF_UP).toPlainString()
            } else ""
        )
    }
    var amountError by rememberSaveable { mutableStateOf<String?>(null) }

    var txDateMillis by rememberSaveable {
        mutableStateOf(transactionToEdit?.transactionDate ?: System.currentTimeMillis())
    }

    var hasDueDate by rememberSaveable {
        mutableStateOf(transactionToEdit?.dueDate != null)
    }
    var dueDateMillis by rememberSaveable {
        mutableStateOf(
            transactionToEdit?.dueDate ?: (System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000)
        )
    }

    var selectedReminderDays by rememberSaveable {
        mutableStateOf<Int?>(transactionToEdit?.reminderDaysBefore ?: 3)
    }

    var noteText by rememberSaveable { mutableStateOf(transactionToEdit?.note ?: "") }

    // Date Picker helper
    fun showDatePicker(initialMillis: Long, onDateSelected: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = initialMillis }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val chosen = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                }
                onDateSelected(chosen.timeInMillis)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    AlertDialog(
        onDismissRequest = {
            if (!isSaving) {
                onClearExternalError()
                onDismiss()
            }
        },
        title = {
            Text(
                text = if (transactionToEdit == null) strings.recordNewDebtTitle else strings.editDebtTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!externalError.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transaction_dialog_error")
                    ) {
                        Text(
                            text = externalError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                // TYPE TOGGLE: LENT vs BORROWED
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // LENT BUTTON
                    OutlinedCard(
                        onClick = {
                            selectedType = TransactionType.LENT
                            onClearExternalError()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("type_lent_button"),
                        border = BorderStroke(
                            width = if (selectedType == TransactionType.LENT) 2.dp else 1.dp,
                            color = if (selectedType == TransactionType.LENT) DebtOwedToYouColor else MaterialTheme.colorScheme.outlineVariant
                        ),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = if (selectedType == TransactionType.LENT)
                                DebtOwedToYouColor.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = null,
                                tint = if (selectedType == TransactionType.LENT) DebtOwedToYouColor else MaterialTheme.colorScheme.outline
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = strings.recordLent,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedType == TransactionType.LENT) DebtOwedToYouColor else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = strings.owedToYou,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // BORROWED BUTTON
                    OutlinedCard(
                        onClick = {
                            selectedType = TransactionType.BORROWED
                            onClearExternalError()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("type_borrowed_button"),
                        border = BorderStroke(
                            width = if (selectedType == TransactionType.BORROWED) 2.dp else 1.dp,
                            color = if (selectedType == TransactionType.BORROWED) DebtYouOweColor else MaterialTheme.colorScheme.outlineVariant
                        ),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = if (selectedType == TransactionType.BORROWED)
                                DebtYouOweColor.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowDownward,
                                contentDescription = null,
                                tint = if (selectedType == TransactionType.BORROWED) DebtYouOweColor else MaterialTheme.colorScheme.outline
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = strings.recordBorrowed,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedType == TransactionType.BORROWED) DebtYouOweColor else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = strings.youOwe,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // PERSON SELECTOR
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isPersonUnresolved) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("person_unresolved_error")
                        ) {
                            Text(
                                text = strings.validationOwnerUnavailable,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else if (isArchivedOwner && selectedPerson != null) {
                        DuyuniTextField(
                            value = selectedPerson.person.fullName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("${strings.selectPersonLabel} *") },
                            supportingText = { Text(strings.archivedCustomersTitle) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("person_selector_readonly")
                        )
                    } else if (peopleList.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = strings.noPeopleFoundDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = personDropdownExpanded,
                            onExpandedChange = { personDropdownExpanded = !personDropdownExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            DuyuniTextField(
                                value = selectedPerson?.person?.fullName ?: strings.selectPersonPrompt,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("${strings.selectPersonLabel} *") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = personDropdownExpanded) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                                    .testTag("person_selector_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = personDropdownExpanded,
                                onDismissRequest = { personDropdownExpanded = false }
                            ) {
                                peopleList.forEach { pwb ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(pwb.person.fullName, fontWeight = FontWeight.SemiBold)
                                                if (pwb.person.phoneNumber.isNotBlank()) {
                                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                        Text(
                                                            pwb.person.phoneNumber,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.outline
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        onClick = {
                                            selectedPersonId = pwb.person.id
                                            personDropdownExpanded = false
                                            onClearExternalError()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (!isArchivedOwner) {
                        IconButton(
                            onClick = { launchContactPicker() },
                            modifier = Modifier.testTag("import_contact_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Contacts,
                                contentDescription = strings.importFromContacts,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // CURRENCY SELECTOR
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = strings.currencyLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCurrency == "DZD",
                            onClick = {
                                selectedCurrency = "DZD"
                                onClearExternalError()
                            },
                            label = { Text(strings.currencyDzd) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("currency_chip_dzd")
                        )
                        FilterChip(
                            selected = selectedCurrency == "EUR",
                            onClick = {
                                selectedCurrency = "EUR"
                                onClearExternalError()
                            },
                            label = { Text(strings.currencyEur) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("currency_chip_eur")
                        )
                        FilterChip(
                            selected = selectedCurrency == "USD",
                            onClick = {
                                selectedCurrency = "USD"
                                onClearExternalError()
                            },
                            label = { Text(strings.currencyUsd) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("currency_chip_usd")
                        )
                    }
                }

                // AMOUNT INPUT
                DuyuniTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = AmountInput.filter(amountText, it)
                        amountError = null
                        onClearExternalError()
                    },
                    label = { Text(amountInputLabel) },
                    placeholder = { Text(strings.amountPlaceholder) },
                    isError = amountError != null,
                    supportingText = amountError?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("amount_input")
                )

                // TRANSACTION DATE
                DuyuniTextField(
                    value = Formatters.formatDate(txDateMillis),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(strings.transactionDateLabel) },
                    trailingIcon = {
                        Icon(
                            Icons.Default.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.clickable {
                                showDatePicker(txDateMillis) { txDateMillis = it }
                            }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showDatePicker(txDateMillis) { txDateMillis = it }
                        }
                        .testTag("tx_date_picker")
                )

                // DUE DATE TOGGLE & PICKER
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.dueDateLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = strings.upcomingSectionTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = hasDueDate,
                        onCheckedChange = { hasDueDate = it },
                        modifier = Modifier.testTag("due_date_toggle")
                    )
                }

                if (hasDueDate) {
                    DuyuniTextField(
                        value = Formatters.formatDate(dueDateMillis),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("${strings.dueDateLabel} *") },
                        trailingIcon = {
                            Icon(
                                Icons.Default.CalendarToday,
                                contentDescription = null,
                                modifier = Modifier.clickable {
                                    showDatePicker(dueDateMillis) { dueDateMillis = it }
                                }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showDatePicker(dueDateMillis) { dueDateMillis = it }
                            }
                            .testTag("due_date_picker")
                    )

                    // REMINDER SETTINGS
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text(
                                text = strings.advanceReminderLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                1 to strings.reminderOneDay,
                                3 to strings.reminderThreeDays,
                                7 to strings.reminderSevenDays,
                                15 to strings.reminderFifteenDays
                            ).forEach { (days, label) ->
                                FilterChip(
                                    selected = selectedReminderDays == days,
                                    onClick = { selectedReminderDays = days },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("reminder_${days}d")
                                )
                            }
                            FilterChip(
                                selected = selectedReminderDays == null,
                                onClick = { selectedReminderDays = null },
                                label = { Text(strings.reminderNone) }
                            )
                        }
                    }
                }

                // NOTE
                DuyuniTextField(
                    value = noteText,
                    onValueChange = {
                        noteText = it
                        onClearExternalError()
                    },
                    label = { Text(strings.notesOptionalLabel) },
                    placeholder = { Text(strings.notesPlaceholder) },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSaving) return@Button
                    val person = selectedPerson
                    if (person == null || person.person.id != selectedPersonId) {
                        amountError = if (isPersonUnresolved) {
                            strings.validationOwnerUnavailable
                        } else {
                            strings.validationPersonRequired
                        }
                        return@Button
                    }
                    val amountBd = AmountInput.parse(amountText)
                    if (amountBd == null || amountBd <= BigDecimal.ZERO) {
                        amountError = strings.validationAmountRequired
                        return@Button
                    }

                    onSave(
                        person.person.id,
                        person.person.fullName,
                        selectedType,
                        amountBd.toDouble(),
                        txDateMillis,
                        if (hasDueDate) dueDateMillis else null,
                        if (hasDueDate) selectedReminderDays else null,
                        noteText.trim(),
                        selectedCurrency
                    )
                },
                enabled = !isSaving && selectedPerson != null,
                modifier = Modifier.testTag("save_transaction_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedType == TransactionType.LENT) DebtOwedToYouColor else DebtYouOweColor
                )
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onClearExternalError()
                    onDismiss()
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("cancel_transaction_button")
            ) {
                Text(strings.cancel)
            }
        }
    )

    if (contactToConfirm != null) {
        val initialPair = contactToConfirm!!
        var confirmName by rememberSaveable(initialPair) { mutableStateOf(initialPair.first) }
        var confirmPhone by rememberSaveable(initialPair) {
            mutableStateOf(Formatters.normalizePhoneNumber(initialPair.second))
        }
        var confirmError by rememberSaveable { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = {
                onClearExternalError()
                contactToConfirm = null
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Contacts,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(
                        text = strings.importFromContacts,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!externalError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_contact_error")
                        ) {
                            Text(
                                text = externalError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    DuyuniTextField(
                        value = confirmName,
                        onValueChange = {
                            confirmName = it
                            if (it.isNotBlank()) confirmError = null
                            onClearExternalError()
                        },
                        label = { Text("${strings.firstNameLabel} *") },
                        isError = confirmError != null,
                        supportingText = confirmError?.let { { Text(it) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_contact_name")
                    )

                    DuyuniTextField(
                        value = confirmPhone,
                        onValueChange = {
                            confirmPhone = it
                            onClearExternalError()
                        },
                        label = { Text(strings.phoneNumberLabel) },
                        leadingIcon = {
                            Icon(Icons.Default.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_contact_phone")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmedName = confirmName.trim()
                        if (trimmedName.isBlank()) {
                            confirmError = strings.validationFirstNameRequired
                            return@Button
                        }
                        val nameParts = trimmedName.split(" ", limit = 2)
                        val firstName = nameParts.getOrNull(0) ?: ""
                        val lastName = nameParts.getOrNull(1) ?: ""
                        val phone = confirmPhone.trim()

                        if (onAddNewPerson != null) {
                            onAddNewPerson(firstName, lastName, phone) { newPerson ->
                                val newPwb = PersonWithBalance(
                                    person = newPerson,
                                    totalLentOriginal = 0.0,
                                    totalBorrowedOriginal = 0.0,
                                    totalOwedToUser = 0.0,
                                    totalUserOwes = 0.0,
                                    netBalance = 0.0,
                                    activeDebtCount = 0,
                                    overdueDebtCount = 0
                                )
                                selectedPersonId = newPwb.person.id
                                pendingPersonIdToSelect = newPerson.id
                                contactToConfirm = null
                            }
                        } else {
                            contactToConfirm = null
                        }
                    },
                    modifier = Modifier.testTag("save_imported_contact_button")
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onClearExternalError()
                        contactToConfirm = null
                    },
                    modifier = Modifier.testTag("cancel_imported_contact_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showPermissionDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDeniedDialog = false },
            title = {
                Text(
                    text = strings.contactsPermissionDeniedTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = strings.contactsPermissionDeniedMessage,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionDeniedDialog = false
                        try {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    }
                ) {
                    Text(strings.openSettingsButton)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPermissionDeniedDialog = false }
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

private fun extractContactDetails(
    context: Context,
    contactUri: Uri,
    onResult: (name: String, phone: String) -> Unit
) {
    try {
        var contactName = ""
        var contactPhone = ""

        val cr = context.contentResolver
        val cursor = cr.query(contactUri, null, null, null, null)
        cursor?.use { c ->
            if (c.moveToFirst()) {
                val idIndex = c.getColumnIndex(ContactsContract.Contacts._ID)
                val nameIndex = c.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                val hasPhoneIndex = c.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER)

                val contactId = if (idIndex != -1) c.getString(idIndex) else null
                contactName = if (nameIndex != -1) c.getString(nameIndex) ?: "" else ""
                val hasPhone = if (hasPhoneIndex != -1) c.getInt(hasPhoneIndex) > 0 else false

                if (hasPhone && contactId != null) {
                    val phoneCursor = cr.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        null,
                        "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                        arrayOf(contactId),
                        null
                    )
                    phoneCursor?.use { pCursor ->
                        if (pCursor.moveToFirst()) {
                            val phoneIndex = pCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                            if (phoneIndex != -1) {
                                contactPhone = pCursor.getString(phoneIndex) ?: ""
                            }
                        }
                    }
                }
            }
        }
        onResult(contactName, contactPhone)
    } catch (_: Exception) {
        onResult("", "")
    }
}
