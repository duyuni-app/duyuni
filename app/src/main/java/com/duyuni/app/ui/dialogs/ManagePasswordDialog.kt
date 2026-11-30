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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.duyuni.app.util.LocalStrings
import kotlinx.coroutines.launch

@Composable
fun ManagePasswordDialog(
    hasPasswordProvider: Boolean,
    onDismiss: () -> Unit,
    onChangePassword: suspend (String, String) -> Result<Unit>,
    onCreatePassword: suspend (String, Context) -> Result<Unit>
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    var currentPasswordVisible by remember { mutableStateOf(false) }
    var newPasswordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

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
                            errorMessage = null
                        },
                        label = { Text(strings.passwordCurrentLabel) },
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null)
                        },
                        trailingIcon = {
                            IconButton(onClick = { currentPasswordVisible = !currentPasswordVisible }) {
                                Icon(
                                    imageVector = if (currentPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = null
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
                        errorMessage = null
                    },
                    label = { Text(strings.passwordNewLabel) },
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null)
                    },
                    trailingIcon = {
                        IconButton(onClick = { newPasswordVisible = !newPasswordVisible }) {
                            Icon(
                                imageVector = if (newPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null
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
                        errorMessage = null
                    },
                    label = { Text(strings.passwordConfirmLabel) },
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null)
                    },
                    trailingIcon = {
                        IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                            Icon(
                                imageVector = if (confirmPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null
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
                                    setLoading = { isLoading = it },
                                    setError = { errorMessage = it },
                                    onDismiss = onDismiss,
                                    scope = scope,
                                    strings = strings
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
                        setLoading = { isLoading = it },
                        setError = { errorMessage = it },
                        onDismiss = onDismiss,
                        scope = scope,
                        strings = strings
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
    setLoading: (Boolean) -> Unit,
    setError: (String) -> Unit,
    onDismiss: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    strings: AppStrings
) {
    if (hasPasswordProvider && currentPassword.isBlank()) {
        setError(strings.errorPasswordRequired)
        return
    }
    if (newPassword.length < 6) {
        setError(strings.errorPasswordTooShort)
        return
    }
    if (newPassword != confirmPassword) {
        setError(strings.errorPasswordMismatch)
        return
    }

    setLoading(true)
    setError("")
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
            val ex = result.exceptionOrNull()
            val msg = when {
                ex?.message?.contains("invalid-credential", ignoreCase = true) == true ||
                ex?.message?.contains("wrong-password", ignoreCase = true) == true ->
                    strings.errorWrongPassword
                ex?.message?.contains("weak-password", ignoreCase = true) == true ->
                    strings.errorWeakPassword
                ex?.message?.contains("cancel", ignoreCase = true) == true ->
                    strings.errorOperationCancelled
                else -> ex?.localizedMessage ?: strings.errorGenericPassword
            }
            setError(msg)
        }
    }
}
