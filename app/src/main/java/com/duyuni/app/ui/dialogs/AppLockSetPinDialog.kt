package com.duyuni.app.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.duyuni.app.util.DialogMessageKey
import com.duyuni.app.util.LocalStrings

@Composable
fun AppLockSetPinDialog(
    onDismiss: () -> Unit,
    onPinSet: (String) -> Unit
) {
    val strings = LocalStrings.current
    var step by remember { mutableIntStateOf(1) } // 1 = Enter new PIN, 2 = Confirm PIN
    var firstPin by remember { mutableStateOf("") }
    var currentInput by remember { mutableStateOf("") }
    var errorKey by rememberSaveable { mutableStateOf<DialogMessageKey?>(null) }
    val errorMessage = errorKey?.resolve(strings)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("app_lock_set_pin_dialog"),
        shape = RoundedCornerShape(20.dp),
        icon = {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = if (step == 1) strings.appLockSetPinTitle else strings.appLockConfirmPinTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("set_pin_title")
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = if (step == 1) strings.appLockEnterNewPin else strings.appLockReenterPin,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                // 4-dot indicator
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until 4) {
                        val isFilled = i < currentInput.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isFilled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("set_pin_error")
                    )
                }

                // Numeric keypad
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val digitRows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9")
                    )
                    for (row in digitRows) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (digit in row) {
                                KeypadCell(
                                    text = digit,
                                    testTag = "set_pin_digit_$digit",
                                    onClick = {
                                        if (currentInput.length < 4) {
                                            errorKey = null
                                            val next = currentInput + digit
                                            if (next.length == 4) {
                                                if (step == 1) {
                                                    firstPin = next
                                                    currentInput = ""
                                                    step = 2
                                                } else {
                                                    if (next == firstPin) {
                                                        onPinSet(next)
                                                    } else {
                                                        errorKey = DialogMessageKey.PIN_MISMATCH
                                                        currentInput = ""
                                                    }
                                                }
                                            } else {
                                                currentInput = next
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Bottom row: Empty | 0 | Backspace
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = Modifier.size(width = 64.dp, height = 52.dp))

                        KeypadCell(
                            text = "0",
                            testTag = "set_pin_digit_0",
                            onClick = {
                                if (currentInput.length < 4) {
                                    errorKey = null
                                    val next = currentInput + "0"
                                    if (next.length == 4) {
                                        if (step == 1) {
                                            firstPin = next
                                            currentInput = ""
                                            step = 2
                                        } else {
                                            if (next == firstPin) {
                                                onPinSet(next)
                                            } else {
                                                errorKey = DialogMessageKey.PIN_MISMATCH
                                                currentInput = ""
                                            }
                                        }
                                    } else {
                                        currentInput = next
                                    }
                                }
                            }
                        )

                        Surface(
                            modifier = Modifier
                                .size(width = 64.dp, height = 52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = currentInput.isNotEmpty()) {
                                    if (currentInput.isNotEmpty()) {
                                        currentInput = currentInput.dropLast(1)
                                        errorKey = null
                                    }
                                }
                                .testTag("set_pin_backspace"),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = if (currentInput.isNotEmpty()) 0.6f else 0.2f
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = strings.backspaceContentDescription,
                                    tint = if (currentInput.isNotEmpty())
                                        MaterialTheme.colorScheme.onSurface
                                    else
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("set_pin_cancel_button")
            ) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
private fun KeypadCell(
    text: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(width = 64.dp, height = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
