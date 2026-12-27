package com.duyuni.app.ui.dialogs

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.duyuni.app.ui.components.DuyuniTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import com.duyuni.app.BuildConfig
import com.duyuni.app.data.EmailUpdateResult
import com.duyuni.app.data.SyncMessage
import com.duyuni.app.data.SyncState
import com.duyuni.app.data.SyncStatus
import com.duyuni.app.data.UpdateStatus
import com.duyuni.app.data.UserSession
import com.duyuni.app.ui.MainViewModel
import com.duyuni.app.util.AppFontSize
import com.duyuni.app.util.AppFontSizeManager
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.Formatters
import com.duyuni.app.util.LocalStrings

@Composable
fun SettingsDialog(
    session: UserSession,
    syncState: SyncState,
    currentLanguage: String,
    onLanguageSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenAuth: () -> Unit,
    onSignOut: () -> Unit,
    onUpdateDisplayName: (String) -> Unit = {},
    isGoogleUser: Boolean = false,
    hasPasswordProvider: Boolean = false,
    pendingEmail: String? = null,
    onCheckPendingVerification: (suspend () -> Result<Boolean>)? = null,
    onCancelPendingVerification: (() -> Unit)? = null,
    onUpdateEmailWithPassword: suspend (String, String) -> Result<EmailUpdateResult> = { _, _ -> Result.success(EmailUpdateResult("", false)) },
    onUpdateEmailWithGoogle: suspend (String, Context) -> Result<EmailUpdateResult> = { _, _ -> Result.success(EmailUpdateResult("", false)) },
    onChangePassword: suspend (String, String) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    onCreatePassword: suspend (String, Context) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    onReplaceGoogleAccount: suspend (String, Context) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    onDeleteWithPassword: suspend (String) -> Result<Unit> = { Result.success(Unit) },
    onDeleteWithGoogle: suspend (Context) -> Result<Unit> = { Result.success(Unit) },
    isPendingUnifiedAccountChange: Boolean = false,
    onStartUnifiedAccountChange: suspend (String, String, Context) -> Result<EmailUpdateResult> = { _, _, _ -> Result.success(EmailUpdateResult("", false)) },
    onCompleteUnifiedGoogleReplacement: suspend (Context) -> Result<Unit> = { Result.success(Unit) },
    updateState: UpdateStatus = UpdateStatus.Idle,
    onCheckUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    appLockEnabled: Boolean = false,
    onSetAppLockPin: (String) -> Unit = {},
    onVerifyAppLockPin: suspend (String) -> Boolean = { false },
    onDisableAppLock: () -> Unit = {},
    changeEmailState: MainViewModel.AccountMutationState? = null,
    onSubmitUpdateEmailWithPassword: ((String, String) -> Unit)? = null,
    onSubmitUpdateEmailWithGoogle: ((String) -> Unit)? = null,
    onSubmitStartUnifiedAccountChange: ((String, String) -> Unit)? = null,
    onSubmitCheckPendingVerification: (() -> Unit)? = null,
    onResetChangeEmailState: (() -> Unit)? = null,
    managePasswordState: MainViewModel.AccountMutationState? = null,
    onSubmitChangePassword: ((String, String) -> Unit)? = null,
    onSubmitCreatePassword: ((String) -> Unit)? = null,
    onResetManagePasswordState: (() -> Unit)? = null,
    deleteAccountState: MainViewModel.AccountMutationState? = null,
    onSubmitDeleteWithPassword: ((String) -> Unit)? = null,
    onSubmitDeleteWithGoogle: (() -> Unit)? = null,
    onResetDeleteAccountState: (() -> Unit)? = null
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val currentFontSize by AppFontSizeManager.fontSize.collectAsState()
    val scope = rememberCoroutineScope()
    var showEditNameDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteAccountDialog by rememberSaveable { mutableStateOf(false) }
    var showChangeEmailDialog by rememberSaveable { mutableStateOf(false) }
    var showManagePasswordDialog by rememberSaveable { mutableStateOf(false) }
    var showPinSetup by rememberSaveable { mutableStateOf(false) }
    var showVerifyForDisable by rememberSaveable { mutableStateOf(false) }
    var showVerifyForChange by rememberSaveable { mutableStateOf(false) }
    var showSignOutConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var editedName by rememberSaveable(session.displayName) { mutableStateOf(session.displayName ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = strings.settingsTitle,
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. LANGUAGE SELECTOR SECTION
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.languageSectionTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val languages = listOf(
                            Triple(AppLanguageManager.LANG_ARABIC, strings.langArabicOption, "lang_ar"),
                            Triple(AppLanguageManager.LANG_ENGLISH, strings.langEnglishOption, "lang_en"),
                            Triple(AppLanguageManager.LANG_FRENCH, strings.langFrenchOption, "lang_fr")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            languages.forEach { (code, label, tag) ->
                                val isSelected = (currentLanguage == code)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onLanguageSelected(code) }
                                        .testTag(tag)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. FONT SIZE SECTION ("حجم الخط")
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.TextFields,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.fontSizeSectionTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val fontSizes = listOf(
                            Pair(AppFontSize.SMALL, strings.fontSizeSmall),
                            Pair(AppFontSize.MEDIUM, strings.fontSizeMedium),
                            Pair(AppFontSize.LARGE, strings.fontSizeLarge)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            fontSizes.forEach { (sizeOption, label) ->
                                val isSelected = currentFontSize == sizeOption
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { AppFontSizeManager.setFontSize(context, sizeOption) }
                                        .testTag("font_size_${sizeOption.key}"),
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. USER PROFILE CARD OR GUEST CARD
                if (session.userId == "guest") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AccountCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = strings.guestModeTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = strings.guestModeSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenAuth()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("guest_settings_sign_in_button"),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(strings.guestSignInOrCreate)
                            }
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (!session.photoUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = session.photoUrl,
                                        contentDescription = session.displayName ?: "Profile photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val effectiveName = if (session.userId == "guest") {
                                        strings.guestModeTitle
                                    } else {
                                        session.displayName?.takeIf { it.isNotBlank() }
                                            ?: session.email?.substringBefore('@')
                                            ?: strings.privateAccount
                                    }
                                    Text(
                                        text = effectiveName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (!session.email.isNullOrBlank()) {
                                        Text(
                                            text = session.email,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        editedName = session.displayName ?: session.email?.substringBefore('@') ?: ""
                                        showEditNameDialog = true
                                    },
                                    modifier = Modifier.testTag("edit_display_name_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = strings.editDisplayName,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Email Management Row
                            val isUnified = isGoogleUser && hasPasswordProvider
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showChangeEmailDialog = true }
                                    .testTag(if (isUnified) "settings_replace_google_row" else "settings_email_row")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isUnified) {
                                        com.duyuni.app.ui.components.GoogleLogo(modifier = Modifier.size(20.dp))
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Email,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isUnified) strings.settingsEmailRowGoogleLinkedTitle else strings.settingsEmailRowTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = session.email ?: strings.emailNotSet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!pendingEmail.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Surface(
                                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Email,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(12.dp),
                                                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = String.format(strings.emailPendingBadge, pendingEmail),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = if (isUnified) strings.settingsEmailRowGoogleLinkedTitle else strings.changeEmailEditContentDescription,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Password Management Row
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showManagePasswordDialog = true }
                                    .testTag("settings_password_row")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.settingsPasswordRowTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (hasPasswordProvider) strings.settingsPasswordRowSubtitleChange else strings.settingsPasswordRowSubtitleCreate,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = if (hasPasswordProvider) strings.changePasswordEditContentDescription else strings.createPasswordEditContentDescription,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedButton(
                                onClick = { showSignOutConfirmDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_sign_out_button")
                            ) {
                                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.signOut)
                            }
                        }
                    }
                }

                // 5. CLOUD SYNC SECTION
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    tonalElevation = 1.dp
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (session.userId == "guest")
                                        Icons.Default.CloudSync
                                    else if (syncState.status == SyncStatus.SYNCED)
                                        Icons.Default.CloudDone
                                    else
                                        Icons.Default.CloudSync,
                                    contentDescription = null,
                                    tint = if (session.userId == "guest") MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = strings.synchronizationTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val syncMessage = if (session.userId == "guest") {
                                        strings.guestSyncUnavailableShort
                                    } else if (syncState.message is SyncMessage.Error) {
                                        strings.syncStatusError
                                    } else {
                                        syncState.resolveMessage(strings)
                                    }
                                    Text(
                                        text = syncMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (session.userId != "guest") {
                                TextButton(
                                    onClick = onSyncNow,
                                    modifier = Modifier.testTag("manual_sync_button")
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.syncNow)
                                }
                            }
                        }

                        if (session.userId != "guest" && syncState.lastSyncTime != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = String.format(strings.lastSynced, Formatters.formatDate(syncState.lastSyncTime, currentLanguage)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }

                // 5.4 APP LOCK SECTION
                if (session.userId != "guest" && !session.isLocalOnly) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_app_lock_card"),
                        tonalElevation = 1.dp
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.appLockSectionTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = strings.appLockEnableLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = strings.appLockEnableSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = appLockEnabled,
                                    onCheckedChange = { isOn ->
                                        if (isOn) {
                                            showPinSetup = true
                                        } else {
                                            showVerifyForDisable = true
                                        }
                                    },
                                    modifier = Modifier.testTag("settings_app_lock_toggle")
                                )
                            }

                            if (appLockEnabled) {
                                Spacer(modifier = Modifier.height(4.dp))
                                TextButton(
                                    onClick = { showVerifyForChange = true },
                                    modifier = Modifier.testTag("settings_change_pin_button")
                                ) {
                                    Text(strings.appLockChangePin)
                                }
                            }
                        }
                    }
                }

                // 5.5 ABOUT / UPDATE SECTION
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_about_card"),
                    tonalElevation = 1.dp
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.aboutSectionTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Row 1 — Version line
                        Text(
                            text = String.format(strings.currentVersionLabel, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Row 2 — Status line
                        when (updateState) {
                            is UpdateStatus.Idle -> { /* Nothing shown */ }
                            is UpdateStatus.Checking -> {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strings.checkingForUpdates,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("settings_update_status_text")
                                )
                            }
                            is UpdateStatus.UpToDate -> {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strings.appUpToDate,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("settings_update_status_text")
                                )
                            }
                            is UpdateStatus.Available -> {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = String.format(strings.updateAvailable, updateState.info.versionName),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.testTag("settings_update_status_text")
                                )
                            }
                            is UpdateStatus.Downloading -> {
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { updateState.progressPercent / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_update_progress")
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = String.format(strings.downloadingUpdate, updateState.progressPercent),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("settings_update_status_text")
                                )
                            }
                            is UpdateStatus.Downloaded -> {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strings.installUpdate,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.testTag("settings_update_status_text")
                                )
                            }
                            is UpdateStatus.Error -> {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strings.updateError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("settings_update_status_text")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Row 3 — Action button
                        val buttonText = when (updateState) {
                            is UpdateStatus.Checking -> strings.checkingForUpdates
                            is UpdateStatus.Available -> strings.updateNow
                            is UpdateStatus.Downloading -> String.format(strings.downloadingUpdate, updateState.progressPercent)
                            is UpdateStatus.Downloaded -> strings.installUpdate
                            else -> strings.checkForUpdates
                        }

                        val isButtonEnabled = when (updateState) {
                            is UpdateStatus.Checking -> false
                            is UpdateStatus.Downloading -> false
                            else -> true
                        }

                        val onButtonClick = when (updateState) {
                            is UpdateStatus.Available -> onInstallUpdate
                            is UpdateStatus.Downloaded -> onInstallUpdate
                            else -> onCheckUpdate
                        }

                        Button(
                            onClick = onButtonClick,
                            enabled = isButtonEnabled,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_check_update_button")
                        ) {
                            Text(text = buttonText)
                        }
                    }
                }

                // 6. DELETE ACCOUNT SECTION (AT THE BOTTOM OF SETTINGS)
                if (session.userId != "guest") {
                    OutlinedButton(
                        onClick = { showDeleteAccountDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_delete_account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.deleteAccountButton,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("settings_done_button")
            ) {
                Text(strings.done)
            }
        }
    )

    if (showDeleteAccountDialog) {
        DeleteAccountDialog(
            isGoogleUser = isGoogleUser,
            onDismiss = {
                showDeleteAccountDialog = false
                onResetDeleteAccountState?.invoke()
            },
            onDeleteWithPassword = { pass ->
                val res = onDeleteWithPassword(pass)
                if (res.isSuccess) {
                    showDeleteAccountDialog = false
                    onDismiss()
                }
                res
            },
            onDeleteWithGoogle = { ctx ->
                val res = onDeleteWithGoogle(ctx)
                if (res.isSuccess) {
                    showDeleteAccountDialog = false
                    onDismiss()
                }
                res
            },
            externalState = deleteAccountState,
            onSubmitDeleteWithPassword = onSubmitDeleteWithPassword,
            onSubmitDeleteWithGoogle = onSubmitDeleteWithGoogle,
            onResetExternalState = onResetDeleteAccountState
        )
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = strings.editDisplayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    DuyuniTextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        label = { Text(strings.displayNameLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_display_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editedName.isNotBlank()) {
                            onUpdateDisplayName(editedName.trim())
                            showEditNameDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_display_name_button")
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditNameDialog = false },
                    modifier = Modifier.testTag("cancel_display_name_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showChangeEmailDialog) {
        ChangeEmailDialog(
            currentEmail = session.email ?: "",
            hasPasswordProvider = hasPasswordProvider,
            isGoogleUser = isGoogleUser,
            pendingEmail = pendingEmail,
            isPendingUnifiedAccountChange = isPendingUnifiedAccountChange,
            onCheckPendingVerification = onCheckPendingVerification,
            onCancelPendingVerification = onCancelPendingVerification,
            onDismiss = {
                showChangeEmailDialog = false
                onResetChangeEmailState?.invoke()
            },
            onUpdateEmailWithPassword = onUpdateEmailWithPassword,
            onUpdateEmailWithGoogle = onUpdateEmailWithGoogle,
            onStartUnifiedAccountChange = onStartUnifiedAccountChange,
            onCompleteUnifiedGoogleReplacement = onCompleteUnifiedGoogleReplacement,
            externalState = changeEmailState,
            onSubmitUpdateEmailWithPassword = onSubmitUpdateEmailWithPassword,
            onSubmitUpdateEmailWithGoogle = onSubmitUpdateEmailWithGoogle,
            onSubmitStartUnifiedAccountChange = onSubmitStartUnifiedAccountChange,
            onSubmitCheckPendingVerification = onSubmitCheckPendingVerification,
            onResetExternalState = onResetChangeEmailState
        )
    }

    if (showManagePasswordDialog) {
        ManagePasswordDialog(
            hasPasswordProvider = hasPasswordProvider,
            onDismiss = {
                showManagePasswordDialog = false
                onResetManagePasswordState?.invoke()
            },
            onChangePassword = onChangePassword,
            onCreatePassword = onCreatePassword,
            externalState = managePasswordState,
            onSubmitChangePassword = onSubmitChangePassword,
            onSubmitCreatePassword = onSubmitCreatePassword,
            onResetExternalState = onResetManagePasswordState
        )
    }

    if (showPinSetup) {
        AppLockSetPinDialog(
            onDismiss = { showPinSetup = false },
            onPinSet = { pin ->
                onSetAppLockPin(pin)
                showPinSetup = false
            }
        )
    }

    if (showVerifyForDisable) {
        AppLockVerifyPinDialog(
            title = strings.appLockSectionTitle,
            subtitle = strings.appLockVerifyCurrentPin,
            verify = onVerifyAppLockPin,
            onDismiss = { showVerifyForDisable = false },
            onVerified = {
                onDisableAppLock()
                showVerifyForDisable = false
            }
        )
    }

    if (showVerifyForChange) {
        AppLockVerifyPinDialog(
            title = strings.appLockSectionTitle,
            subtitle = strings.appLockVerifyCurrentPin,
            verify = onVerifyAppLockPin,
            onDismiss = { showVerifyForChange = false },
            onVerified = {
                showVerifyForChange = false
                showPinSetup = true
            }
        )
    }

    if (showSignOutConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirmDialog = false },
            modifier = Modifier.testTag("sign_out_confirm_dialog"),
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = strings.signOutConfirmTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = strings.signOutConfirmMessage,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirmDialog = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("sign_out_confirm_button")
                ) {
                    Text(strings.signOut)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutConfirmDialog = false },
                    modifier = Modifier.testTag("sign_out_cancel_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
