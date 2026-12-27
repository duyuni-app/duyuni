package com.duyuni.app.ui.dialogs

import android.content.Context
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.duyuni.app.util.DialogMessageKey
import com.duyuni.app.util.LocalStrings
import kotlinx.coroutines.launch

/**
 * Strong confirmation and re-authentication dialog for permanent account deletion.
 * Securely asks for password (for email/password users) or triggers Google re-auth (for Google users).
 * Never stores or retains passwords.
 */
@Composable
fun DeleteAccountDialog(
    isGoogleUser: Boolean,
    onDismiss: () -> Unit,
    onDeleteWithPassword: suspend (String) -> Result<Unit> = { Result.success(Unit) },
    onDeleteWithGoogle: suspend (Context) -> Result<Unit> = { Result.success(Unit) },
    externalState: MainViewModel.AccountMutationState? = null,
    onSubmitDeleteWithPassword: ((String) -> Unit)? = null,
    onSubmitDeleteWithGoogle: (() -> Unit)? = null,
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
        localErrorThrowable != null -> {
            val ex = localErrorThrowable
            if (isGoogleUser && ex != null && (ex is androidx.credentials.exceptions.GetCredentialCancellationException || ex.javaClass.simpleName.contains("Cancel", ignoreCase = true) || ex.message?.contains("cancel", ignoreCase = true) == true)) {
                strings.errorGoogleSignInCancelled
            } else {
                com.duyuni.app.util.AuthErrorResolver.resolve(
                    ex,
                    strings,
                    localErrorKey?.resolve(strings) ?: if (isGoogleUser) strings.errorGoogleSignInFailed else strings.errorGenericDelete
                )
            }
        }
        localErrorKey != null -> localErrorKey!!.resolve(strings)
        else -> null
    }
    val isLoading = externalState?.isLoading ?: localLoading
    val errorMessage = resolvedLocalError ?: externalState?.errorMessage

    LaunchedEffect(externalState?.isCompleted) {
        if (externalState?.isCompleted == true) {
            onResetExternalState?.invoke()
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isLoading) onDismiss()
        },
        properties = androidx.compose.ui.window.DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier
            .testTag("delete_account_dialog")
            .imePadding(),
        shape = RoundedCornerShape(20.dp),
        icon = {
            Icon(
                imageVector = Icons.Default.DeleteForever,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(40.dp)
            )
        },
        title = {
            Text(
                text = strings.deleteAccountTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.deleteAccountWarning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start
                )

                if (isGoogleUser) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = strings.deleteAccountGoogleReauthHeader,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Text(
                        text = strings.deleteAccountGoogleReauthInstructions,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = strings.deleteAccountPasswordReauthInstructions,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    DuyuniTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            localErrorKey = null
                            localErrorThrowable = null
                            if (externalState?.errorMessage != null) {
                                onResetExternalState?.invoke()
                            }
                        },
                        label = { Text(strings.passwordLabel) },
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null)
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (passwordVisible) strings.hidePassword else strings.showPassword
                                )
                            }
                        },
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
                                    if (onSubmitDeleteWithPassword != null) {
                                        onSubmitDeleteWithPassword(password)
                                    } else {
                                        localLoading = true
                                        scope.launch {
                                            val result = onDeleteWithPassword(password)
                                            localLoading = false
                                            if (result.isFailure) {
                                                localErrorKey = DialogMessageKey.GENERIC_DELETE
                                                localErrorThrowable = result.exceptionOrNull()
                                            } else {
                                                onDismiss()
                                            }
                                        }
                                    }
                                }
                            }
                        ),
                        singleLine = true,
                        enabled = !isLoading,
                        isError = errorMessage != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_account_password_input")
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (isLoading) return@Button
                        localErrorKey = null
                        localErrorThrowable = null
                        if (isGoogleUser && onSubmitDeleteWithGoogle != null) {
                            onSubmitDeleteWithGoogle()
                            return@Button
                        }
                        if (!isGoogleUser && onSubmitDeleteWithPassword != null) {
                            if (password.isBlank()) {
                                localErrorKey = DialogMessageKey.PASSWORD_REQUIRED
                                return@Button
                            }
                            onSubmitDeleteWithPassword(password)
                            return@Button
                        }
                        localLoading = true
                        scope.launch {
                            val result = if (isGoogleUser) {
                                onDeleteWithGoogle(context)
                            } else {
                                if (password.isBlank()) {
                                    localLoading = false
                                    localErrorKey = DialogMessageKey.PASSWORD_REQUIRED
                                    return@launch
                                }
                                onDeleteWithPassword(password)
                            }
                            localLoading = false
                            if (result.isFailure) {
                                val ex = result.exceptionOrNull()
                                localErrorKey = if (isGoogleUser) {
                                    if (ex != null && (ex is androidx.credentials.exceptions.GetCredentialCancellationException || ex.javaClass.simpleName.contains("Cancel", ignoreCase = true) || ex.message?.contains("cancel", ignoreCase = true) == true)) {
                                        DialogMessageKey.GOOGLE_SIGN_IN_CANCELLED
                                    } else {
                                        DialogMessageKey.GOOGLE_SIGN_IN_FAILED
                                    }
                                } else {
                                    DialogMessageKey.GENERIC_DELETE
                                }
                                localErrorThrowable = ex
                            } else {
                                onDismiss()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_delete_account_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onError,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = if (isGoogleUser) strings.deleteAccountGoogleReauthHeader else strings.deleteAccountConfirmGoogle,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cancel_delete_account_button")
                ) {
                    Text(
                        text = strings.cancel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        dismissButton = null
    )
}
