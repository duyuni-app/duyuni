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
import com.duyuni.app.data.DebtRepository
import com.duyuni.app.ui.components.DuyuniTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.duyuni.app.util.AmountInput
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.AppPrivacyManager
import com.duyuni.app.util.DialogMessageKey
import com.duyuni.app.util.Formatters
import com.duyuni.app.util.LocalStrings
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

@Composable
fun RecordPaymentDialog(
    transactionWithRepayments: TransactionWithRepayments,
    currencyCode: String,
    isSaving: Boolean = false,
    isOverpaid: Boolean = transactionWithRepayments.isOverpaid,
    onDismiss: () -> Unit,
    onConfirmPayment: (amount: Double, date: Long, note: String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val isBalancesHidden by AppPrivacyManager.isBalancesHidden.collectAsStateWithLifecycle()
    var isClicked by remember { mutableStateOf(false) }

    LaunchedEffect(isSaving) {
        if (!isSaving) {
            isClicked = false
        }
    }
    val tx = transactionWithRepayments.transaction
    val effectiveIsOverpaid = isOverpaid || transactionWithRepayments.isOverpaid
    val remaining = maxOf(0.0, transactionWithRepayments.remainingAmount)

    val appCurrency = AppCurrency.fromCode(currencyCode)
    val currentLang by AppLanguageManager.currentLanguage.collectAsStateWithLifecycle()
    val currencySymbol = if (currentLang == AppLanguageManager.LANG_ARABIC) appCurrency.symbolAr else appCurrency.symbolEn
    val basePaymentLabel = strings.paymentAmountLabel.replace(Regex("\\s*\\([^)]*\\)"), "").trim()
    val paymentInputLabel = "$basePaymentLabel ($currencySymbol) *"

    var amountText by rememberSaveable { mutableStateOf("") }
    var paymentDateMillis by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    var noteText by rememberSaveable { mutableStateOf("") }
    var amountErrorKey by rememberSaveable { mutableStateOf<DialogMessageKey?>(null) }
    val amountError = amountErrorKey?.resolve(strings)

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
        onDismissRequest = { if (!isSaving && !isClicked) onDismiss() },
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
                                text = Formatters.maskIfHidden(
                                    Formatters.formatCurrency(tx.amount, currencyCode),
                                    isBalancesHidden
                                ),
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
                                text = Formatters.maskIfHidden(
                                    Formatters.formatCurrency(transactionWithRepayments.totalRepaid, currencyCode),
                                    isBalancesHidden
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.remainingAmount}:",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (effectiveIsOverpaid) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                            if (effectiveIsOverpaid) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("overpaid_indicator")
                                ) {
                                    Text(
                                        text = strings.overpaidIndicator,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = Formatters.maskIfHidden(
                                        Formatters.formatCurrency(remaining, currencyCode),
                                        isBalancesHidden
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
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
                    if (remaining > DebtRepository.MONEY_EPSILON) {
                        val formattedFullRemaining = remember(remaining) {
                            if (remaining.isFinite()) {
                                remaining.toBigDecimal().setScale(2, RoundingMode.HALF_UP).toPlainString()
                            } else ""
                        }
                        FilterChip(
                            selected = amountText == formattedFullRemaining,
                            onClick = {
                                amountText = formattedFullRemaining
                                amountErrorKey = null
                            },
                            label = { Text(strings.fullPaymentSettledBadge) },
                            leadingIcon = {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("quick_full_payoff")
                        )
                    }

                    if (remaining > 100) {
                        val halfRounded = remember(remaining) {
                            val halfBd = BigDecimal.valueOf(remaining)
                                .divide(BigDecimal(2), 2, RoundingMode.HALF_UP)
                            Formatters.formatEditableAmount(halfBd)
                        }
                        FilterChip(
                            selected = amountText == halfRounded,
                            onClick = {
                                amountText = halfRounded
                                amountErrorKey = null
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
                        amountText = AmountInput.filter(amountText, it)
                        amountErrorKey = null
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
                    if (isSaving || isClicked || effectiveIsOverpaid || remaining <= DebtRepository.MONEY_EPSILON) return@Button
                    val amountBd = AmountInput.parse(amountText)
                    if (amountBd == null || amountBd <= BigDecimal.ZERO) {
                        amountErrorKey = DialogMessageKey.PAYMENT_AMOUNT_INVALID
                        return@Button
                    }
                    val maxAllowed = if (remaining.isFinite()) {
                        BigDecimal.valueOf(remaining).add(BigDecimal.valueOf(DebtRepository.MONEY_EPSILON))
                    } else {
                        BigDecimal.ZERO
                    }
                    if (amountBd > maxAllowed) {
                        amountErrorKey = DialogMessageKey.PAYMENT_EXCEEDS_REMAINING
                        return@Button
                    }

                    isClicked = true
                    onConfirmPayment(amountBd.toDouble(), paymentDateMillis, noteText.trim())
                },
                enabled = !isSaving && !isClicked && !effectiveIsOverpaid && remaining > DebtRepository.MONEY_EPSILON,
                modifier = Modifier.testTag("confirm_repayment_button")
            ) {
                Text(strings.confirmPayment)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving && !isClicked,
                modifier = Modifier.testTag("cancel_repayment_button")
            ) {
                Text(strings.cancel)
            }
        }
    )
}
