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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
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
import androidx.compose.ui.unit.dp
import com.duyuni.app.util.AppStrings
import com.duyuni.app.util.DialogMessageKey
import com.duyuni.app.util.LocalStrings
import kotlinx.coroutines.launch

@Composable
fun ManagePasswordDialog(
    hasPasswordProvider: Boolean,
    onDismiss: () -> Unit,
    onChangePassword: suspend (String, String) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    onCreatePassword: suspend (String, Context) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    externalState: MainViewModel.AccountMutationState? = null,
    onSubmitChangePassword: ((String, String) -> Unit)? = null,
    onSubmitCreatePassword: ((String) -> Unit)? = null,
    onResetExternalState: (() -> Unit)? = null
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    var currentPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var newPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var confirmPasswordVisible by rememberSaveable { mutableStateOf(false) }

    var localLoading by remember { mutableStateOf(false) }
    var localErrorKey by rememberSaveable { mutableStateOf<DialogMessageKey?>(null) }
    var localErrorThrowable by remember { mutableStateOf<Throwable?>(null) }

    val resolvedLocalError = when {
        localErrorThrowable != null -> com.duyuni.app.util.AuthErrorResolver.resolve(
            localErrorThrowable,
            strings,
            localErrorKey?.resolve(strings) ?: strings.errorGenericPassword
        )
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

    val dialogTitle = if (hasPasswordProvider) strings.passwordManageTitleChange else strings.passwordManageTitleCreate

    AlertDialog(
        onDismissRequest = {
            if (!isLoading) onDismiss()
        },
        properties = androidx.compose.ui.window.DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier
            .testTag("manage_password_dialog")
            .imePadding(),
        shape = RoundedCornerShape(16.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (hasPasswordProvider) Icons.Default.LockReset else Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = dialogTitle,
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!hasPasswordProvider) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.passwordCreateExplainer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    Text(
                        text = strings.passwordChangePrompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Current Password (only if user already has a password)
                if (hasPasswordProvider) {
                    DuyuniTextField(
                        value = currentPassword,
                        onValueChange = {
                            currentPassword = it
                            localErrorKey = null
                            localErrorThrowable = null
                            if (externalState?.errorMessage != null) onResetExternalState?.invoke()
                        },
                        label = { Text(strings.passwordCurrentLabel) },
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null)
                        },
                        trailingIcon = {
                            IconButton(onClick = { currentPasswordVisible = !currentPasswordVisible }) {
                                Icon(
                                    imageVector = if (currentPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (currentPasswordVisible) strings.hidePassword else strings.showPassword
                                )
                            }
                        },
                        visualTransformation = if (currentPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next
                        ),
                        singleLine = true,
                        enabled = !isLoading,
                        isError = errorMessage != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manage_password_current_input")
                    )
                }

                // New Password
                DuyuniTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        localErrorKey = null
                        localErrorThrowable = null
                        if (externalState?.errorMessage != null) onResetExternalState?.invoke()
                    },
                    label = { Text(strings.passwordNewLabel) },
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null)
                    },
                    trailingIcon = {
                        IconButton(onClick = { newPasswordVisible = !newPasswordVisible }) {
                            Icon(
                                imageVector = if (newPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (newPasswordVisible) strings.hidePassword else strings.showPassword
                            )
                        }
                    },
                    visualTransformation = if (newPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    ),
                    singleLine = true,
                    enabled = !isLoading,
                    isError = errorMessage != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manage_password_new_input")
                )

                // Confirm New Password
                DuyuniTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        localErrorKey = null
                        localErrorThrowable = null
                        if (externalState?.errorMessage != null) onResetExternalState?.invoke()
                    },
                    label = { Text(strings.passwordConfirmLabel) },
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null)
                    },
                    trailingIcon = {
                        IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                            Icon(
                                imageVector = if (confirmPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (confirmPasswordVisible) strings.hidePassword else strings.showPassword
                            )
                        }
                    },
                    visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (!isLoading) {
                                submitPassword(
                                    hasPasswordProvider = hasPasswordProvider,
                                    currentPassword = currentPassword,
                                    newPassword = newPassword,
                                    confirmPassword = confirmPassword,
                                    context = context,
                                    onChangePassword = onChangePassword,
                                    onCreatePassword = onCreatePassword,
                                    onSubmitChangePassword = onSubmitChangePassword,
                                    onSubmitCreatePassword = onSubmitCreatePassword,
                                    setLoading = { localLoading = it },
                                    setError = { key, err ->
                                        localErrorKey = key
                                        localErrorThrowable = err
                                    },
                                    onDismiss = onDismiss,
                                    scope = scope
                                )
                            }
                        }
                    ),
                    singleLine = true,
                    enabled = !isLoading,
                    isError = errorMessage != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manage_password_confirm_input")
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    submitPassword(
                        hasPasswordProvider = hasPasswordProvider,
                        currentPassword = currentPassword,
                        newPassword = newPassword,
                        confirmPassword = confirmPassword,
                        context = context,
                        onChangePassword = onChangePassword,
                        onCreatePassword = onCreatePassword,
                        onSubmitChangePassword = onSubmitChangePassword,
                        onSubmitCreatePassword = onSubmitCreatePassword,
                        setLoading = { localLoading = it },
                        setError = { key, err ->
                            localErrorKey = key
                            localErrorThrowable = err
                        },
                        onDismiss = onDismiss,
                        scope = scope
                    )
                },
                enabled = !isLoading,
                modifier = Modifier.testTag("manage_password_submit_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(if (hasPasswordProvider) strings.passwordSave else strings.passwordCreate)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isLoading,
                modifier = Modifier.testTag("manage_password_cancel_button")
            ) {
                Text(strings.cancel)
            }
        }
    )
}

private fun submitPassword(
    hasPasswordProvider: Boolean,
    currentPassword: String,
    newPassword: String,
    confirmPassword: String,
    context: Context,
    onChangePassword: suspend (String, String) -> Result<Unit>,
    onCreatePassword: suspend (String, Context) -> Result<Unit>,
    onSubmitChangePassword: ((String, String) -> Unit)?,
    onSubmitCreatePassword: ((String) -> Unit)?,
    setLoading: (Boolean) -> Unit,
    setError: (DialogMessageKey?, Throwable?) -> Unit,
    onDismiss: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope
) {
    if (hasPasswordProvider && currentPassword.isBlank()) {
        setError(DialogMessageKey.PASSWORD_REQUIRED, null)
        return
    }
    if (newPassword.length < 6) {
        setError(DialogMessageKey.PASSWORD_TOO_SHORT, null)
        return
    }
    if (newPassword != confirmPassword) {
        setError(DialogMessageKey.PASSWORD_MISMATCH, null)
        return
    }

    setError(null, null)
    if (hasPasswordProvider && onSubmitChangePassword != null) {
        onSubmitChangePassword(currentPassword, newPassword)
        return
    }
    if (!hasPasswordProvider && onSubmitCreatePassword != null) {
        onSubmitCreatePassword(newPassword)
        return
    }

    setLoading(true)
    scope.launch {
        val result = if (hasPasswordProvider) {
            onChangePassword(currentPassword, newPassword)
        } else {
            onCreatePassword(newPassword, context)
        }
        setLoading(false)
        if (result.isSuccess) {
            onDismiss()
        } else {
            setError(DialogMessageKey.GENERIC_PASSWORD, result.exceptionOrNull())
        }
    }
}
