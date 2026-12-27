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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

class MainActivity : ComponentActivity() {

    private var notificationTxIdState by mutableStateOf<String?>(null)
    private var hasConsumedInitialNotificationIntent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (BuildConfig.DEBUG) {
            android.util.Log.d("UnifiedFlowLog", "[MainActivity.onCreate] savedInstanceStateExists=${savedInstanceState != null}")
        }
        hasConsumedInitialNotificationIntent = savedInstanceState?.getBoolean(STATE_NOTIFICATION_INTENT_CONSUMED, false) ?: false
        notificationTxIdState = if (hasConsumedInitialNotificationIntent) {
            null
        } else {
            extractNotificationTxId(intent)
        }
        enableEdgeToEdge()
        setContent {
            DainTheme {
                DainApp(
                    pendingTxIdFromIntent = notificationTxIdState,
                    onConsumePendingTxIdIntent = {
                        hasConsumedInitialNotificationIntent = true
                        notificationTxIdState = null
                        intent?.removeExtra(com.duyuni.app.notifications.DebtReminderReceiver.EXTRA_TX_ID)
                    }
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_NOTIFICATION_INTENT_CONSUMED, hasConsumedInitialNotificationIntent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newTxId = extractNotificationTxId(intent)
        if (newTxId != null) {
            hasConsumedInitialNotificationIntent = false
            notificationTxIdState = newTxId
        }
    }

    companion object {
        private const val STATE_NOTIFICATION_INTENT_CONSUMED = "notification_intent_consumed"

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
    val currentLanguage by viewModel.currentLanguage.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val isPendingUnified by viewModel.isPendingUnifiedAccountChange.collectAsStateWithLifecycle()
    val isUnifiedEmailVerified by viewModel.isUnifiedEmailVerified.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
    val pendingNotificationTxId by viewModel.pendingNotificationTxId.collectAsStateWithLifecycle()
    val unlinkedGooglePrompt by viewModel.unlinkedGooglePrompt.collectAsStateWithLifecycle()

    var hasEnteredApp by rememberSaveable { mutableStateOf(!pendingTxIdFromIntent.isNullOrBlank()) }
    var showUnifiedLoginPrompt by rememberSaveable { mutableStateOf(false) }
    var isArchivedScreenOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(authState) {
        if (authState !is AuthState.Authenticated) {
            isArchivedScreenOpen = false
        }
    }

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
    val currentContext by androidx.compose.runtime.rememberUpdatedState(context)
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentIsPendingUnified by androidx.compose.runtime.rememberUpdatedState(isPendingUnified)

    LaunchedEffect(viewModel) {
        viewModel.activityContextRequest.collect { deferred ->
            deferred.complete(currentContext)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (currentIsPendingUnified || viewModel.isPendingUnifiedAccountChange.value) {
                    coroutineScope.launch {
                        val confirmed = viewModel.checkUnifiedEmailConfirmed()
                        if (confirmed) {
                            showUnifiedLoginPrompt = true
                        }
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
        if (!isPendingUnified) {
            showUnifiedLoginPrompt = false
        } else if (authState is AuthState.Authenticated) {
            val confirmed = viewModel.checkUnifiedEmailConfirmed()
            if (confirmed) {
                showUnifiedLoginPrompt = true
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides layoutDirection,
        com.duyuni.app.util.LocalStrings provides strings
    ) {
        LaunchedEffect(hasEnteredApp) {
            if (hasEnteredApp) {
                viewModel.onAppEntered()
            }
        }

        LaunchedEffect(viewModel) {
            viewModel.snackbarEvent.collect { message ->
                snackbarHostState.showSnackbar(message)
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .imePadding()
                )
            }
        ) { innerPadding ->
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
                    LaunchedEffect(authState) {
                        if (BuildConfig.DEBUG) {
                            val fbUser = authManager.getFirebaseCurrentUserForLogging()
                            val maskedPending = com.duyuni.app.data.AuthManager.maskEmail(authManager.getPendingEmail())
                            val maskedUid = com.duyuni.app.data.AuthManager.maskUid(fbUser?.uid)
                            val maskedEmail = com.duyuni.app.data.AuthManager.maskEmail(fbUser?.email)
                            android.util.Log.d("UnifiedFlowLog", "LOGIN_SCREEN_REASON: AuthState.Unauthenticated (reason=${authManager.lastAuthStateChangeReason}, pendingEmail=$maskedPending, isPendingUnified=${authManager.isPendingUnifiedAccountChange()})")
                            android.util.Log.d("UnifiedFlowLog", "FIREBASE_CURRENT_USER_AT_LOGIN: exists=${fbUser != null}, uid=$maskedUid, email=$maskedEmail, isVerified=${fbUser?.isEmailVerified}")
                            android.util.Log.d("UnifiedFlowLog", "AUTH_STATE_AT_LOGIN: AuthState.Unauthenticated")
                        }
                    }

                    val pendingUnifiedEmail by viewModel.pendingUnifiedEmail.collectAsStateWithLifecycle()
                    val isAuthLoading by viewModel.isAuthLoading.collectAsStateWithLifecycle()
                    val pendingNewEmail = pendingUnifiedEmail ?: ""
                    if (isPendingUnified && isUnifiedEmailVerified && showUnifiedLoginPrompt) {
                        com.duyuni.app.ui.dialogs.UnifiedEmailConfirmedLoginPromptDialog(
                            newEmail = pendingNewEmail,
                            onLoginClick = {
                                showUnifiedLoginPrompt = false
                            }
                        )
                    }

                    AuthScreen(
                        initialEmail = if (isPendingUnified) pendingNewEmail else "",
                        isLoading = isAuthLoading,
                        onSignIn = { email, pass, onDone ->
                            viewModel.signIn(email, pass, emitErrorSnackbar = false, onComplete = onDone)
                        },
                        onSignUp = { email, pass, onDone ->
                            viewModel.signUp(email, pass, emitErrorSnackbar = false, onComplete = onDone)
                        },
                        onGoogleSignIn = { _, onDone ->
                            viewModel.signInWithGoogle(emitErrorSnackbar = false, onComplete = onDone)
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
                    val appLockRemainingAttempts by viewModel.appLockRemainingAttempts.collectAsStateWithLifecycle()
                    val appLockLockoutUntil by viewModel.appLockLockoutUntil.collectAsStateWithLifecycle()
                    BackHandler {
                        // Prevent back navigation from bypassing the lock screen
                    }
                    AppLockScreen(
                        onPinEntered = { pin ->
                            viewModel.onAppLockPinEntered(pin)
                        },
                        onResetViaAccount = {
                            viewModel.openAppLockRecoveryDialog()
                        },
                        remainingAttempts = appLockRemainingAttempts,
                        lockoutUntilMillis = appLockLockoutUntil,
                        onLockoutExpired = {
                            viewModel.refreshAppLockStatus()
                        }
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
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
                                            text = if (isUnifiedEmailVerified)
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
                                                if (isUnifiedEmailVerified) {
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
                                        Text(if (isUnifiedEmailVerified) strings.bannerLinkGoogleOrVerify else strings.bannerVerifyAndContinue)
                                    }
                                }
                            }
                        }

                        AuthenticatedContentHost(
                            viewModel = viewModel,
                            session = session,
                            isArchivedScreenOpen = isArchivedScreenOpen,
                            onArchivedScreenChange = { isArchivedScreenOpen = it }
                        )

                        AuthenticatedDialogsHost(
                            viewModel = viewModel,
                            session = session,
                            currentLanguage = currentLanguage,
                            isPendingUnified = isPendingUnified
                        )
                    }
                }

                AppLockDialogsHost(viewModel = viewModel)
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
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.AuthenticatedContentHost(
    viewModel: MainViewModel,
    session: com.duyuni.app.data.UserSession,
    isArchivedScreenOpen: Boolean,
    onArchivedScreenChange: (Boolean) -> Unit
) {
    val selectedPersonWithBalance by viewModel.selectedPersonWithBalance.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
    ) {
        if (isArchivedScreenOpen) {
            val archivedPeople by viewModel.archivedPeopleWithBalances.collectAsStateWithLifecycle()
            val archivedSearchQuery by viewModel.archivedSearchQuery.collectAsStateWithLifecycle()
            BackHandler {
                onArchivedScreenChange(false)
            }
            ArchivedCustomersScreen(
                archivedPeople = archivedPeople,
                searchQuery = archivedSearchQuery,
                onSearchQueryChange = { viewModel.setArchivedSearchQuery(it) },
                onBack = { onArchivedScreenChange(false) },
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
            val syncState by viewModel.syncState.collectAsStateWithLifecycle()
            val summary by viewModel.overallSummary.collectAsStateWithLifecycle()
            val people by viewModel.peopleWithBalances.collectAsStateWithLifecycle()
            val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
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
                onOpenSettingsClick = { viewModel.openSettingsDialog() },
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
                onOpenArchivedClick = { onArchivedScreenChange(true) }
            )
        }
    }
}

@Composable
private fun AuthenticatedDialogsHost(
    viewModel: MainViewModel,
    session: com.duyuni.app.data.UserSession,
    currentLanguage: String,
    isPendingUnified: Boolean
) {
    val strings = com.duyuni.app.util.LocalStrings.current
    val showAddPerson by viewModel.showAddPersonDialog.collectAsStateWithLifecycle()
    val showAddTransaction by viewModel.showAddTransactionDialog.collectAsStateWithLifecycle()
    val showRecordPayment by viewModel.showRecordPaymentDialog.collectAsStateWithLifecycle()
    val showAuth by viewModel.showAuthDialog.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettingsDialog.collectAsStateWithLifecycle()
    val showGuestRequired by viewModel.showGuestAccountRequiredDialog.collectAsStateWithLifecycle()
    val showConfirmGoogleLinkDialog by viewModel.showConfirmGoogleLinkDialog.collectAsStateWithLifecycle()

    if (showAddPerson) {
        val editingPerson by viewModel.editingPerson.collectAsStateWithLifecycle()
        val personDialogError by viewModel.personDialogError.collectAsStateWithLifecycle()
        AddEditPersonDialog(
            personToEdit = editingPerson,
            externalError = personDialogError,
            onClearExternalError = { viewModel.clearPersonDialogError() },
            onDismiss = {
                viewModel.dismissAddPersonDialog()
            },
            onSave = { first, last, phone, notes ->
                viewModel.savePerson(first, last, phone, notes)
            }
        )
    }

    if (showAddTransaction) {
        val editingTx by viewModel.editingTransaction.collectAsStateWithLifecycle()
        val people by viewModel.peopleWithBalances.collectAsStateWithLifecycle()
        val archivedPeople by viewModel.archivedPeopleWithBalances.collectAsStateWithLifecycle()
        val preselectedPersonId by viewModel.preselectedPersonId.collectAsStateWithLifecycle()
        val preselectedTxType by viewModel.preselectedTransactionType.collectAsStateWithLifecycle()
        val isSavingTransaction by viewModel.isSavingTransaction.collectAsStateWithLifecycle()
        val transactionDialogError by viewModel.transactionDialogError.collectAsStateWithLifecycle()
        val targetOwnerId = editingTx?.personId ?: preselectedPersonId
        val dialogPeople = remember(people, archivedPeople, targetOwnerId) {
            if (targetOwnerId != null && people.none { it.person.id == targetOwnerId }) {
                val archivedOwner = archivedPeople.find { it.person.id == targetOwnerId }
                if (archivedOwner != null) listOf(archivedOwner) + people else people
            } else {
                people
            }
        }
        val context = LocalContext.current
        val notificationPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { _ -> }
        AddEditTransactionDialog(
            transactionToEdit = editingTx,
            peopleList = dialogPeople,
            preselectedPersonId = preselectedPersonId,
            defaultType = preselectedTxType,
            isSaving = isSavingTransaction,
            externalError = transactionDialogError,
            onClearExternalError = { viewModel.clearTransactionDialogError() },
            onDismiss = {
                viewModel.dismissAddTransactionDialog()
            },
            onSave = { personId, personName, type, amount, date, dueDate, reminderDays, note, currencyCode ->
                if (dueDate != null && reminderDays != null &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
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

    if (showRecordPayment) {
        val txForPayment by viewModel.transactionForPayment.collectAsStateWithLifecycle()
        val isRecordPaymentOverpaid by viewModel.isRecordPaymentOverpaid.collectAsStateWithLifecycle()
        val isSavingRepayment by viewModel.isSavingRepayment.collectAsStateWithLifecycle()
        val repaymentDialogError by viewModel.repaymentDialogError.collectAsStateWithLifecycle()
        val item = txForPayment
        if (item != null) {
            RecordPaymentDialog(
                transactionWithRepayments = item,
                currencyCode = item.transaction.currencyCode,
                isSaving = isSavingRepayment,
                isOverpaid = isRecordPaymentOverpaid,
                externalError = repaymentDialogError,
                onClearExternalError = { viewModel.clearRepaymentDialogError() },
                onDismiss = {
                    viewModel.dismissRecordPayment()
                },
                onConfirmPayment = { amount, date, note ->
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
    }

    if (showAuth) {
        val authInitialTab by viewModel.authInitialTab.collectAsStateWithLifecycle()
        AuthDialog(
            initialTab = authInitialTab,
            onDismiss = { viewModel.dismissAuthDialog() },
            onSignIn = { email, pass, onDone ->
                viewModel.signIn(email, pass, onComplete = onDone)
            },
            onSignUp = { email, pass, onDone ->
                viewModel.signUp(email, pass, onComplete = onDone)
            },
            onGoogleSignIn = { _, onDone ->
                viewModel.signInWithGoogle(onComplete = onDone)
            }
        )
    }

    if (showSettings) {
        val syncState by viewModel.syncState.collectAsStateWithLifecycle()
        val pendingEmail by viewModel.pendingEmail.collectAsStateWithLifecycle()
        val updateState by viewModel.updateState.collectAsStateWithLifecycle()
        val appLockEnabled by viewModel.appLockEnabled.collectAsStateWithLifecycle()
        val changeEmailState by viewModel.changeEmailState.collectAsStateWithLifecycle()
        val managePasswordState by viewModel.managePasswordState.collectAsStateWithLifecycle()
        val deleteAccountState by viewModel.deleteAccountState.collectAsStateWithLifecycle()
        val isGoogleUser by viewModel.isGoogleUserState.collectAsStateWithLifecycle()
        val hasPasswordProvider by viewModel.hasPasswordProviderState.collectAsStateWithLifecycle()
        SettingsDialog(
            session = session,
            syncState = syncState,
            currentLanguage = currentLanguage,
            onLanguageSelected = { lang -> viewModel.setLanguage(lang) },
            onDismiss = { viewModel.dismissSettingsDialog() },
            onSyncNow = { viewModel.syncNow() },
            onOpenAuth = { viewModel.openAuthDialog() },
            onSignOut = { viewModel.signOut() },
            onUpdateDisplayName = { newName -> viewModel.updateDisplayName(newName) { } },
            isGoogleUser = isGoogleUser,
            hasPasswordProvider = hasPasswordProvider,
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
            onInstallUpdate = { viewModel.downloadAndInstallUpdate() },
            appLockEnabled = appLockEnabled,
            onSetAppLockPin = { pin -> viewModel.setAppLockPin(pin) },
            onVerifyAppLockPin = { pin -> viewModel.verifyAppLockPin(pin) },
            onDisableAppLock = { viewModel.disableAppLock() },
            changeEmailState = changeEmailState,
            onSubmitUpdateEmailWithPassword = { newEmail, pass ->
                viewModel.submitUpdateEmailWithPassword(newEmail, pass)
            },
            onSubmitUpdateEmailWithGoogle = { newEmail ->
                viewModel.submitUpdateEmailWithGoogle(newEmail)
            },
            onSubmitStartUnifiedAccountChange = { newEmail, pass ->
                viewModel.submitStartUnifiedAccountChange(newEmail, pass)
            },
            onSubmitCheckPendingVerification = {
                viewModel.submitCheckPendingEmailVerification()
            },
            onResetChangeEmailState = { viewModel.resetChangeEmailState() },
            managePasswordState = managePasswordState,
            onSubmitChangePassword = { currPass, newPass ->
                viewModel.submitChangePassword(currPass, newPass)
            },
            onSubmitCreatePassword = { newPass ->
                viewModel.submitCreatePassword(newPass)
            },
            onResetManagePasswordState = { viewModel.resetManagePasswordState() },
            deleteAccountState = deleteAccountState,
            onSubmitDeleteWithPassword = { pass ->
                viewModel.submitDeleteAccountWithPassword(pass)
            },
            onSubmitDeleteWithGoogle = {
                viewModel.submitDeleteAccountWithGoogle()
            },
            onResetDeleteAccountState = { viewModel.resetDeleteAccountState() }
        )
    }

    if (showConfirmGoogleLinkDialog) {
        val pendingEmail by viewModel.pendingEmail.collectAsStateWithLifecycle()
        val pendingUnifiedEmail by viewModel.pendingUnifiedEmail.collectAsStateWithLifecycle()
        val isLinkingGoogle by viewModel.isLinkingGoogle.collectAsStateWithLifecycle()
        val confirmGoogleLinkError by viewModel.confirmGoogleLinkError.collectAsStateWithLifecycle()
        val newConfirmedEmail = pendingUnifiedEmail ?: pendingEmail ?: session.email ?: ""
        com.duyuni.app.ui.dialogs.ConfirmGoogleLinkDialog(
            newEmail = newConfirmedEmail,
            isLoading = isLinkingGoogle,
            errorMessage = confirmGoogleLinkError,
            onConfirm = {
                viewModel.confirmUnifiedGoogleReplacement()
            },
            onDismiss = {
                viewModel.dismissConfirmGoogleLinkDialog()
            }
        )
    }

    if (showGuestRequired) {
        GuestAccountRequiredDialog(
            onDismiss = { viewModel.dismissGuestAccountRequiredDialog() },
            onSignUp = {
                viewModel.openSignUpFromGuestPrompt()
            },
            onSignIn = {
                viewModel.openSignInFromGuestPrompt()
            }
        )
    }

    val showAppLockRecovery by viewModel.showAppLockRecoveryDialog.collectAsStateWithLifecycle()
    val showAppLockSetPin by viewModel.showAppLockSetPinDialog.collectAsStateWithLifecycle()
    val isAnyOtherDialogOpen = showSettings || showAuth || showAddPerson ||
            showAddTransaction || showRecordPayment || showConfirmGoogleLinkDialog ||
            showGuestRequired || showAppLockRecovery || showAppLockSetPin

    if (!isAnyOtherDialogOpen) {
        val updateDialogInfo by viewModel.updateDialogInfo.collectAsStateWithLifecycle()
        val info = updateDialogInfo
        if (info != null) {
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
                        text = String.format(java.util.Locale.US, strings.updateAvailableDialogMessage, info.versionName),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.onUserAcceptedUpdate() },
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

@Composable
private fun AppLockDialogsHost(viewModel: MainViewModel) {
    val showAppLockRecovery by viewModel.showAppLockRecoveryDialog.collectAsStateWithLifecycle()
    val showAppLockSetPin by viewModel.showAppLockSetPinDialog.collectAsStateWithLifecycle()

    if (showAppLockRecovery) {
        val appLockRecoveryState by viewModel.appLockRecoveryState.collectAsStateWithLifecycle()
        val isGoogleUser by viewModel.isGoogleUserState.collectAsStateWithLifecycle()
        AppLockRecoveryDialog(
            isGoogleUser = isGoogleUser,
            onDismiss = {
                viewModel.dismissAppLockRecoveryDialog()
            },
            onVerifyPassword = { password ->
                viewModel.reauthenticateForAppLockRecoveryPassword(password)
            },
            onVerifyGoogle = { ctx ->
                viewModel.reauthenticateForAppLockRecoveryGoogle(ctx)
            },
            onSuccess = {
                viewModel.onAppLockRecoverySuccess()
            },
            externalState = appLockRecoveryState,
            onSubmitVerifyPassword = { password ->
                viewModel.submitAppLockRecoveryPassword(password)
            },
            onSubmitVerifyGoogle = {
                viewModel.submitAppLockRecoveryGoogle()
            },
            onResetExternalState = {
                viewModel.resetAppLockRecoveryState()
            }
        )
    }

    if (showAppLockSetPin) {
        AppLockSetPinDialog(
            onDismiss = { viewModel.dismissAppLockSetPinDialog() },
            onPinSet = { newPin ->
                viewModel.setAppLockPin(newPin)
            }
        )
    }
}
