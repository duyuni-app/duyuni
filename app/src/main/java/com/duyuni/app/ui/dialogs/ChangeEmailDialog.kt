package com.duyuni.app.ui.dialogs

import android.content.Context
import android.util.Patterns
import android.widget.Toast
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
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
import com.duyuni.app.data.EmailUpdateResult
import com.duyuni.app.util.AppStrings
import com.duyuni.app.util.LocalStrings
import kotlinx.coroutines.launch

@Composable
fun ChangeEmailDialog(
    currentEmail: String,
    hasPasswordProvider: Boolean,
    pendingEmail: String? = null,
    onCheckPendingVerification: (suspend () -> Result<Boolean>)? = null,
    onCancelPendingVerification: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onUpdateEmailWithPassword: suspend (String, String) -> Result<EmailUpdateResult>,
    onUpdateEmailWithGoogle: suspend (String, Context) -> Result<EmailUpdateResult>,
    isGoogleUser: Boolean = false,
    isPendingUnifiedAccountChange: Boolean = false,
    onStartUnifiedAccountChange: (suspend (String, String, Context) -> Result<EmailUpdateResult>)? = null,
    onCompleteUnifiedGoogleReplacement: (suspend (Context) -> Result<Unit>)? = null
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var newEmail by remember { mutableStateOf("") }
    var currentPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var verificationPendingNotice by remember { mutableStateOf<String?>(null) }

    val isUnified = isGoogleUser && hasPasswordProvider

    if (verificationPendingNotice != null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(16.dp),
            icon = {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = strings.emailVerificationSentTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = verificationPendingNotice ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("change_email_done_button")
                ) {
                    Text(strings.buttonOK)
                }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = {
            if (!isLoading) onDismiss()
        },
        properties = androidx.compose.ui.window.DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier
            .testTag("change_email_dialog")
            .imePadding(),
        shape = RoundedCornerShape(16.dp),
        icon = {
            Icon(
                imageVector = Icons.Default.AlternateEmail,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = if (isUnified) strings.emailChangeUnifiedTitle else strings.emailChangeStandardTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isUnified) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.emailChangeExplainerUnified,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // Current Email Display
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = strings.emailCurrentLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = currentEmail.ifBlank { strings.emailNotSet },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Pending Verification Banner
                if (!pendingEmail.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("pending_verification_banner")
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Email,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.emailChangePendingTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = String.format(strings.emailPendingBadge, pendingEmail),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (onCheckPendingVerification != null) {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                isLoading = true
                                                val res = onCheckPendingVerification()
                                                isLoading = false
                                                if (res.isSuccess && res.getOrNull() == true) {
                                                    onDismiss()
                                                } else {
                                                    errorMessage = strings.emailChangePendingNotConfirmed
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("check_pending_button")
                                    ) {
                                        Text(if (isUnified) strings.emailChangeCheckAndLinkGoogle else strings.emailChangeCheckNow)
                                    }
                                }
                                if (onCancelPendingVerification != null) {
                                    TextButton(
                                        onClick = {
                                            onCancelPendingVerification()
                                        },
                                        modifier = Modifier.testTag("cancel_pending_button")
                                    ) {
                                        Text(strings.emailChangeCancelPending)
                                    }
                                }
                            }
                        }
                    }
                }

                // New Email Input
                DuyuniTextField(
                    value = newEmail,
                    onValueChange = {
                        newEmail = it
                        errorMessage = null
                    },
                    label = { Text(strings.emailNewLabel) },
                    placeholder = { Text("example@mail.com") },
                    leadingIcon = {
                        Icon(Icons.Default.AlternateEmail, contentDescription = null)
                    },
                    singleLine = true,
                    enabled = !isLoading,
                    isError = errorMessage != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = if (hasPasswordProvider) ImeAction.Next else ImeAction.Done
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_email_new_input")
                )

                // Verification flow notice or password input
                if (hasPasswordProvider) {
                    Text(
                        text = strings.emailChangeConfirmPassword,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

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
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = null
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
                                if (!isLoading) {
                                    submitEmailChange(
                                        newEmail = newEmail,
                                        currentEmail = currentEmail,
                                        currentPassword = currentPassword,
                                        hasPasswordProvider = hasPasswordProvider,
                                        context = context,
                                        onUpdateEmailWithPassword = onUpdateEmailWithPassword,
                                        onUpdateEmailWithGoogle = onUpdateEmailWithGoogle,
                                        setLoading = { isLoading = it },
                                        setError = { errorMessage = it },
                                        setVerificationPending = { verificationPendingNotice = it },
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
                            .testTag("change_email_password_input")
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.emailChangeGoogleReauthInstruction,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                // Error message
                if (errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = errorMessage ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("change_email_error_text")
                            )
                        }
                    }
                }

            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isUnified && onStartUnifiedAccountChange != null) {
                        submitUnifiedAccountChange(
                            newEmail = newEmail,
                            currentPassword = currentPassword,
                            context = context,
                            onStartUnifiedAccountChange = onStartUnifiedAccountChange,
                            setLoading = { isLoading = it },
                            setError = { errorMessage = it },
                            setVerificationPending = { verificationPendingNotice = it },
                            scope = scope,
                            strings = strings
                        )
                    } else {
                        submitEmailChange(
                            newEmail = newEmail,
                            currentEmail = currentEmail,
                            currentPassword = currentPassword,
                            hasPasswordProvider = hasPasswordProvider,
                            context = context,
                            onUpdateEmailWithPassword = onUpdateEmailWithPassword,
                            onUpdateEmailWithGoogle = onUpdateEmailWithGoogle,
                            setLoading = { isLoading = it },
                            setError = { errorMessage = it },
                            setVerificationPending = { verificationPendingNotice = it },
                            onDismiss = onDismiss,
                            scope = scope,
                            strings = strings
                        )
                    }
                },
                enabled = !isLoading,
                modifier = Modifier.testTag("change_email_submit_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(if (isUnified) strings.emailChangeConfirmAndChange else strings.emailChangeUpdate)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isLoading,
                modifier = Modifier.testTag("change_email_cancel_button")
            ) {
                Text(strings.cancel)
            }
        }
    )
}

private fun submitEmailChange(
    newEmail: String,
    currentEmail: String,
    currentPassword: String,
    hasPasswordProvider: Boolean,
    context: Context,
    onUpdateEmailWithPassword: suspend (String, String) -> Result<EmailUpdateResult>,
    onUpdateEmailWithGoogle: suspend (String, Context) -> Result<EmailUpdateResult>,
    setLoading: (Boolean) -> Unit,
    setError: (String) -> Unit,
    setVerificationPending: (String) -> Unit,
    onDismiss: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    strings: AppStrings
) {
    val sanitized = com.duyuni.app.data.AuthManager.sanitizeEmail(newEmail)
    if (sanitized.isBlank()) {
        setError(strings.errorEmailRequired)
        return
    }
    if (!Patterns.EMAIL_ADDRESS.matcher(sanitized).matches()) {
        setError(strings.errorEmailInvalid)
        return
    }
    if (hasPasswordProvider && currentPassword.isBlank()) {
        setError(strings.errorPasswordRequired)
        return
    }

    setLoading(true)
    setError("")
    scope.launch {
        val result = if (hasPasswordProvider) {
            onUpdateEmailWithPassword(sanitized, currentPassword)
        } else {
            onUpdateEmailWithGoogle(sanitized, context)
        }
        setLoading(false)
        if (result.isSuccess) {
            val emailRes = result.getOrNull()
            if (emailRes != null && emailRes.isVerificationPending) {
                setVerificationPending(strings.verifyEmailSentSuccess)
            } else {
                onDismiss()
            }
        } else {
            val ex = result.exceptionOrNull()
            val msg = when {
                ex?.message?.contains("collision", ignoreCase = true) == true ||
                ex?.message?.contains("already in use", ignoreCase = true) == true ->
                    strings.errorEmailInUse
                ex?.message?.contains("invalid-credential", ignoreCase = true) == true ||
                ex?.message?.contains("wrong-password", ignoreCase = true) == true ->
                    strings.errorWrongPassword
                ex?.message?.contains("cancel", ignoreCase = true) == true ->
                    strings.errorOperationCancelled
                else -> ex?.localizedMessage ?: strings.errorGenericEmail
            }
            setError(msg)
        }
    }
}

private fun submitUnifiedAccountChange(
    newEmail: String,
    currentPassword: String,
    context: Context,
    onStartUnifiedAccountChange: suspend (String, String, Context) -> Result<EmailUpdateResult>,
    setLoading: (Boolean) -> Unit,
    setError: (String) -> Unit,
    setVerificationPending: (String) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    strings: AppStrings
) {
    val sanitized = com.duyuni.app.data.AuthManager.sanitizeEmail(newEmail)
    if (sanitized.isBlank()) {
        setError(strings.errorEmailRequired)
        return
    }
    if (!Patterns.EMAIL_ADDRESS.matcher(sanitized).matches()) {
        setError(strings.errorEmailInvalid)
        return
    }
    if (currentPassword.isBlank()) {
        setError(strings.errorPasswordRequired)
        return
    }

    setLoading(true)
    setError("")
    scope.launch {
        val result = onStartUnifiedAccountChange(sanitized, currentPassword, context)
        setLoading(false)
        if (result.isSuccess) {
            val emailRes = result.getOrNull()
            if (emailRes != null && emailRes.isVerificationPending) {
                setVerificationPending(strings.successEmailVerifiedSent)
            }
        } else {
            val ex = result.exceptionOrNull()
            val msg = when {
                ex?.message?.contains("collision", ignoreCase = true) == true ||
                ex?.message?.contains("already in use", ignoreCase = true) == true ->
                    strings.errorEmailInUse
                ex?.message?.contains("invalid-credential", ignoreCase = true) == true ||
                ex?.message?.contains("wrong-password", ignoreCase = true) == true ->
                    strings.errorWrongPassword
                ex?.message?.contains("cancel", ignoreCase = true) == true ->
                    strings.errorOperationCancelled
                else -> ex?.localizedMessage ?: strings.errorGenericAccountChange
            }
            setError(msg)
        }
    }
}
