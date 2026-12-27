package com.duyuni.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.duyuni.app.data.AppLockStore
import com.duyuni.app.ui.components.AppBackground
import com.duyuni.app.util.LocalStrings
import java.util.Locale

@Composable
fun AppLockScreen(
    onPinEntered: (String) -> Unit,
    onResetViaAccount: () -> Unit,
    remainingAttempts: Int,
    lockoutUntilMillis: Long,
    modifier: Modifier = Modifier,
    onLockoutExpired: () -> Unit = {}
) {
    val strings = LocalStrings.current
    var enteredPin by remember { mutableStateOf("") }
    var showResetConfirmDialog by rememberSaveable { mutableStateOf(false) }

    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lockoutUntilMillis) {
        currentTime = System.currentTimeMillis()
        if (lockoutUntilMillis > currentTime) {
            while (System.currentTimeMillis() < lockoutUntilMillis) {
                delay(1_000L)
                currentTime = System.currentTimeMillis()
            }
            onLockoutExpired()
        }
    }
    val isLockedOut = lockoutUntilMillis > currentTime
    val minutesRemaining = if (isLockedOut) {
        maxOf(1, ((lockoutUntilMillis - currentTime + 59_999L) / 60_000L).toInt())
    } else {
        0
    }

    AppBackground(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("app_lock_screen"),
            contentAlignment = Alignment.Center
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // 1. Lock Icon
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = strings.appLockScreenTitle,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            // 2. Title Text
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = strings.appLockScreenTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            // 3. Subtitle Text
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = strings.appLockEnterPinPrompt,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            // 4. PIN Indicator Row
            Spacer(modifier = Modifier.height(28.dp))
            val pinStateDescription = String.format(Locale.US, strings.appLockPinDigitsEntered, enteredPin.length, 4)
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .semantics { stateDescription = pinStateDescription }
                    .testTag("app_lock_pin_dots")
            ) {
                for (i in 0 until 4) {
                    val isFilled = i < enteredPin.length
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

            // 5 & 6. Error & Lockout messages
            Spacer(modifier = Modifier.height(16.dp))
            if (isLockedOut) {
                Text(
                    text = String.format(Locale.US, strings.appLockLockedOut, minutesRemaining),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            } else if (remainingAttempts < AppLockStore.MAX_FAILED_ATTEMPTS) {
                Text(
                    text = String.format(Locale.US, strings.appLockWrongPin, remainingAttempts),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            } else {
                Spacer(modifier = Modifier.height(18.dp))
            }

            // 7. Numeric Keypad
            Spacer(modifier = Modifier.height(24.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val digitRows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                for (row in digitRows) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (digit in row) {
                            KeypadButton(
                                text = digit,
                                testTag = "app_lock_digit_$digit",
                                enabled = !isLockedOut,
                                onClick = {
                                    if (!isLockedOut && enteredPin.length < 4) {
                                        val newPin = enteredPin + digit
                                        if (newPin.length == 4) {
                                            onPinEntered(newPin)
                                            enteredPin = ""
                                        } else {
                                            enteredPin = newPin
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                // Bottom row: Empty placeholder | 0 | Backspace
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.size(width = 72.dp, height = 64.dp))

                    KeypadButton(
                        text = "0",
                        testTag = "app_lock_digit_0",
                        enabled = !isLockedOut,
                        onClick = {
                            if (!isLockedOut && enteredPin.length < 4) {
                                val newPin = enteredPin + "0"
                                if (newPin.length == 4) {
                                    onPinEntered(newPin)
                                    enteredPin = ""
                                } else {
                                    enteredPin = newPin
                                }
                            }
                        }
                    )

                    Surface(
                        modifier = Modifier
                            .size(width = 72.dp, height = 64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .semantics { role = Role.Button }
                            .clickable(enabled = !isLockedOut && enteredPin.isNotEmpty()) {
                                if (enteredPin.isNotEmpty()) {
                                    enteredPin = enteredPin.dropLast(1)
                                }
                            }
                            .testTag("app_lock_backspace"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = if (!isLockedOut && enteredPin.isNotEmpty()) 0.6f else 0.2f
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = strings.backspaceContentDescription,
                                tint = if (!isLockedOut && enteredPin.isNotEmpty())
                                    MaterialTheme.colorScheme.onSurface
                                else
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            )
                        }
                    }
                }
            }

            // 8. Forgot PIN Button
            Spacer(modifier = Modifier.height(20.dp))
            TextButton(
                onClick = { showResetConfirmDialog = true },
                modifier = Modifier.testTag("app_lock_forgot_pin_button")
            ) {
                Text(
                    text = strings.appLockForgotPin,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Confirmation Dialog for Reset via account
        if (showResetConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showResetConfirmDialog = false },
                title = {
                    Text(
                        text = strings.appLockResetViaAccount,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = strings.appLockResetDialogBody,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showResetConfirmDialog = false
                            onResetViaAccount()
                        },
                        modifier = Modifier.testTag("app_lock_confirm_reset_button")
                    ) {
                        Text(strings.appLockResetConfirmButton)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showResetConfirmDialog = false }
                    ) {
                        Text(strings.cancel)
                    }
                }
            )
        }
    }
}
}

@Composable
private fun KeypadButton(
    text: String,
    testTag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(width = 72.dp, height = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .semantics { role = Role.Button }
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.6f else 0.2f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
        }
    }
}
