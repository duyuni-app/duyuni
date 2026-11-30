package com.duyuni.app.ui.dialogs

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.duyuni.app.ui.components.DuyuniTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.duyuni.app.model.AppCurrency
import com.duyuni.app.model.TransactionType
import com.duyuni.app.model.TransactionWithRepayments
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.Formatters
import com.duyuni.app.util.LocalStrings
import java.util.Calendar

@Composable
fun RecordPaymentDialog(
    transactionWithRepayments: TransactionWithRepayments,
    currencyCode: String,
    onDismiss: () -> Unit,
    onConfirmPayment: (amount: Double, date: Long, note: String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val tx = transactionWithRepayments.transaction
    val remaining = transactionWithRepayments.remainingAmount

    val appCurrency = AppCurrency.fromCode(currencyCode)
    val currentLang = AppLanguageManager.currentLanguage.value
    val currencySymbol = if (currentLang == AppLanguageManager.LANG_ARABIC) appCurrency.symbolAr else appCurrency.symbolEn
    val basePaymentLabel = strings.paymentAmountLabel.replace(Regex("\\s*\\([^)]*\\)"), "").trim()
    val paymentInputLabel = "$basePaymentLabel ($currencySymbol) *"

    var amountText by remember { mutableStateOf("") }
    var paymentDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var noteText by remember { mutableStateOf("") }
    var amountError by remember { mutableStateOf<String?>(null) }

    fun showDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = paymentDateMillis }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val chosen = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                }
                paymentDateMillis = chosen.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Payment,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = strings.recordPaymentTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Info Summary Box
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (tx.type == TransactionType.LENT)
                                "${strings.repaymentsHistory}: ${transactionWithRepayments.personName}"
                            else
                                "${strings.recordPayment}: ${transactionWithRepayments.personName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${strings.originalAmount}:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatCurrency(tx.amount, currencyCode),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${strings.repaidAmount}:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatCurrency(transactionWithRepayments.totalRepaid, currencyCode),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${strings.remainingAmount}:",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = Formatters.formatCurrency(remaining, currencyCode),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Quick presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = amountText == remaining.toLong().toString() || amountText == remaining.toString(),
                        onClick = {
                            amountText = if (remaining % 1.0 == 0.0) remaining.toLong().toString() else remaining.toString()
                            amountError = null
                        },
                        label = { Text(strings.fullPaymentSettledBadge) },
                        leadingIcon = {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("quick_full_payoff")
                    )

                    if (remaining > 100) {
                        val half = remaining / 2.0
                        val halfRounded = if (half % 1.0 == 0.0) half.toLong().toString() else "%.2f".format(half)
                        FilterChip(
                            selected = amountText == halfRounded,
                            onClick = {
                                amountText = halfRounded
                                amountError = null
                            },
                            label = { Text(strings.partialPaymentBadge) },
                            modifier = Modifier.testTag("quick_half_payoff")
                        )
                    }
                }

                // Repayment Amount Input
                DuyuniTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { char -> char.isDigit() || char == '.' }
                        amountError = null
                    },
                    label = { Text(paymentInputLabel) },
                    isError = amountError != null,
                    supportingText = amountError?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("repayment_amount_input")
                )

                // Repayment Date
                DuyuniTextField(
                    value = Formatters.formatDate(paymentDateMillis),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("${strings.paymentDateLabel} *") },
                    trailingIcon = {
                        Icon(
                            Icons.Default.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.clickable { showDatePicker() }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker() }
                        .testTag("repayment_date_picker")
                )

                // Note
                DuyuniTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(strings.paymentNoteLabel) },
                    placeholder = { Text(strings.notesPlaceholder) },
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("repayment_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountVal = amountText.toDoubleOrNull()
                    if (amountVal == null || amountVal <= 0.0) {
                        amountError = strings.validationPaymentAmountInvalid
                        return@Button
                    }
                    if (amountVal > (remaining + 0.001)) {
                        amountError = strings.validationPaymentExceedsRemaining
                        return@Button
                    }

                    onConfirmPayment(amountVal, paymentDateMillis, noteText.trim())
                },
                modifier = Modifier.testTag("confirm_repayment_button")
            ) {
                Text(strings.confirmPayment)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_repayment_button")
            ) {
                Text(strings.cancel)
            }
        }
    )
}
