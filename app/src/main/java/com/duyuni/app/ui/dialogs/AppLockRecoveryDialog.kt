package com.duyuni.app.ui.dialogs

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.duyuni.app.ui.components.DuyuniTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.duyuni.app.ui.MainViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.duyuni.app.ui.components.GoogleLogo
import com.duyuni.app.util.DialogMessageKey
import com.duyuni.app.util.LocalStrings
import kotlinx.coroutines.launch

@Composable
fun AppLockRecoveryDialog(
    isGoogleUser: Boolean,
    onDismiss: () -> Unit,
    onVerifyPassword: suspend (String) -> Result<Unit> = { Result.success(Unit) },
    onVerifyGoogle: suspend (Context) -> Result<Unit> = { Result.success(Unit) },
    onSuccess: () -> Unit,
    externalState: MainViewModel.AccountMutationState? = null,
    onSubmitVerifyPassword: ((String) -> Unit)? = null,
    onSubmitVerifyGoogle: (() -> Unit)? = null,
    onResetExternalState: (() -> Unit)? = null
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var password by remember { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var localLoading by remember { mutableStateOf(false) }
    var localErrorKey by rememberSaveable { mutableStateOf<DialogMessageKey?>(null) }
    var localErrorThrowable by remember { mutableStateOf<Throwable?>(null) }

    val resolvedLocalError = when {
        localErrorThrowable != null -> com.duyuni.app.util.AuthErrorResolver.resolve(
            localErrorThrowable,
            strings,
            localErrorKey?.resolve(strings) ?: strings.appLockRecoveryFailed
        )
        localErrorKey != null -> localErrorKey!!.resolve(strings)
        else -> null
    }
    val isLoading = externalState?.isLoading ?: localLoading
    val errorMessage = resolvedLocalError ?: externalState?.errorMessage

    LaunchedEffect(externalState?.isCompleted) {
        if (externalState?.isCompleted == true) {
            onResetExternalState?.invoke()
            onSuccess()
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isLoading) onDismiss()
        },
        modifier = Modifier.testTag("app_lock_recovery_dialog"),
        shape = RoundedCornerShape(20.dp),
        icon = {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = strings.appLockRecoveryTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = strings.appLockRecoveryPrompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isGoogleUser) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.appLockRecoveryGooglePrompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    Button(
                        onClick = {
                            if (!isLoading) {
                                localErrorKey = null
                                localErrorThrowable = null
                                if (onSubmitVerifyGoogle != null) {
                                    onSubmitVerifyGoogle()
                                } else {
                                    localLoading = true
                                    scope.launch {
                                        val result = onVerifyGoogle(context)
                                        localLoading = false
                                        if (result.isSuccess) {
                                            onSuccess()
                                        } else {
                                            localErrorKey = DialogMessageKey.APP_LOCK_RECOVERY_FAILED
                                            localErrorThrowable = result.exceptionOrNull()
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("recovery_google_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GoogleLogo(modifier = Modifier.size(20.dp))
                                Text(strings.signInWithGoogle)
                            }
                        }
                    }
                } else {
                    Text(
                        text = strings.appLockRecoveryPasswordPrompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    DuyuniTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            localErrorKey = null
                            localErrorThrowable = null
                            if (externalState?.errorMessage != null) onResetExternalState?.invoke()
                        },
                        label = { Text(strings.passwordLabel) },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (password.isNotBlank() && !isLoading) {
                                    localErrorKey = null
                                    localErrorThrowable = null
                                    if (onSubmitVerifyPassword != null) {
                                        onSubmitVerifyPassword(password)
                                    } else {
                                        localLoading = true
                                        scope.launch {
                                            val result = onVerifyPassword(password)
                                            localLoading = false
                                            if (result.isSuccess) {
                                                onSuccess()
                                            } else {
                                                localErrorKey = DialogMessageKey.APP_LOCK_RECOVERY_FAILED
                                                localErrorThrowable = result.exceptionOrNull()
                                            }
                                        }
                                    }
                                }
                            }
                        ),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (passwordVisible) strings.hidePassword else strings.showPassword
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recovery_password_input")
                    )

                    Button(
                        onClick = {
                            if (password.isNotBlank() && !isLoading) {
                                localErrorKey = null
                                localErrorThrowable = null
                                if (onSubmitVerifyPassword != null) {
                                    onSubmitVerifyPassword(password)
                                } else {
                                    localLoading = true
                                    scope.launch {
                                        val result = onVerifyPassword(password)
                                        localLoading = false
                                        if (result.isSuccess) {
                                            onSuccess()
                                        } else {
                                            localErrorKey = DialogMessageKey.APP_LOCK_RECOVERY_FAILED
                                            localErrorThrowable = result.exceptionOrNull()
                                        }
                                    }
                                }
                            }
                        },
                        enabled = password.isNotBlank() && !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("recovery_verify_password_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(strings.appLockVerifyIdentity)
                        }
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("recovery_error_text")
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isLoading,
                modifier = Modifier.testTag("recovery_cancel_button")
            ) {
                Text(strings.cancel)
            }
        }
    )
}
