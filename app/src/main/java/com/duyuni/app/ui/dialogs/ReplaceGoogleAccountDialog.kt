package com.duyuni.app.ui.dialogs

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.duyuni.app.ui.MainViewModel
import com.duyuni.app.ui.components.GoogleLogo
import com.duyuni.app.util.DialogMessageKey
import com.duyuni.app.util.LocalStrings
import kotlinx.coroutines.launch

@Composable
fun ReplaceGoogleAccountDialog(
    currentEmail: String,
    onDismiss: () -> Unit,
    onReplaceGoogleAccount: suspend (passwordConfirm: String, activityContext: Context) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    externalState: MainViewModel.AccountMutationState? = null,
    onSubmitReplaceGoogleAccount: ((passwordConfirm: String) -> Unit)? = null,
    onResetExternalState: (() -> Unit)? = null
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var passwordConfirmation by remember { mutableStateOf("") }
    var localLoading by remember { mutableStateOf(false) }
    var localErrorKey by rememberSaveable { mutableStateOf<DialogMessageKey?>(null) }
    var localErrorThrowable by remember { mutableStateOf<Throwable?>(null) }
    var localSuccessKey by rememberSaveable { mutableStateOf<DialogMessageKey?>(null) }

    val resolvedLocalError = when {
        localErrorThrowable != null -> com.duyuni.app.util.AuthErrorResolver.resolve(
            localErrorThrowable,
            strings,
            localErrorKey?.resolve(strings) ?: strings.errorGoogleReplaceFailed
        )
        localErrorKey != null -> localErrorKey!!.resolve(strings)
        else -> null
    }
    val isLoading = externalState?.isLoading ?: localLoading
    val errorMessage = resolvedLocalError ?: externalState?.errorMessage
    val successMessage = externalState?.successMessage ?: localSuccessKey?.resolve(strings)

    AlertDialog(
        onDismissRequest = {
            if (!isLoading) onDismiss()
        },
        properties = androidx.compose.ui.window.DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier
            .testTag("replace_google_dialog")
            .imePadding(),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoogleLogo(modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.replaceGoogleTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.replaceGoogleExplanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = String.format(strings.replaceGoogleEmailWarning, currentEmail),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                DuyuniTextField(
                    value = passwordConfirmation,
                    onValueChange = {
                        passwordConfirmation = it
                        localErrorKey = null
                        localErrorThrowable = null
                        if (externalState?.errorMessage != null) onResetExternalState?.invoke()
                    },
                    label = { Text(strings.replaceGooglePasswordLabel) },
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    singleLine = true,
                    enabled = !isLoading && successMessage == null,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("replace_google_password_input")
                )

                if (errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier
                                .padding(8.dp)
                                .testTag("replace_google_error_text")
                        )
                    }
                }

                if (successMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = successMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(8.dp)
                                .testTag("replace_google_success_text")
                        )
                    }
                }

            }
        },
        confirmButton = {
            if (successMessage != null) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("replace_google_done_button")
                ) {
                    Text(strings.replaceGoogleSuccess)
                }
            } else {
                Button(
                    onClick = {
                        if (passwordConfirmation.isBlank()) {
                            localErrorKey = DialogMessageKey.PASSWORD_REQUIRED
                            localErrorThrowable = null
                            return@Button
                        }
                        localErrorKey = null
                        localErrorThrowable = null
                        if (onSubmitReplaceGoogleAccount != null) {
                            onSubmitReplaceGoogleAccount(passwordConfirmation)
                            return@Button
                        }
                        localLoading = true
                        scope.launch {
                            val result = onReplaceGoogleAccount(passwordConfirmation, context)
                            localLoading = false
                            if (result.isSuccess) {
                                localSuccessKey = DialogMessageKey.SUCCESS_GOOGLE_LINKED
                            } else {
                                localErrorKey = DialogMessageKey.GOOGLE_REPLACE_FAILED
                                localErrorThrowable = result.exceptionOrNull()
                            }
                        }
                    },
                    enabled = !isLoading && passwordConfirmation.isNotBlank(),
                    modifier = Modifier.testTag("confirm_replace_google_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.replaceGoogleInProgress)
                    } else {
                        Text(strings.replaceGoogleContinue)
                    }
                }
            }
        },
        dismissButton = {
            if (successMessage == null) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isLoading,
                    modifier = Modifier.testTag("cancel_replace_google_button")
                ) {
                    Text(strings.cancel)
                }
            }
        }
    )
}
