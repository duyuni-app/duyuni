package com.duyuni.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.duyuni.app.data.AuthState
import com.duyuni.app.model.TransactionType
import com.duyuni.app.ui.MainViewModel
import com.duyuni.app.ui.dialogs.AddEditPersonDialog
import com.duyuni.app.ui.dialogs.AddEditTransactionDialog
import com.duyuni.app.ui.dialogs.AppLockRecoveryDialog
import com.duyuni.app.ui.dialogs.AppLockSetPinDialog
import com.duyuni.app.ui.dialogs.AuthDialog
import com.duyuni.app.ui.dialogs.GuestAccountRequiredDialog
import com.duyuni.app.ui.dialogs.RecordPaymentDialog
import com.duyuni.app.ui.dialogs.SettingsDialog
import com.duyuni.app.ui.screens.AppLockScreen
import com.duyuni.app.ui.screens.ArchivedCustomersScreen
import com.duyuni.app.ui.screens.AuthLoadingScreen
import com.duyuni.app.ui.screens.AuthScreen
import com.duyuni.app.ui.screens.EmailVerificationScreen
import com.duyuni.app.ui.screens.HomeScreen
import com.duyuni.app.ui.screens.PersonDetailScreen
import com.duyuni.app.ui.screens.WelcomeScreen
import com.duyuni.app.ui.theme.DainTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {

    private var notificationTxIdState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (BuildConfig.DEBUG) {
            android.util.Log.d("UnifiedFlowLog", "[MainActivity.onCreate] savedInstanceStateExists=${savedInstanceState != null}")
        }
        notificationTxIdState = extractNotificationTxId(intent)
        com.duyuni.app.util.AppThemeManager.init(this)
        enableEdgeToEdge()
        setContent {
            DainTheme {
                DainApp(
                    pendingTxIdFromIntent = notificationTxIdState,
                    onConsumePendingTxIdIntent = {
                        notificationTxIdState = null
                        intent?.removeExtra(com.duyuni.app.notifications.DebtReminderReceiver.EXTRA_TX_ID)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        notificationTxIdState = extractNotificationTxId(intent)
    }

    companion object {
        internal fun extractNotificationTxId(intent: Intent?): String? {
            return intent
                ?.getStringExtra(com.duyuni.app.notifications.DebtReminderReceiver.EXTRA_TX_ID)
                ?.takeIf { it.isNotBlank() }
        }
    }

    override fun onStart() {
        super.onStart()
        if (BuildConfig.DEBUG) {
            android.util.Log.d("UnifiedFlowLog", "[MainActivity.onStart]")
        }
        val session = (application as DainApplication).authManager.currentSession.value
        val isGuest = session?.userId == "guest" || session?.isLocalOnly == true
        (application as DainApplication).appLockManager.onAppForegrounded(isGuest)
    }

    override fun onResume() {
        super.onResume()
        if (BuildConfig.DEBUG) {
            android.util.Log.d("UnifiedFlowLog", "[MainActivity.onResume]")
        }
    }

    override fun onPause() {
        super.onPause()
        if (BuildConfig.DEBUG) {
            android.util.Log.d("UnifiedFlowLog", "[MainActivity.onPause]")
        }
    }

    override fun onStop() {
        super.onStop()
        if (BuildConfig.DEBUG) {
            android.util.Log.d("UnifiedFlowLog", "[MainActivity.onStop]")
        }
        (application as DainApplication).appLockManager.onAppBackgrounded()
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            val app = application as DainApplication
            if (app.appLockStore.isEnabled()) {
                app.appLockManager.lockNow()
            }
        }
        super.onDestroy()
        if (BuildConfig.DEBUG) {
            android.util.Log.d("UnifiedFlowLog", "[MainActivity.onDestroy] isFinishing=$isFinishing")
        }
    }
}

@Composable
fun DainApp(
    viewModel: MainViewModel = viewModel(),
    pendingTxIdFromIntent: String? = null,
    onConsumePendingTxIdIntent: () -> Unit = {}
) {
    val currentLanguage by viewModel.currentLanguage.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val syncState by viewModel.syncState.collectAsState()
    val summary by viewModel.overallSummary.collectAsState()
    val people by viewModel.peopleWithBalances.collectAsState()
    val archivedPeople by viewModel.archivedPeopleWithBalances.collectAsState()
    val archivedSearchQuery by viewModel.archivedSearchQuery.collectAsState()
    val selectedPersonWithBalance by viewModel.selectedPersonWithBalance.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

    val showAddPerson by viewModel.showAddPersonDialog.collectAsState()
    val editingPerson by viewModel.editingPerson.collectAsState()

    val showAddTransaction by viewModel.showAddTransactionDialog.collectAsState()
    val preselectedPersonId by viewModel.preselectedPersonId.collectAsState()
    val preselectedTxType by viewModel.preselectedTransactionType.collectAsState()
    val editingTx by viewModel.editingTransaction.collectAsState()
    val isSavingTransaction by viewModel.isSavingTransaction.collectAsState()

    val showRecordPayment by viewModel.showRecordPaymentDialog.collectAsState()
    val txForPayment by viewModel.transactionForPayment.collectAsState()
    val isRecordPaymentOverpaid by viewModel.isRecordPaymentOverpaid.collectAsState()
    val isSavingRepayment by viewModel.isSavingRepayment.collectAsState()

    val showAuth by viewModel.showAuthDialog.collectAsState()
    val showSettings by viewModel.showSettingsDialog.collectAsState()
    val showGuestRequired by viewModel.showGuestAccountRequiredDialog.collectAsState()
    val pendingEmail by viewModel.pendingEmail.collectAsState()
    val isPendingUnified by viewModel.isPendingUnifiedAccountChange.collectAsState()
    val showConfirmGoogleLinkDialog by viewModel.showConfirmGoogleLinkDialog.collectAsState()
    val confirmGoogleLinkError by viewModel.confirmGoogleLinkError.collectAsState()
    val isLinkingGoogle by viewModel.isLinkingGoogle.collectAsState()
    val unlinkedGooglePrompt by viewModel.unlinkedGooglePrompt.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val updateDialogInfo by viewModel.updateDialogInfo.collectAsState()

    val isAppLocked by viewModel.isAppLocked.collectAsState()
    val appLockRemainingAttempts by viewModel.appLockRemainingAttempts.collectAsState()
    val appLockLockoutUntil by viewModel.appLockLockoutUntil.collectAsState()
    val showAppLockRecovery by viewModel.showAppLockRecoveryDialog.collectAsState()
    val showAppLockSetPin by viewModel.showAppLockSetPinDialog.collectAsState()
    val appLockEnabled by viewModel.appLockEnabled.collectAsState()
    val pendingNotificationTxId by viewModel.pendingNotificationTxId.collectAsState()

    var hasEnteredApp by rememberSaveable { mutableStateOf(!pendingTxIdFromIntent.isNullOrBlank()) }
    var showUnifiedLoginPrompt by rememberSaveable { mutableStateOf(true) }
    var isArchivedScreenOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pendingTxIdFromIntent) {
        if (!pendingTxIdFromIntent.isNullOrBlank()) {
            hasEnteredApp = true
            viewModel.openTransactionFromNotification(pendingTxIdFromIntent)
            onConsumePendingTxIdIntent()
        }
    }

    LaunchedEffect(pendingNotificationTxId, authState, isAppLocked) {
        val txId = pendingNotificationTxId
        val session = (authState as? AuthState.Authenticated)?.session
        if (!txId.isNullOrBlank() && session != null && !isAppLocked) {
            val navigated = viewModel.resolvePendingNotificationNavigation(txId, session.userId)
            if (navigated) {
                isArchivedScreenOpen = false
            }
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val strings = com.duyuni.app.util.AppStringsProvider.get(currentLanguage)
    val layoutDirection = if (com.duyuni.app.util.AppLanguageManager.isRtl(currentLanguage)) {
        androidx.compose.ui.unit.LayoutDirection.Rtl
    } else {
        androidx.compose.ui.unit.LayoutDirection.Ltr
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentIsPendingUnified by androidx.compose.runtime.rememberUpdatedState(isPendingUnified)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (currentIsPendingUnified || viewModel.isPendingUnifiedAccountChange.value) {
                    showUnifiedLoginPrompt = true
                    coroutineScope.launch {
                        viewModel.checkUnifiedEmailConfirmed()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isPendingUnified, authState) {
        if (isPendingUnified && authState is AuthState.Authenticated) {
            viewModel.checkUnifiedEmailConfirmed()
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides layoutDirection,
        com.duyuni.app.util.LocalStrings provides strings
    ) {
        // Request Notification permission on Android 13+
        val notificationPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { _ -> }

        LaunchedEffect(Unit) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        LaunchedEffect(viewModel) {
            viewModel.snackbarEvent.collectLatest { message ->
                snackbarHostState.showSnackbar(message)
            }
        }

        if (!hasEnteredApp) {
            if (BuildConfig.DEBUG) {
                android.util.Log.d("UnifiedFlowLog", "[DainApp.Render] Showing WelcomeScreen (hasEnteredApp=false)")
            }
            WelcomeScreen(
                onEnterApp = {
                    if (BuildConfig.DEBUG) {
                        android.util.Log.d("UnifiedFlowLog", "[DainApp.WelcomeScreen] onEnterApp clicked")
                    }
                    hasEnteredApp = true
                }
            )
        } else {
            when (val state = authState) {
                is AuthState.Loading -> {
                    if (BuildConfig.DEBUG) {
                        android.util.Log.d("UnifiedFlowLog", "[DainApp.Render] Showing AuthLoadingScreen")
                    }
                    AuthLoadingScreen()
                }
                is AuthState.Unauthenticated -> {
                    val app = LocalContext.current.applicationContext as DainApplication
                    val authManager = app.authManager
                    val fbUser = authManager.getFirebaseCurrentUserForLogging()
                    if (BuildConfig.DEBUG) {
                        val maskedPending = com.duyuni.app.data.AuthManager.maskEmail(authManager.getPendingEmail())
                        val maskedUid = com.duyuni.app.data.AuthManager.maskUid(fbUser?.uid)
                        val maskedEmail = com.duyuni.app.data.AuthManager.maskEmail(fbUser?.email)
                        android.util.Log.d("UnifiedFlowLog", "LOGIN_SCREEN_REASON: AuthState.Unauthenticated (reason=${authManager.lastAuthStateChangeReason}, pendingEmail=$maskedPending, isPendingUnified=${authManager.isPendingUnifiedAccountChange()})")
                        android.util.Log.d("UnifiedFlowLog", "FIREBASE_CURRENT_USER_AT_LOGIN: exists=${fbUser != null}, uid=$maskedUid, email=$maskedEmail, isVerified=${fbUser?.isEmailVerified}")
                        android.util.Log.d("UnifiedFlowLog", "AUTH_STATE_AT_LOGIN: AuthState.Unauthenticated")
                    }

                    val pendingNewEmail = viewModel.getPendingUnifiedEmail() ?: ""
                    if (isPendingUnified && showUnifiedLoginPrompt) {
                        com.duyuni.app.ui.dialogs.UnifiedEmailConfirmedLoginPromptDialog(
                            newEmail = pendingNewEmail,
                            onLoginClick = {
                                showUnifiedLoginPrompt = false
                            }
                        )
                    }

                    AuthScreen(
                        initialEmail = if (isPendingUnified) pendingNewEmail else "",
                        onSignIn = { email, pass, onDone ->
                            viewModel.signIn(email, pass, onDone)
                        },
                        onSignUp = { email, pass, onDone ->
                            viewModel.signUp(email, pass, onDone)
                        },
                        onGoogleSignIn = { context, onDone ->
                            viewModel.signInWithGoogle(context, onDone)
                        },
                        onSkip = {
                            viewModel.skipAuthentication()
                        }
                    )
                }
            is AuthState.NeedsEmailVerification -> {
                EmailVerificationScreen(
                    session = state.session,
                    onCheckVerification = { onDone ->
                        viewModel.checkEmailVerification(onDone)
                    },
                    onResendEmail = { onDone ->
                        viewModel.resendVerificationEmail(onDone)
                    },
                    onSignOut = {
                        viewModel.signOut()
                    }
                )
            }
            is AuthState.Authenticated -> {
                val session = state.session
                if (isAppLocked) {
                    BackHandler {
                        // Prevent back navigation from bypassing the lock screen
                    }
                    AppLockScreen(
                        onPinEntered = { pin ->
                            viewModel.verifyAppLockPin(pin)
                        },
                        onResetViaAccount = {
                            viewModel.showAppLockRecoveryDialog.value = true
                        },
                        remainingAttempts = appLockRemainingAttempts,
                        lockoutUntilMillis = appLockLockoutUntil
                    )
                } else {
                    Scaffold(
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
                    ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (isPendingUnified) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.9f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .testTag("pending_unified_account_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.bannerUnifiedAccountTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                        Text(
                                            text = if (viewModel.isUnifiedEmailVerified())
                                                strings.bannerEmailVerifiedMessage
                                            else
                                                strings.bannerEmailUnverifiedMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    TextButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                if (viewModel.isUnifiedEmailVerified()) {
                                                    viewModel.openConfirmGoogleLinkDialog()
                                                } else {
                                                    val confirmed = viewModel.checkUnifiedEmailConfirmed()
                                                    if (!confirmed) {
                                                        snackbarHostState.showSnackbar(strings.bannerOpenVerificationFirst)
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("resume_unified_account_button")
                                    ) {
                                        Text(if (viewModel.isUnifiedEmailVerified()) strings.bannerLinkGoogleOrVerify else strings.bannerVerifyAndContinue)
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            if (isArchivedScreenOpen) {
                                BackHandler {
                                    isArchivedScreenOpen = false
                                }
                                ArchivedCustomersScreen(
                                    archivedPeople = archivedPeople,
                                    searchQuery = archivedSearchQuery,
                                    onSearchQueryChange = { viewModel.archivedSearchQuery.value = it },
                                    onBack = { isArchivedScreenOpen = false },
                                    onRestorePerson = { id -> viewModel.restorePerson(id) },
                                    onDeletePerson = { id -> viewModel.deletePerson(id) }
                                )
                            } else if (selectedPersonWithBalance != null) {
                                BackHandler {
                                    viewModel.selectPerson(null)
                                }
                                PersonDetailScreen(
                                    personWithBalance = selectedPersonWithBalance!!,
                                    onBack = { viewModel.selectPerson(null) },
                                    onEditPerson = { person -> viewModel.openEditPerson(person) },
                                    onDeletePerson = { id -> viewModel.deletePerson(id) },
                                    onAddTransaction = { personId ->
                                        viewModel.openAddTransaction(personId = personId)
                                    },
                                    onEditTransaction = { txWithRepayments ->
                                        viewModel.openEditTransaction(txWithRepayments.transaction)
                                    },
                                    onDeleteTransaction = { txId -> viewModel.deleteTransaction(txId) },
                                    onRecordPayment = { txWithRepayments ->
                                        viewModel.openRecordPayment(txWithRepayments)
                                    }
                                )
                            } else {
                                HomeScreen(
                                    session = session,
                                    syncState = syncState,
                                    summary = summary,
                                    peopleWithBalances = people,
                                    searchQuery = searchQuery,
                                    onSearchQueryChange = { viewModel.setSearchQuery(it) },
                                    onPersonClick = { personId -> viewModel.selectPerson(personId) },
                                    onAddPersonClick = { viewModel.openAddPerson() },
                                    onRecordLentClick = {
                                        viewModel.openAddTransaction(defaultType = TransactionType.LENT)
                                    },
                                    onRecordBorrowedClick = {
                                        viewModel.openAddTransaction(defaultType = TransactionType.BORROWED)
                                    },
                                    onOpenSettingsClick = { viewModel.showSettingsDialog.value = true },
                                    onTransactionClick = { txWithRepayments ->
                                        viewModel.selectPerson(txWithRepayments.transaction.personId)
                                    },
                                    onUpdateDisplayName = { newName ->
                                        viewModel.updateDisplayName(newName) { }
                                    },
                                    onSyncClick = { viewModel.syncNow() },
                                    onDeletePerson = { personId -> viewModel.deletePerson(personId) },
                                    onDeletePeople = { personIds -> viewModel.deletePeople(personIds) },
                                    onArchivePeople = { personIds -> viewModel.archivePeople(personIds) },
                                    onOpenArchivedClick = { isArchivedScreenOpen = true }
                                )
                            }
                        }

                        // DIALOGS
                        if (showAddPerson) {
                            AddEditPersonDialog(
                                personToEdit = editingPerson,
                                onDismiss = { viewModel.showAddPersonDialog.value = false },
                                onSave = { first, last, phone, notes ->
                                    viewModel.savePerson(first, last, phone, notes)
                                }
                            )
                        }

                        if (showAddTransaction) {
                            AddEditTransactionDialog(
                                transactionToEdit = editingTx,
                                peopleList = people,
                                preselectedPersonId = preselectedPersonId,
                                defaultType = preselectedTxType,
                                isSaving = isSavingTransaction,
                                onDismiss = { viewModel.showAddTransactionDialog.value = false },
                                onSave = { personId, personName, type, amount, date, dueDate, reminderDays, note, currencyCode ->
                                    viewModel.saveTransaction(
                                        personId = personId,
                                        personName = personName,
                                        type = type,
                                        amount = amount,
                                        date = date,
                                        dueDate = dueDate,
                                        reminderDays = reminderDays,
                                        note = note,
                                        currencyCode = currencyCode
                                    )
                                },
                                onAddNewPerson = { firstName, lastName, phone, onCreated ->
                                    viewModel.savePerson(firstName, lastName, phone, "") { newPerson ->
                                        onCreated(newPerson)
                                    }
                                }
                            )
                        }

                        if (showRecordPayment && txForPayment != null) {
                            RecordPaymentDialog(
                                transactionWithRepayments = txForPayment!!,
                                currencyCode = txForPayment!!.transaction.currencyCode,
                                isSaving = isSavingRepayment,
                                isOverpaid = isRecordPaymentOverpaid,
                                onDismiss = {
                                    viewModel.showRecordPaymentDialog.value = false
                                    viewModel.transactionForPayment.value = null
                                },
                                onConfirmPayment = { amount, date, note ->
                                    val item = txForPayment!!
                                    viewModel.saveRepayment(
                                        transactionId = item.transaction.id,
                                        personId = item.transaction.personId,
                                        amount = amount,
                                        date = date,
                                        note = note,
                                        currencyCode = item.transaction.currencyCode
                                    )
                                }
                            )
                        }

                        if (showAuth) {
                            AuthDialog(
                                onDismiss = { viewModel.showAuthDialog.value = false },
                                onSignIn = { email, pass, onDone ->
                                    viewModel.signIn(email, pass, onDone)
                                },
                                onSignUp = { email, pass, onDone ->
                                    viewModel.signUp(email, pass, onDone)
                                },
                                onGoogleSignIn = { context, onDone ->
                                    viewModel.signInWithGoogle(context, onDone)
                                }
                            )
                        }

                        if (showSettings) {
                            SettingsDialog(
                                session = session,
                                syncState = syncState,
                                currentLanguage = currentLanguage,
                                onLanguageSelected = { lang -> viewModel.setLanguage(lang) },
                                onDismiss = { viewModel.showSettingsDialog.value = false },
                                onSyncNow = { viewModel.syncNow() },
                                onOpenAuth = { viewModel.showAuthDialog.value = true },
                                onSignOut = { viewModel.signOut() },
                                onUpdateDisplayName = { newName -> viewModel.updateDisplayName(newName) { } },
                                isGoogleUser = viewModel.isGoogleUser(),
                                hasPasswordProvider = viewModel.hasPasswordProvider(),
                                pendingEmail = pendingEmail,
                                isPendingUnifiedAccountChange = isPendingUnified,
                                onStartUnifiedAccountChange = { newEmail, pass, ctx ->
                                    viewModel.startUnifiedAccountChange(newEmail, pass, ctx)
                                },
                                onCompleteUnifiedGoogleReplacement = { ctx ->
                                    viewModel.completeUnifiedGoogleReplacement(ctx)
                                },
                                onCheckPendingVerification = { viewModel.checkPendingEmailVerification() },
                                onCancelPendingVerification = { viewModel.cancelPendingEmailVerification() },
                                onUpdateEmailWithPassword = { newEmail, pass -> viewModel.updateEmailWithPassword(newEmail, pass) },
                                onUpdateEmailWithGoogle = { newEmail, ctx -> viewModel.updateEmailWithGoogle(newEmail, ctx) },
                                onChangePassword = { currPass, newPass -> viewModel.changePassword(currPass, newPass) },
                                onCreatePassword = { newPass, ctx -> viewModel.createPassword(newPass, ctx) },
                                onReplaceGoogleAccount = { pass, ctx -> viewModel.replaceGoogleProviderWithNewAccount(pass, ctx) },
                                onDeleteWithPassword = { pass -> viewModel.deleteAccountWithPassword(pass) },
                                onDeleteWithGoogle = { ctx -> viewModel.deleteAccountWithGoogle(ctx) },
                                updateState = updateState,
                                onCheckUpdate = { viewModel.checkForUpdateManual() },
                                onInstallUpdate = { viewModel.downloadAndInstallUpdate(context) },
                                appLockEnabled = appLockEnabled,
                                onToggleAppLock = { _ -> },
                                onSetAppLockPin = { pin -> viewModel.setAppLockPin(pin) },
                                onVerifyAppLockPin = { pin -> viewModel.verifyAppLockPin(pin) },
                                onDisableAppLock = { viewModel.disableAppLock() }
                            )
                        }

                        if (showConfirmGoogleLinkDialog) {
                            val newConfirmedEmail = viewModel.getPendingUnifiedEmail() ?: pendingEmail ?: session.email ?: ""
                            com.duyuni.app.ui.dialogs.ConfirmGoogleLinkDialog(
                                newEmail = newConfirmedEmail,
                                isLoading = isLinkingGoogle,
                                errorMessage = confirmGoogleLinkError,
                                onConfirm = {
                                    coroutineScope.launch {
                                        viewModel.completeUnifiedGoogleReplacement(context)
                                    }
                                },
                                onDismiss = {
                                    viewModel.dismissConfirmGoogleLinkDialog()
                                }
                            )
                        }

                        if (showGuestRequired) {
                            GuestAccountRequiredDialog(
                                onDismiss = { viewModel.showGuestAccountRequiredDialog.value = false },
                                onSignUp = {
                                    viewModel.showGuestAccountRequiredDialog.value = false
                                    viewModel.showAuthDialog.value = true
                                },
                                onSignIn = {
                                    viewModel.showGuestAccountRequiredDialog.value = false
                                    viewModel.showAuthDialog.value = true
                                }
                            )
                        }

                        val isAnyOtherDialogOpen = showSettings || showAuth || showAddPerson ||
                                showAddTransaction || showRecordPayment || showConfirmGoogleLinkDialog ||
                                showGuestRequired

                        if (updateDialogInfo != null && !isAnyOtherDialogOpen) {
                            val info = updateDialogInfo!!
                            AlertDialog(
                                onDismissRequest = { /* Blocked */ },
                                properties = DialogProperties(
                                    dismissOnBackPress = false,
                                    dismissOnClickOutside = false
                                ),
                                title = {
                                    Text(
                                        text = strings.updateAvailableDialogTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                text = {
                                    Text(
                                        text = String.format(strings.updateAvailableDialogMessage, info.versionName),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = { viewModel.onUserAcceptedUpdate(context) },
                                        modifier = Modifier.testTag("update_dialog_now_button")
                                    ) {
                                        Text(text = strings.updateNow)
                                    }
                                },
                                dismissButton = {
                                    TextButton(
                                        onClick = { viewModel.onUserPostponedUpdate() },
                                        modifier = Modifier.testTag("update_dialog_later_button")
                                    ) {
                                        Text(text = strings.buttonLater)
                                    }
                                }
                            )
                        }
                    }
                }
                }

                if (showAppLockRecovery) {
                    AppLockRecoveryDialog(
                        isGoogleUser = viewModel.isGoogleUser(),
                        onDismiss = { viewModel.showAppLockRecoveryDialog.value = false },
                        onVerifyPassword = { password ->
                            viewModel.reauthenticateForAppLockRecoveryPassword(password)
                        },
                        onVerifyGoogle = { ctx ->
                            viewModel.reauthenticateForAppLockRecoveryGoogle(ctx)
                        },
                        onSuccess = {
                            viewModel.showAppLockRecoveryDialog.value = false
                            viewModel.showAppLockSetPinDialog.value = true
                        }
                    )
                }

                if (showAppLockSetPin) {
                    AppLockSetPinDialog(
                        onDismiss = { viewModel.showAppLockSetPinDialog.value = false },
                        onPinSet = { newPin ->
                            viewModel.setAppLockPin(newPin)
                        }
                    )
                }
            }
        }

        if (unlinkedGooglePrompt != null) {
            val prompt = unlinkedGooglePrompt!!
            AlertDialog(
                onDismissRequest = { prompt.onCancel() },
                icon = {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                },
                title = {
                    Text(
                        text = strings.googleUnlinkedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = strings.googleUnlinkedMessage,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { prompt.onConfirm() },
                        modifier = Modifier.testTag("confirm_create_google_account_button")
                    ) {
                        Text(strings.googleUnlinkedCreate)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.onCancel() },
                        modifier = Modifier.testTag("cancel_create_google_account_button")
                    ) {
                        Text(strings.googleUnlinkedCancel)
                    }
                },
                shape = RoundedCornerShape(16.dp)
            )
        }
    }
}
}
