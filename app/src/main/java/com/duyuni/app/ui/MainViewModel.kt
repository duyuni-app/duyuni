package com.duyuni.app.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.duyuni.app.DainApplication
import com.duyuni.app.data.AppLockManager
import com.duyuni.app.data.AppLockStore
import com.duyuni.app.data.AppUpdateManager
import com.duyuni.app.data.AuthError
import com.duyuni.app.data.AuthState
import com.duyuni.app.data.SyncMessage
import com.duyuni.app.data.SyncState
import com.duyuni.app.data.SyncStatus
import com.duyuni.app.data.UpdateInfo
import com.duyuni.app.data.UpdatePostponeStore
import com.duyuni.app.data.UpdateStatus
import com.duyuni.app.data.UserSession
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.OverallDashboardSummary
import com.duyuni.app.model.Person
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.model.TransactionType
import com.duyuni.app.model.TransactionWithRepayments
import com.duyuni.app.util.AuthErrorResolver
import com.duyuni.app.util.DebtErrorResolver
import com.duyuni.app.util.Formatters
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class MainViewModel @JvmOverloads constructor(
    application: Application,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle()
) : AndroidViewModel(application) {

    private val app = application as DainApplication
    private val authManager = app.authManager
    private val repository = app.repository
    private val syncManager = app.syncManager
    private val updateManager: AppUpdateManager = app.appUpdateManager
    private val postponeStore: UpdatePostponeStore = app.updatePostponeStore

    val authState: StateFlow<AuthState> = authManager.authState
    val currentSession: StateFlow<UserSession?> = authManager.currentSession
    val syncState: StateFlow<SyncState> = syncManager.syncState
    val updateState: StateFlow<UpdateStatus> = updateManager.updateStatus
    val currentLanguage: StateFlow<String> = com.duyuni.app.util.AppLanguageManager.currentLanguage

    private val _updateDialogInfo = MutableStateFlow<UpdateInfo?>(null)
    val updateDialogInfo: StateFlow<UpdateInfo?> = _updateDialogInfo.asStateFlow()

    val appLockManager: AppLockManager = app.appLockManager
    val appLockStore: AppLockStore = app.appLockStore

    private val _appLockEnabled = MutableStateFlow(app.appLockStore.isEnabled())
    val appLockEnabled: StateFlow<Boolean> = _appLockEnabled.asStateFlow()

    val isAppLocked: StateFlow<Boolean> = appLockManager.isLocked

    private val _appLockRemainingAttempts = MutableStateFlow(
        maxOf(0, AppLockStore.MAX_FAILED_ATTEMPTS - appLockStore.getFailedAttempts())
    )
    val appLockRemainingAttempts: StateFlow<Int> = _appLockRemainingAttempts.asStateFlow()

    private val _appLockLockoutUntil = MutableStateFlow(appLockStore.getLockoutUntil())
    val appLockLockoutUntil: StateFlow<Long> = _appLockLockoutUntil.asStateFlow()

    private val _showAppLockRecoveryDialog = MutableStateFlow(false)
    val showAppLockRecoveryDialog: StateFlow<Boolean> = _showAppLockRecoveryDialog.asStateFlow()

    private val _showAppLockSetPinDialog = MutableStateFlow(false)
    val showAppLockSetPinDialog: StateFlow<Boolean> = _showAppLockSetPinDialog.asStateFlow()

    fun openAppLockRecoveryDialog() {
        _showAppLockRecoveryDialog.value = true
    }

    fun dismissAppLockRecoveryDialog() {
        _showAppLockRecoveryDialog.value = false
        resetAppLockRecoveryState()
    }

    fun onAppLockRecoverySuccess() {
        _showAppLockRecoveryDialog.value = false
        resetAppLockRecoveryState()
        _showAppLockSetPinDialog.value = true
    }

    fun dismissAppLockSetPinDialog() {
        _showAppLockSetPinDialog.value = false
    }

    private var syncNowJob: Job? = null
    private var connectivityRetryJob: Job? = null
    internal var connectivityDebounceMs: Long = 500L
    private var hasEnteredApp: Boolean = false
    private var hasCheckedUpdateOnEnter: Boolean = false
    private val connectivityManager: ConnectivityManager? =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var hasRegisteredNetworkCallback = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            onConnectivityRestored()
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if (hasInternet && isValidated) {
                onConnectivityRestored()
            }
        }
    }

    private var lastObservedSessionUserId: String? = null
    private var clearedSessionForUserId: String? = null

    init {
        val uidBeforeReconcile = extractSessionUserId(authManager.authState.value)
            ?: authManager.currentSession.value?.userId
        authManager.reconcileGhostSessionIfNeeded()
        val uidAfterReconcile = extractSessionUserId(authManager.authState.value)
            ?: authManager.currentSession.value?.userId
        if (uidBeforeReconcile != null && uidAfterReconcile != uidBeforeReconcile) {
            clearUiStateOnSessionEnd(forUserId = uidBeforeReconcile)
        } else if (uidAfterReconcile != null) {
            clearAppLockIfOwnerMismatch(uidAfterReconcile)
        } else if (authManager.authState.value is AuthState.Unauthenticated && appLockStore.isEnabled()) {
            clearAppLockState()
        }
        lastObservedSessionUserId = uidAfterReconcile
        viewModelScope.launch {
            authManager.authState.collect { state ->
                handleAuthStateTransition(state)
            }
        }
        try {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
            hasRegisteredNetworkCallback = true
        } catch (_: Exception) {}
        viewModelScope.launch {
            updateManager.updateStatus.collect { status ->
                when (status) {
                    is UpdateStatus.Available -> {
                        val info = status.info
                        if (postponeStore.shouldShowDialog(info.tagName)) {
                            _updateDialogInfo.value = info
                        } else {
                            _updateDialogInfo.value = null
                        }
                    }
                    is UpdateStatus.Downloaded, is UpdateStatus.Idle -> {
                        _updateDialogInfo.value = null
                    }
                    else -> {
                        // Checking, Downloading, UpToDate, Error
                    }
                }
            }
        }
        viewModelScope.launch {
            try {
                val uid = currentSession.value?.userId
                if (!uid.isNullOrBlank()) {
                    repository.purgeOldTombstones(userId = uid, onlyClean = uid != "guest")
                }
            } catch (_: Exception) {}
        }
    }

    fun onAppEntered() {
        hasEnteredApp = true
        if (!hasCheckedUpdateOnEnter && syncManager.isNetworkConnected()) {
            hasCheckedUpdateOnEnter = true
            viewModelScope.launch {
                updateManager.checkForUpdate()
            }
        }
    }

    fun onUserPostponedUpdate() {
        val currentInfo = _updateDialogInfo.value
        if (currentInfo != null) {
            postponeStore.setLastPostponedVersion(currentInfo.tagName)
            postponeStore.setLastPostponedTimestamp(System.currentTimeMillis())
        }
        _updateDialogInfo.value = null
    }

    fun onUserAcceptedUpdate() {
        _updateDialogInfo.value = null
        downloadAndInstallUpdate()
    }

    private fun resolveUpdateErrorDetail(error: Throwable): String {
        val statusMsg = (updateManager.updateStatus.value as? UpdateStatus.Error)?.message
            ?.takeIf { it.isNotBlank() }
        return statusMsg
            ?: error.message?.takeIf { it.isNotBlank() }
            ?: error::class.java.simpleName
    }

    fun checkForUpdateManual() {
        viewModelScope.launch {
            val result = updateManager.checkForUpdate()
            result.onFailure { error ->
                val detail = resolveUpdateErrorDetail(error)
                android.util.Log.e("MainViewModel", "Manual update check failed: $detail", error)
                _snackbarEvent.emit(curStrings().updateError)
            }
        }
    }

    fun downloadAndInstallUpdate() {
        viewModelScope.launch {
            if (!updateManager.canRequestPackageInstalls()) {
                app.startActivity(updateManager.createManageUnknownAppSourcesIntent())
                return@launch
            }
            when (val currentStatus = updateManager.updateStatus.value) {
                is UpdateStatus.Available -> {
                    val result = updateManager.downloadUpdate(currentStatus.info)
                    result.onSuccess { apkFile ->
                        val installResult = updateManager.installApk(
                            apkFile,
                            currentStatus.info.sha256 ?: currentStatus.info.asset.sha256
                        )
                        installResult.onFailure { error ->
                            val detail = resolveUpdateErrorDetail(error)
                            android.util.Log.e("MainViewModel", "Update install failed: $detail", error)
                            _snackbarEvent.emit(curStrings().updateError)
                        }
                    }.onFailure { error ->
                        val detail = resolveUpdateErrorDetail(error)
                        android.util.Log.e("MainViewModel", "Update download failed: $detail", error)
                        _snackbarEvent.emit(curStrings().updateError)
                    }
                }
                is UpdateStatus.Downloaded -> {
                    val installResult = updateManager.installApk(
                        currentStatus.apkFile,
                        currentStatus.info.sha256 ?: currentStatus.info.asset.sha256
                    )
                    installResult.onFailure { error ->
                        val detail = resolveUpdateErrorDetail(error)
                        android.util.Log.e("MainViewModel", "Update install failed: $detail", error)
                        _snackbarEvent.emit(curStrings().updateError)
                    }
                }
                else -> {
                    // No update available or already in progress
                }
            }
        }
    }

    data class UnlinkedGooglePrompt(
        val email: String,
        val onConfirm: () -> Unit,
        val onCancel: () -> Unit
    )

    data class AccountMutationState(
        val isLoading: Boolean = false,
        val errorMessage: String? = null,
        val successMessage: String? = null,
        val verificationPendingNotice: String? = null,
        val isCompleted: Boolean = false
    )

    private val _activityContextRequest = MutableSharedFlow<CompletableDeferred<Context?>>(extraBufferCapacity = 1)
    val activityContextRequest: SharedFlow<CompletableDeferred<Context?>> = _activityContextRequest.asSharedFlow()

    private suspend fun awaitActivityContext(): Context? {
        val deferred = CompletableDeferred<Context?>()
        if (!_activityContextRequest.tryEmit(deferred)) {
            _activityContextRequest.emit(deferred)
        }
        return withTimeoutOrNull(2_000L) { deferred.await() }
    }

    private val _changeEmailState = MutableStateFlow(AccountMutationState())
    val changeEmailState: StateFlow<AccountMutationState> = _changeEmailState.asStateFlow()

    private val _managePasswordState = MutableStateFlow(AccountMutationState())
    val managePasswordState: StateFlow<AccountMutationState> = _managePasswordState.asStateFlow()

    private val _deleteAccountState = MutableStateFlow(AccountMutationState())
    val deleteAccountState: StateFlow<AccountMutationState> = _deleteAccountState.asStateFlow()

    private val _replaceGoogleState = MutableStateFlow(AccountMutationState())
    val replaceGoogleState: StateFlow<AccountMutationState> = _replaceGoogleState.asStateFlow()

    private val _appLockRecoveryState = MutableStateFlow(AccountMutationState())
    val appLockRecoveryState: StateFlow<AccountMutationState> = _appLockRecoveryState.asStateFlow()

    fun resetChangeEmailState() {
        _changeEmailState.value = AccountMutationState()
    }

    fun resetManagePasswordState() {
        _managePasswordState.value = AccountMutationState()
    }

    fun resetDeleteAccountState() {
        _deleteAccountState.value = AccountMutationState()
    }

    fun resetReplaceGoogleState() {
        _replaceGoogleState.value = AccountMutationState()
    }

    fun resetAppLockRecoveryState() {
        _appLockRecoveryState.value = AccountMutationState()
    }

    private val _unlinkedGooglePrompt = MutableStateFlow<UnlinkedGooglePrompt?>(null)
    val unlinkedGooglePrompt: StateFlow<UnlinkedGooglePrompt?> = _unlinkedGooglePrompt.asStateFlow()

    private fun curStrings(): com.duyuni.app.util.AppStrings =
        com.duyuni.app.util.AppStringsProvider.get(currentLanguage.value)

    fun setLanguage(langCode: String) {
        com.duyuni.app.util.AppLanguageManager.setLanguage(getApplication(), langCode)
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _rawPeopleWithBalances = currentSession.flatMapLatest { session ->
        if (session == null) {
            flowOf(emptyList())
        } else {
            repository.getPeopleWithBalances(session.userId)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val peopleWithBalances: StateFlow<List<PersonWithBalance>> = combine(
        _rawPeopleWithBalances,
        searchQuery
    ) { people, query ->
        val activePeople = people.filter { !it.person.isArchived }
        if (query.isBlank()) {
            activePeople
        } else {
            val q = query.trim().lowercase()
            val cleanQ = Formatters.normalizePhoneNumber(query)
            activePeople.filter { pwb ->
                val p = pwb.person
                p.firstName.lowercase().contains(q) ||
                        p.lastName.lowercase().contains(q) ||
                        p.fullName.lowercase().contains(q) ||
                        (cleanQ.isNotBlank() && p.phoneNumber.contains(cleanQ))
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _archivedSearchQuery = MutableStateFlow("")
    val archivedSearchQuery: StateFlow<String> = _archivedSearchQuery.asStateFlow()

    fun setArchivedSearchQuery(query: String) {
        _archivedSearchQuery.value = query
    }

    val archivedPeopleWithBalances: StateFlow<List<PersonWithBalance>> = combine(
        _rawPeopleWithBalances,
        archivedSearchQuery
    ) { people, query ->
        val archivedPeople = people.filter { it.person.isArchived }
        if (query.isBlank()) {
            archivedPeople
        } else {
            val q = query.trim().lowercase()
            val cleanQ = Formatters.normalizePhoneNumber(query)
            archivedPeople.filter { pwb ->
                val p = pwb.person
                p.firstName.lowercase().contains(q) ||
                        p.lastName.lowercase().contains(q) ||
                        p.fullName.lowercase().contains(q) ||
                        (cleanQ.isNotBlank() && p.phoneNumber.contains(cleanQ))
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val overallSummary: StateFlow<OverallDashboardSummary> = currentSession.flatMapLatest { session ->
        if (session == null) {
            flowOf(OverallDashboardSummary())
        } else {
            repository.getOverallDashboardSummary(session.userId)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = OverallDashboardSummary()
    )

    val selectedPersonId: StateFlow<String?> =
        savedStateHandle.getStateFlow<String?>(KEY_SELECTED_PERSON_ID, null)

    private val _pendingNotificationTxId = MutableStateFlow(
        savedStateHandle.get<String>(KEY_PENDING_NOTIFICATION_TX_ID)
    )
    val pendingNotificationTxId: StateFlow<String?> = _pendingNotificationTxId.asStateFlow()

    private fun setSelectedPersonId(personId: String?) {
        savedStateHandle[KEY_SELECTED_PERSON_ID] = personId
    }

    private fun setPendingNotificationTxId(txId: String?) {
        if (txId == null) {
            savedStateHandle.remove<String>(KEY_PENDING_NOTIFICATION_TX_ID)
        } else {
            savedStateHandle[KEY_PENDING_NOTIFICATION_TX_ID] = txId
        }
        _pendingNotificationTxId.value = txId
    }

    fun openTransactionFromNotification(transactionId: String?) {
        if (!transactionId.isNullOrBlank()) {
            setPendingNotificationTxId(transactionId)
        }
    }

    suspend fun resolvePendingNotificationNavigation(transactionId: String, userId: String): Boolean {
        val personId = repository.getPersonIdForTransaction(transactionId, userId)
        setPendingNotificationTxId(null)
        if (personId != null) {
            _showSettingsDialog.value = false
            _showAuthDialog.value = false
            _showAddPersonDialog.value = false
            _editingPerson.value = null
            _personDialogError.value = null
            _showAddTransactionDialog.value = false
            _editingTransaction.value = null
            _preselectedPersonId.value = null
            _transactionDialogError.value = null
            _showRecordPaymentDialog.value = false
            _transactionForPaymentId.value = null
            _repaymentDialogError.value = null
            _showGuestAccountRequiredDialog.value = false
            _showConfirmGoogleLinkDialog.value = false
            _confirmGoogleLinkError.value = null
            _showAppLockRecoveryDialog.value = false
            _showAppLockSetPinDialog.value = false
            setSelectedPersonId(personId)
            return true
        }
        _snackbarEvent.emit(curStrings().snackbarDebtNotFound)
        return false
    }

    val selectedPersonWithBalance: StateFlow<PersonWithBalance?> = combine(
        _rawPeopleWithBalances,
        selectedPersonId
    ) { list, id ->
        if (id == null) null else list.find { it.person.id == id }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    // Dialog & UI Sheet states
    private val _showAddPersonDialog = MutableStateFlow(false)
    val showAddPersonDialog: StateFlow<Boolean> = _showAddPersonDialog.asStateFlow()

    private val _editingPerson = MutableStateFlow<Person?>(null)
    val editingPerson: StateFlow<Person?> = _editingPerson.asStateFlow()

    private val _showAddTransactionDialog = MutableStateFlow(false)
    val showAddTransactionDialog: StateFlow<Boolean> = _showAddTransactionDialog.asStateFlow()

    private val _preselectedPersonId = MutableStateFlow<String?>(null)
    val preselectedPersonId: StateFlow<String?> = _preselectedPersonId.asStateFlow()

    private val _preselectedTransactionType = MutableStateFlow(TransactionType.LENT)
    val preselectedTransactionType: StateFlow<TransactionType> = _preselectedTransactionType.asStateFlow()

    private val _editingTransaction = MutableStateFlow<DebtTransaction?>(null)
    val editingTransaction: StateFlow<DebtTransaction?> = _editingTransaction.asStateFlow()

    private val _showRecordPaymentDialog = MutableStateFlow(false)
    val showRecordPaymentDialog: StateFlow<Boolean> = _showRecordPaymentDialog.asStateFlow()

    private val _transactionForPaymentId = MutableStateFlow<String?>(null)
    val transactionForPayment: StateFlow<TransactionWithRepayments?> = combine(
        _rawPeopleWithBalances,
        _transactionForPaymentId
    ) { people, txId ->
        if (txId == null) {
            null
        } else {
            people.asSequence()
                .flatMap { it.transactions.asSequence() }
                .firstOrNull { it.transaction.id == txId }
                ?.let { it.copy(remainingAmount = maxOf(0.0, it.remainingAmount)) }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )
    val isRecordPaymentOverpaid: StateFlow<Boolean> = transactionForPayment
        .map { it?.isOverpaid == true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    private val _isSavingTransaction = MutableStateFlow(false)
    val isSavingTransaction: StateFlow<Boolean> = _isSavingTransaction.asStateFlow()

    private val _isSavingRepayment = MutableStateFlow(false)
    val isSavingRepayment: StateFlow<Boolean> = _isSavingRepayment.asStateFlow()

    private val _personDialogError = MutableStateFlow<String?>(null)
    val personDialogError: StateFlow<String?> = _personDialogError.asStateFlow()

    private val _transactionDialogError = MutableStateFlow<String?>(null)
    val transactionDialogError: StateFlow<String?> = _transactionDialogError.asStateFlow()

    private val _repaymentDialogError = MutableStateFlow<String?>(null)
    val repaymentDialogError: StateFlow<String?> = _repaymentDialogError.asStateFlow()

    fun clearPersonDialogError() {
        _personDialogError.value = null
    }

    fun clearTransactionDialogError() {
        _transactionDialogError.value = null
    }

    fun clearRepaymentDialogError() {
        _repaymentDialogError.value = null
    }

    private val _showAuthDialog = MutableStateFlow(false)
    val showAuthDialog: StateFlow<Boolean> = _showAuthDialog.asStateFlow()

    private val _authInitialTab = MutableStateFlow(0)
    val authInitialTab: StateFlow<Int> = _authInitialTab.asStateFlow()

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    private val _showSettingsDialog = MutableStateFlow(false)
    val showSettingsDialog: StateFlow<Boolean> = _showSettingsDialog.asStateFlow()

    private val _showGuestAccountRequiredDialog = MutableStateFlow(false)
    val showGuestAccountRequiredDialog: StateFlow<Boolean> = _showGuestAccountRequiredDialog.asStateFlow()

    fun openAuthDialog(initialTab: Int = 0) {
        _authInitialTab.value = initialTab
        _showAuthDialog.value = true
    }

    fun dismissAuthDialog() {
        _showAuthDialog.value = false
        _authInitialTab.value = 0
    }

    fun openSettingsDialog() {
        _showSettingsDialog.value = true
    }

    fun dismissSettingsDialog() {
        _showSettingsDialog.value = false
    }

    fun dismissGuestAccountRequiredDialog() {
        _showGuestAccountRequiredDialog.value = false
    }

    fun openSignUpFromGuestPrompt() {
        _showGuestAccountRequiredDialog.value = false
        _authInitialTab.value = 1
        _showAuthDialog.value = true
    }

    fun openSignInFromGuestPrompt() {
        _showGuestAccountRequiredDialog.value = false
        _authInitialTab.value = 0
        _showAuthDialog.value = true
    }

    fun openAuthFromGuestPrompt() {
        openSignInFromGuestPrompt()
    }

    fun dismissAddPersonDialog() {
        _showAddPersonDialog.value = false
        _editingPerson.value = null
        _personDialogError.value = null
    }

    fun dismissAddTransactionDialog() {
        _showAddTransactionDialog.value = false
        _editingTransaction.value = null
        _preselectedPersonId.value = null
        _transactionDialogError.value = null
    }

    fun isGuest(): Boolean = currentSession.value?.userId == "guest" || currentSession.value?.isLocalOnly == true

    fun checkGuestProtectedAction(): Boolean {
        if (isGuest()) {
            _showGuestAccountRequiredDialog.value = true
            return true
        }
        return false
    }

    private val _snackbarEvent = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvent: SharedFlow<String> = _snackbarEvent.asSharedFlow()

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectPerson(personId: String?) {
        setSelectedPersonId(personId)
    }

    fun openAddPerson() {
        if (checkGuestProtectedAction()) return
        _editingPerson.value = null
        _personDialogError.value = null
        _showAddPersonDialog.value = true
    }

    fun openEditPerson(person: Person) {
        if (checkGuestProtectedAction()) return
        _editingPerson.value = person
        _personDialogError.value = null
        _showAddPersonDialog.value = true
    }

    fun openAddTransaction(personId: String? = null, defaultType: TransactionType = TransactionType.LENT) {
        if (checkGuestProtectedAction()) return
        _editingTransaction.value = null
        _preselectedPersonId.value = personId ?: selectedPersonId.value
        _preselectedTransactionType.value = defaultType
        _transactionDialogError.value = null
        _showAddTransactionDialog.value = true
    }

    fun openEditTransaction(tx: DebtTransaction) {
        if (checkGuestProtectedAction()) return
        _editingTransaction.value = tx
        _preselectedPersonId.value = tx.personId
        _preselectedTransactionType.value = tx.type
        _transactionDialogError.value = null
        _showAddTransactionDialog.value = true
    }

    fun openRecordPayment(txWithRepayments: TransactionWithRepayments) {
        if (checkGuestProtectedAction()) return
        _transactionForPaymentId.value = txWithRepayments.transaction.id
        _repaymentDialogError.value = null
        _showRecordPaymentDialog.value = true
    }

    fun dismissRecordPayment() {
        _showRecordPaymentDialog.value = false
        _transactionForPaymentId.value = null
        _repaymentDialogError.value = null
    }

    fun savePerson(
        firstName: String,
        lastName: String,
        phone: String,
        notes: String,
        onCreated: ((Person) -> Unit)? = null
    ) {
        if (checkGuestProtectedAction()) return
        val current = _editingPerson.value
        val userId = currentSession.value?.userId ?: return
        viewModelScope.launch {
            if (_showAddPersonDialog.value) {
                _personDialogError.value = null
            } else if (_showAddTransactionDialog.value) {
                _transactionDialogError.value = null
            }
            if (current == null) {
                val res = repository.addPerson(userId, firstName, lastName, phone, notes)
                if (res.isSuccess) {
                    _showAddPersonDialog.value = false
                    _personDialogError.value = null
                    res.getOrNull()?.let { created ->
                        onCreated?.invoke(created)
                    }
                    _snackbarEvent.emit(curStrings().snackbarPersonAdded)
                } else {
                    val errorMsg = DebtErrorResolver.resolve(res.exceptionOrNull(), curStrings(), currentLanguage.value)
                    if (_showAddPersonDialog.value) {
                        _personDialogError.value = errorMsg
                    } else if (_showAddTransactionDialog.value) {
                        _transactionDialogError.value = errorMsg
                    } else {
                        _snackbarEvent.emit(errorMsg)
                    }
                }
            } else {
                val res = repository.updatePerson(
                    current.copy(firstName = firstName, lastName = lastName, phoneNumber = phone, notes = notes),
                    userId
                )
                if (res.isSuccess) {
                    _showAddPersonDialog.value = false
                    _editingPerson.value = null
                    _personDialogError.value = null
                    _snackbarEvent.emit(curStrings().snackbarPersonUpdated)
                } else {
                    val errorMsg = DebtErrorResolver.resolve(res.exceptionOrNull(), curStrings(), currentLanguage.value)
                    if (_showAddPersonDialog.value) {
                        _personDialogError.value = errorMsg
                    } else {
                        _snackbarEvent.emit(errorMsg)
                    }
                }
            }
        }
    }

    fun deletePerson(personId: String) {
        if (checkGuestProtectedAction()) return
        val userId = currentSession.value?.userId ?: return
        viewModelScope.launch {
            repository.deletePerson(personId, userId)
            if (selectedPersonId.value == personId) {
                setSelectedPersonId(null)
            }
            _snackbarEvent.emit(curStrings().snackbarPersonDeleted)
        }
    }

    fun deletePeople(personIds: List<String>) {
        if (checkGuestProtectedAction()) return
        val userId = currentSession.value?.userId ?: return
        if (personIds.isEmpty()) return
        viewModelScope.launch {
            repository.deletePeople(personIds, userId)
            if (personIds.contains(selectedPersonId.value)) {
                setSelectedPersonId(null)
            }
            _snackbarEvent.emit(curStrings().snackbarPersonDeleted)
        }
    }

    fun archivePerson(personId: String) {
        if (checkGuestProtectedAction()) return
        val userId = currentSession.value?.userId ?: return
        viewModelScope.launch {
            val res = repository.archivePerson(personId, userId)
            if (res.isSuccess) {
                if (selectedPersonId.value == personId) {
                    setSelectedPersonId(null)
                }
                // TODO: Stage 3 will add dedicated AppStrings keys for archive/restore snackbars
            } else {
                _snackbarEvent.emit(DebtErrorResolver.resolve(res.exceptionOrNull(), curStrings(), currentLanguage.value))
            }
        }
    }

    fun restorePerson(personId: String) {
        if (checkGuestProtectedAction()) return
        val userId = currentSession.value?.userId ?: return
        viewModelScope.launch {
            val res = repository.restorePerson(personId, userId)
            if (res.isSuccess) {
                if (selectedPersonId.value == personId) {
                    setSelectedPersonId(null)
                }
                // TODO: Stage 3 will add dedicated AppStrings keys for archive/restore snackbars
            } else {
                _snackbarEvent.emit(DebtErrorResolver.resolve(res.exceptionOrNull(), curStrings(), currentLanguage.value))
            }
        }
    }

    fun archivePeople(personIds: List<String>) {
        if (checkGuestProtectedAction()) return
        val userId = currentSession.value?.userId ?: return
        if (personIds.isEmpty()) return
        viewModelScope.launch {
            val res = repository.archivePeople(personIds, userId)
            if (res.isSuccess) {
                if (personIds.contains(selectedPersonId.value)) {
                    setSelectedPersonId(null)
                }
                // TODO: Stage 3 will add dedicated AppStrings keys for archive/restore snackbars
            } else {
                _snackbarEvent.emit(DebtErrorResolver.resolve(res.exceptionOrNull(), curStrings(), currentLanguage.value))
            }
        }
    }

    fun restorePeople(personIds: List<String>) {
        if (checkGuestProtectedAction()) return
        val userId = currentSession.value?.userId ?: return
        if (personIds.isEmpty()) return
        viewModelScope.launch {
            val res = repository.restorePeople(personIds, userId)
            if (res.isSuccess) {
                if (personIds.contains(selectedPersonId.value)) {
                    setSelectedPersonId(null)
                }
                // TODO: Stage 3 will add dedicated AppStrings keys for archive/restore snackbars
            } else {
                _snackbarEvent.emit(DebtErrorResolver.resolve(res.exceptionOrNull(), curStrings(), currentLanguage.value))
            }
        }
    }

    fun saveTransaction(
        personId: String,
        personName: String,
        type: TransactionType,
        amount: Double,
        date: Long,
        dueDate: Long?,
        reminderDays: Int?,
        note: String,
        currencyCode: String = "DZD"
    ) {
        if (checkGuestProtectedAction()) return
        if (_isSavingTransaction.value) return
        val current = _editingTransaction.value
        val userId = currentSession.value?.userId ?: return
        _isSavingTransaction.value = true
        _transactionDialogError.value = null
        viewModelScope.launch {
            try {
                if (current == null) {
                    val res = repository.addTransaction(
                        userId = userId,
                        personId = personId,
                        personName = personName,
                        type = type,
                        amount = amount,
                        transactionDate = date,
                        dueDate = dueDate,
                        reminderDaysBefore = reminderDays,
                        note = note,
                        currencyCode = currencyCode
                    )
                    if (res.isSuccess) {
                        _showAddTransactionDialog.value = false
                        _preselectedPersonId.value = null
                        _transactionDialogError.value = null
                        _snackbarEvent.emit(curStrings().snackbarTxRecorded)
                    } else {
                        _transactionDialogError.value = DebtErrorResolver.resolve(
                            res.exceptionOrNull(),
                            curStrings(),
                            currentLanguage.value
                        )
                    }
                } else {
                    val updated = current.copy(
                        personId = personId,
                        type = type,
                        amount = amount,
                        transactionDate = date,
                        dueDate = dueDate,
                        reminderDaysBefore = reminderDays,
                        note = note,
                        currencyCode = currencyCode
                    )
                    val res = repository.updateTransaction(updated, personName, userId)
                    if (res.isSuccess) {
                        _showAddTransactionDialog.value = false
                        _editingTransaction.value = null
                        _preselectedPersonId.value = null
                        _transactionDialogError.value = null
                        _snackbarEvent.emit(curStrings().snackbarTxUpdated)
                    } else {
                        _transactionDialogError.value = DebtErrorResolver.resolve(
                            res.exceptionOrNull(),
                            curStrings(),
                            currentLanguage.value
                        )
                    }
                }
            } finally {
                _isSavingTransaction.value = false
            }
        }
    }

    fun deleteTransaction(transactionId: String) {
        if (checkGuestProtectedAction()) return
        val userId = currentSession.value?.userId ?: return
        viewModelScope.launch {
            val res = repository.deleteTransaction(transactionId, userId)
            if (res.isSuccess) {
                _snackbarEvent.emit(curStrings().snackbarTxDeleted)
            } else {
                _snackbarEvent.emit(
                    DebtErrorResolver.resolve(res.exceptionOrNull(), curStrings(), currentLanguage.value)
                )
            }
        }
    }

    fun saveRepayment(
        transactionId: String,
        personId: String,
        amount: Double,
        date: Long,
        note: String,
        currencyCode: String = "DZD"
    ) {
        if (checkGuestProtectedAction()) return
        if (_isSavingRepayment.value) return
        val userId = currentSession.value?.userId ?: return
        _isSavingRepayment.value = true
        _repaymentDialogError.value = null
        viewModelScope.launch {
            try {
                val res = repository.recordRepayment(
                    userId = userId,
                    transactionId = transactionId,
                    personId = personId,
                    amount = amount,
                    repaymentDate = date,
                    note = note
                )
                if (res.isSuccess) {
                    _showRecordPaymentDialog.value = false
                    _transactionForPaymentId.value = null
                    _repaymentDialogError.value = null
                    _snackbarEvent.emit("${curStrings().snackbarPaymentRecorded} (${Formatters.formatCurrency(amount, currencyCode, currentLanguage.value)})")
                } else {
                    _repaymentDialogError.value = DebtErrorResolver.resolve(
                        res.exceptionOrNull(),
                        curStrings(),
                        currentLanguage.value
                    )
                }
            } finally {
                _isSavingRepayment.value = false
            }
        }
    }

    internal fun onConnectivityRestored() {
        if (appLockManager.isLocked.value) return
        connectivityRetryJob?.cancel()
        connectivityRetryJob = viewModelScope.launch {
            delay(connectivityDebounceMs)
            if (appLockManager.isLocked.value) return@launch
            if (hasEnteredApp && !hasCheckedUpdateOnEnter && syncManager.isNetworkConnected()) {
                hasCheckedUpdateOnEnter = true
                updateManager.checkForUpdate()
            }
            val session = currentSession.value ?: return@launch
            if (session.userId == "guest" || session.isLocalOnly || !session.isEmailVerified) {
                return@launch
            }
            val currentSync = syncManager.syncState.value
            if (currentSync.status == SyncStatus.SYNCING) {
                return@launch
            }
            val isRetryableError = currentSync.status == SyncStatus.ERROR &&
                (currentSync.message as? SyncMessage.Error)?.isRetryable == true
            if (currentSync.message is SyncMessage.DeferredTimeout ||
                currentSync.message is SyncMessage.Offline ||
                isRetryableError
            ) {
                performSync(isManual = false)
            }
        }
    }

    fun syncNow() {
        performSync(isManual = true)
    }

    private fun performSync(isManual: Boolean) {
        val session = currentSession.value ?: return
        if (session.userId == "guest" || session.isLocalOnly) {
            if (isManual) {
                viewModelScope.launch {
                    _snackbarEvent.emit(curStrings().guestSyncUnavailable)
                }
            }
            return
        }
        if (syncNowJob?.isActive == true) return
        syncNowJob = viewModelScope.launch {
            syncManager.syncUserData(session.userId)
            val state = syncManager.syncState.value
            when {
                state.status == SyncStatus.SYNCED -> {
                    repository.purgeOldTombstones(userId = session.userId)
                    if (isManual) {
                        _snackbarEvent.emit(curStrings().successSyncComplete)
                    }
                }
                isManual && state.message is SyncMessage.DeferredTimeout -> {
                    _snackbarEvent.emit(curStrings().snackbarSyncDeferredRetry)
                }
                isManual && state.status == SyncStatus.ERROR -> {
                    _snackbarEvent.emit(String.format(curStrings().errorSyncFailed, state.resolveMessage(curStrings())))
                }
            }
        }
    }

    fun signIn(
        email: String,
        pass: String,
        emitErrorSnackbar: Boolean = true,
        onComplete: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        if (_isAuthLoading.value) return
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                val res = authManager.signInWithEmail(email, pass)
                if (res.isSuccess) {
                    _showAuthDialog.value = false
                    _snackbarEvent.emit("${curStrings().snackbarSignedIn} (${res.getOrNull()?.email})")
                    syncNow()
                    onComplete(true, null)
                } else {
                    val errMsg = AuthErrorResolver.resolve(res.exceptionOrNull(), curStrings(), curStrings().errorSignInFailed)
                    if (emitErrorSnackbar) {
                        _snackbarEvent.emit(errMsg)
                    }
                    onComplete(false, errMsg)
                }
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun signUp(
        email: String,
        pass: String,
        emitErrorSnackbar: Boolean = true,
        onComplete: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        if (_isAuthLoading.value) return
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                val res = authManager.signUpWithEmail(email, pass)
                if (res.isSuccess) {
                    _showAuthDialog.value = false
                    _snackbarEvent.emit(curStrings().verifyEmailSentSuccess)
                    onComplete(true, null)
                } else {
                    val errMsg = AuthErrorResolver.resolve(res.exceptionOrNull(), curStrings(), curStrings().errorSignUpFailed)
                    if (emitErrorSnackbar) {
                        _snackbarEvent.emit(errMsg)
                    }
                    onComplete(false, errMsg)
                }
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun signInWithGoogle(
        emitErrorSnackbar: Boolean = true,
        onComplete: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        if (_isAuthLoading.value) return
        _isAuthLoading.value = true
        viewModelScope.launch {
            try {
                val activityContext = awaitActivityContext() ?: run {
                    val errMsg = curStrings().googleSignInFailed
                    if (emitErrorSnackbar) {
                        _snackbarEvent.emit(errMsg)
                    }
                    onComplete(false, errMsg)
                    return@launch
                }
                val res = authManager.signInWithGoogle(
                    activityContext = activityContext,
                    onConfirmCreateNewAccount = { email ->
                        suspendCancellableCoroutine { cont ->
                            cont.invokeOnCancellation {
                                _unlinkedGooglePrompt.value = null
                            }
                            _unlinkedGooglePrompt.value = UnlinkedGooglePrompt(
                                email = email,
                                onConfirm = {
                                    _unlinkedGooglePrompt.value = null
                                    if (cont.isActive) cont.resume(true)
                                },
                                onCancel = {
                                    _unlinkedGooglePrompt.value = null
                                    if (cont.isActive) cont.resume(false)
                                }
                            )
                        }
                    }
                )
                if (res.isSuccess) {
                    _showAuthDialog.value = false
                    _snackbarEvent.emit("${curStrings().snackbarSignedIn} (${res.getOrNull()?.email})")
                    syncNow()
                    onComplete(true, null)
                } else {
                    val ex = res.exceptionOrNull()
                    val isCancelled = ex is GetCredentialCancellationException ||
                        ex?.cause is GetCredentialCancellationException
                    val errMsg = if (isCancelled) {
                        if (ex?.message == AuthError.ACCOUNT_CREATION_CANCELLED.name) {
                            curStrings().authErrorAccountCreationCancelled
                        } else {
                            curStrings().googleSignInCancelled
                        }
                    } else {
                        AuthErrorResolver.resolve(ex, curStrings(), curStrings().googleSignInFailed)
                    }
                    if (isCancelled) {
                        android.util.Log.i("GoogleAuth", "Google Sign-In cancelled in MainViewModel")
                    } else {
                        android.util.Log.e("GoogleAuth", "Google Sign-In failed in MainViewModel: $errMsg", ex)
                    }
                    if (emitErrorSnackbar) {
                        _snackbarEvent.emit(errMsg)
                    }
                    onComplete(false, errMsg)
                }
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun checkEmailVerification(onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = authManager.checkEmailVerification()
            if (res.isSuccess && res.getOrNull() == true) {
                _snackbarEvent.emit(curStrings().snackbarSignedIn)
                syncNow()
                onComplete(true)
            } else {
                _snackbarEvent.emit(curStrings().verifyEmailNotVerifiedYet)
                onComplete(false)
            }
        }
    }

    fun resendVerificationEmail(onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = authManager.resendVerificationEmail()
            if (res.isSuccess) {
                _snackbarEvent.emit(curStrings().verifyEmailSentSuccess)
                onComplete(true)
            } else {
                _snackbarEvent.emit(
                    AuthErrorResolver.resolve(
                        res.exceptionOrNull(),
                        curStrings(),
                        curStrings().verifyEmailSendFailed
                    )
                )
                onComplete(false)
            }
        }
    }

    fun updateDisplayName(newName: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = authManager.updateDisplayName(newName)
            if (res.isSuccess) {
                _snackbarEvent.emit(curStrings().nameUpdatedSuccess)
                onComplete(true)
            } else {
                _snackbarEvent.emit(
                    AuthErrorResolver.resolve(
                        res.exceptionOrNull(),
                        curStrings(),
                        curStrings().authErrorUnexpected
                    )
                )
                onComplete(false)
            }
        }
    }

    fun skipAuthentication() {
        _showAuthDialog.value = false
        appLockManager.disableForGuest()
        _appLockEnabled.value = false
        refreshAppLockStatus()
        authManager.enterGuestMode()
    }

    val pendingEmail: StateFlow<String?> = authManager.pendingEmail
    val isPendingUnifiedAccountChange: StateFlow<Boolean> = authManager.isPendingUnifiedAccountChange

    private val _showConfirmGoogleLinkDialog = MutableStateFlow(false)
    val showConfirmGoogleLinkDialog: StateFlow<Boolean> = _showConfirmGoogleLinkDialog.asStateFlow()

    private val _confirmGoogleLinkError = MutableStateFlow<String?>(null)
    val confirmGoogleLinkError: StateFlow<String?> = _confirmGoogleLinkError.asStateFlow()

    private val _isLinkingGoogle = MutableStateFlow(false)
    val isLinkingGoogle: StateFlow<Boolean> = _isLinkingGoogle.asStateFlow()

    fun dismissConfirmGoogleLinkDialog() {
        _showConfirmGoogleLinkDialog.value = false
        _confirmGoogleLinkError.value = null
    }

    fun openConfirmGoogleLinkDialog() {
        _confirmGoogleLinkError.value = null
        _showConfirmGoogleLinkDialog.value = true
    }

    val pendingUnifiedEmail: StateFlow<String?> = authManager.pendingUnifiedEmail

    val isGoogleUserState: StateFlow<Boolean> = authManager.isGoogleUserFlow

    val hasPasswordProviderState: StateFlow<Boolean> = authManager.hasPasswordProviderFlow

    fun getPendingUnifiedEmail(): String? = authManager.getPendingUnifiedEmail()

    fun isGoogleUser(): Boolean = authManager.isGoogleUser()

    fun hasPasswordProvider(): Boolean = authManager.hasPasswordProvider()

    private val _unifiedVerificationTick = MutableStateFlow(0)
    val isUnifiedEmailVerified: StateFlow<Boolean> = combine(
        authState,
        currentSession,
        pendingEmail,
        isPendingUnifiedAccountChange,
        _unifiedVerificationTick
    ) { _, _, _, _, _ ->
        authManager.isUnifiedEmailVerified()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = authManager.isUnifiedEmailVerified()
    )

    private fun refreshUnifiedEmailVerified() {
        _unifiedVerificationTick.value += 1
    }

    suspend fun checkUnifiedEmailConfirmed(): Boolean {
        val confirmed = authManager.reloadAndCheckUnifiedEmailConfirmed()
        refreshUnifiedEmailVerified()
        if (confirmed) {
            _confirmGoogleLinkError.value = null
            _showConfirmGoogleLinkDialog.value = true
        }
        return confirmed
    }

    suspend fun startUnifiedAccountChange(
        newEmail: String,
        passwordConfirmation: String,
        context: android.content.Context
    ): Result<com.duyuni.app.data.EmailUpdateResult> {
        val res = authManager.startUnifiedAccountChange(newEmail, passwordConfirmation, context)
        refreshUnifiedEmailVerified()
        if (res.isSuccess) {
            val updateRes = res.getOrNull()
            if (updateRes != null && !updateRes.isVerificationPending) {
                _snackbarEvent.emit(curStrings().successUnifiedChangeLinkSent)
            }
        }
        return res
    }

    fun confirmUnifiedGoogleReplacement() {
        if (_isLinkingGoogle.value) return
        viewModelScope.launch {
            val activityContext = awaitActivityContext() ?: run {
                val err = curStrings().errorUnifiedLinkFailed
                _confirmGoogleLinkError.value = err
                _snackbarEvent.emit(err)
                return@launch
            }
            completeUnifiedGoogleReplacement(activityContext)
        }
    }

    suspend fun completeUnifiedGoogleReplacement(
        context: android.content.Context
    ): Result<Unit> {
        return viewModelScope.async {
            _isLinkingGoogle.value = true
            _confirmGoogleLinkError.value = null
            val res = authManager.completeUnifiedGoogleReplacement(context)
            refreshUnifiedEmailVerified()
            _isLinkingGoogle.value = false
            if (res.isSuccess) {
                _showConfirmGoogleLinkDialog.value = false
                _snackbarEvent.emit(curStrings().successEmailChanged)
            } else {
                val err = AuthErrorResolver.resolve(res.exceptionOrNull(), curStrings(), curStrings().errorUnifiedLinkFailed)
                _confirmGoogleLinkError.value = err
                _snackbarEvent.emit(err)
            }
            res
        }.await()
    }

    fun submitUpdateEmailWithPassword(newEmail: String, currentPassword: String) {
        if (_changeEmailState.value.isLoading) return
        _changeEmailState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val result = updateEmailWithPassword(newEmail, currentPassword)
            if (result.isSuccess) {
                val emailRes = result.getOrNull()
                if (emailRes != null && emailRes.isVerificationPending) {
                    _changeEmailState.value = AccountMutationState(
                        verificationPendingNotice = curStrings().verifyEmailSentSuccess
                    )
                } else {
                    _changeEmailState.value = AccountMutationState(isCompleted = true)
                }
            } else {
                _changeEmailState.value = AccountMutationState(
                    errorMessage = AuthErrorResolver.resolve(
                        result.exceptionOrNull(),
                        curStrings(),
                        curStrings().errorGenericEmail
                    )
                )
            }
        }
    }

    fun submitUpdateEmailWithGoogle(newEmail: String) {
        if (_changeEmailState.value.isLoading) return
        _changeEmailState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val activityContext = awaitActivityContext() ?: run {
                _changeEmailState.value = AccountMutationState(errorMessage = curStrings().errorGenericEmail)
                return@launch
            }
            val result = updateEmailWithGoogle(newEmail, activityContext)
            if (result.isSuccess) {
                val emailRes = result.getOrNull()
                if (emailRes != null && emailRes.isVerificationPending) {
                    _changeEmailState.value = AccountMutationState(
                        verificationPendingNotice = curStrings().verifyEmailSentSuccess
                    )
                } else {
                    _changeEmailState.value = AccountMutationState(isCompleted = true)
                }
            } else {
                _changeEmailState.value = AccountMutationState(
                    errorMessage = AuthErrorResolver.resolve(
                        result.exceptionOrNull(),
                        curStrings(),
                        curStrings().errorGenericEmail
                    )
                )
            }
        }
    }

    fun submitStartUnifiedAccountChange(newEmail: String, currentPassword: String) {
        if (_changeEmailState.value.isLoading) return
        _changeEmailState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val activityContext = awaitActivityContext() ?: run {
                _changeEmailState.value = AccountMutationState(errorMessage = curStrings().errorGenericAccountChange)
                return@launch
            }
            val result = startUnifiedAccountChange(newEmail, currentPassword, activityContext)
            if (result.isSuccess) {
                val emailRes = result.getOrNull()
                if (emailRes != null && emailRes.isVerificationPending) {
                    _changeEmailState.value = AccountMutationState(
                        verificationPendingNotice = curStrings().successEmailVerifiedSent
                    )
                } else {
                    _changeEmailState.value = AccountMutationState(isCompleted = true)
                }
            } else {
                _changeEmailState.value = AccountMutationState(
                    errorMessage = AuthErrorResolver.resolve(
                        result.exceptionOrNull(),
                        curStrings(),
                        curStrings().errorGenericAccountChange
                    )
                )
            }
        }
    }

    fun submitCheckPendingEmailVerification() {
        if (_changeEmailState.value.isLoading) return
        _changeEmailState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val res = checkPendingEmailVerification()
            if (res.isSuccess && res.getOrNull() == true) {
                _changeEmailState.value = AccountMutationState(isCompleted = true)
            } else {
                _changeEmailState.value = AccountMutationState(
                    errorMessage = curStrings().emailChangePendingNotConfirmed
                )
            }
        }
    }

    suspend fun updateEmailWithPassword(newEmail: String, currentPassword: String): Result<com.duyuni.app.data.EmailUpdateResult> {
        return viewModelScope.async {
            val res = authManager.updateEmailWithPassword(newEmail, currentPassword)
            if (res.isSuccess) {
                val updateRes = res.getOrNull()
                if (updateRes != null && !updateRes.isVerificationPending) {
                    _snackbarEvent.emit(curStrings().successEmailUpdated)
                }
            }
            res
        }.await()
    }

    suspend fun updateEmailWithGoogle(newEmail: String, context: android.content.Context): Result<com.duyuni.app.data.EmailUpdateResult> {
        return viewModelScope.async {
            val res = authManager.updateEmailWithGoogle(newEmail, context)
            if (res.isSuccess) {
                val updateRes = res.getOrNull()
                if (updateRes != null && !updateRes.isVerificationPending) {
                    _snackbarEvent.emit(curStrings().successEmailUpdated)
                }
            }
            res
        }.await()
    }

    suspend fun checkPendingEmailVerification(): Result<Boolean> {
        return viewModelScope.async {
            val res = authManager.checkPendingEmailVerification()
            if (res.isSuccess && res.getOrNull() == true) {
                _snackbarEvent.emit(curStrings().successEmailConfirmedAndUpdated)
            }
            res
        }.await()
    }

    fun cancelPendingEmailVerification() {
        authManager.cancelPendingEmailVerification()
        refreshUnifiedEmailVerified()
    }

    fun submitChangePassword(currentPassword: String, newPassword: String) {
        if (_managePasswordState.value.isLoading) return
        _managePasswordState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val result = changePassword(currentPassword, newPassword)
            if (result.isSuccess) {
                _managePasswordState.value = AccountMutationState(isCompleted = true)
            } else {
                _managePasswordState.value = AccountMutationState(
                    errorMessage = AuthErrorResolver.resolve(
                        result.exceptionOrNull(),
                        curStrings(),
                        curStrings().errorGenericPassword
                    )
                )
            }
        }
    }

    fun submitCreatePassword(newPassword: String) {
        if (_managePasswordState.value.isLoading) return
        _managePasswordState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val activityContext = awaitActivityContext() ?: run {
                _managePasswordState.value = AccountMutationState(errorMessage = curStrings().errorGenericPassword)
                return@launch
            }
            val result = createPassword(newPassword, activityContext)
            if (result.isSuccess) {
                _managePasswordState.value = AccountMutationState(isCompleted = true)
            } else {
                _managePasswordState.value = AccountMutationState(
                    errorMessage = AuthErrorResolver.resolve(
                        result.exceptionOrNull(),
                        curStrings(),
                        curStrings().errorGenericPassword
                    )
                )
            }
        }
    }

    suspend fun changePassword(currentPassword: String, newPassword: String): Result<Unit> {
        return viewModelScope.async {
            val res = authManager.changePassword(currentPassword, newPassword)
            if (res.isSuccess) {
                _snackbarEvent.emit(curStrings().successPasswordChanged)
            }
            res
        }.await()
    }

    suspend fun createPassword(newPassword: String, context: android.content.Context): Result<Unit> {
        return viewModelScope.async {
            val res = authManager.createPassword(newPassword, context)
            if (res.isSuccess) {
                _snackbarEvent.emit(curStrings().successPasswordCreated)
            }
            res
        }.await()
    }

    fun submitReplaceGoogleAccount(passwordConfirmation: String) {
        if (_replaceGoogleState.value.isLoading) return
        _replaceGoogleState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val activityContext = awaitActivityContext() ?: run {
                _replaceGoogleState.value = AccountMutationState(errorMessage = curStrings().errorGoogleReplaceFailed)
                return@launch
            }
            val result = replaceGoogleProviderWithNewAccount(passwordConfirmation, activityContext)
            if (result.isSuccess) {
                _replaceGoogleState.value = AccountMutationState(
                    successMessage = curStrings().successGoogleLinked
                )
            } else {
                _replaceGoogleState.value = AccountMutationState(
                    errorMessage = AuthErrorResolver.resolve(
                        result.exceptionOrNull(),
                        curStrings(),
                        curStrings().errorGoogleReplaceFailed
                    )
                )
            }
        }
    }

    suspend fun replaceGoogleProviderWithNewAccount(passwordConfirmation: String, context: android.content.Context): Result<Unit> {
        return viewModelScope.async {
            val res = authManager.replaceGoogleProviderWithNewAccount(passwordConfirmation, context)
            if (res.isSuccess) {
                _snackbarEvent.emit(curStrings().successGoogleLinked)
            } else {
                val err = AuthErrorResolver.resolve(res.exceptionOrNull(), curStrings(), curStrings().errorGoogleReplaceFailed)
                _snackbarEvent.emit(err)
            }
            res
        }.await()
    }

    fun submitDeleteAccountWithPassword(password: String) {
        if (_deleteAccountState.value.isLoading) return
        _deleteAccountState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val result = deleteAccountWithPassword(password)
            if (result.isSuccess) {
                _deleteAccountState.value = AccountMutationState(isCompleted = true)
            } else {
                _deleteAccountState.value = AccountMutationState(
                    errorMessage = AuthErrorResolver.resolve(
                        result.exceptionOrNull(),
                        curStrings(),
                        curStrings().errorGenericDelete
                    )
                )
            }
        }
    }

    fun submitDeleteAccountWithGoogle() {
        if (_deleteAccountState.value.isLoading) return
        _deleteAccountState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val activityContext = awaitActivityContext() ?: run {
                _deleteAccountState.value = AccountMutationState(errorMessage = curStrings().errorGoogleSignInFailed)
                return@launch
            }
            val result = deleteAccountWithGoogle(activityContext)
            if (result.isSuccess) {
                _deleteAccountState.value = AccountMutationState(isCompleted = true)
            } else {
                val ex = result.exceptionOrNull()
                val err = if (ex != null && (ex is GetCredentialCancellationException || ex.javaClass.simpleName.contains("Cancel", ignoreCase = true) || ex.message?.contains("cancel", ignoreCase = true) == true)) {
                    curStrings().errorGoogleSignInCancelled
                } else {
                    AuthErrorResolver.resolve(
                        ex,
                        curStrings(),
                        curStrings().errorGoogleSignInFailed
                    )
                }
                _deleteAccountState.value = AccountMutationState(errorMessage = err)
            }
        }
    }

    private fun extractSessionUserId(state: AuthState): String? = when (state) {
        is AuthState.Authenticated -> state.session.userId
        is AuthState.NeedsEmailVerification -> state.session.userId
        is AuthState.Unauthenticated, is AuthState.Loading -> null
    }

    private fun clearAppLockState() {
        appLockStore.clearAll()
        appLockManager.unlock()
        _appLockEnabled.value = false
        refreshAppLockStatus()
    }

    private fun clearAppLockIfOwnerMismatch(activeUserId: String) {
        if (activeUserId == "guest") {
            clearAppLockState()
            return
        }
        val storedOwner = appLockStore.getOwnerUid()
        if (!storedOwner.isNullOrBlank() && storedOwner != activeUserId) {
            clearAppLockState()
        }
    }

    private fun handleAuthStateTransition(state: AuthState) {
        if (state is AuthState.Loading) return
        val newUid = extractSessionUserId(state)
        val prevUid = lastObservedSessionUserId
        if (newUid == prevUid) {
            if (newUid == null && state is AuthState.Unauthenticated && appLockStore.isEnabled()) {
                clearAppLockState()
            } else if (newUid != null) {
                clearAppLockIfOwnerMismatch(newUid)
            }
            return
        }
        lastObservedSessionUserId = newUid
        if (prevUid != null) {
            clearUiStateOnSessionEnd(forUserId = prevUid)
        }
        if (newUid != null) {
            clearAppLockIfOwnerMismatch(newUid)
            clearedSessionForUserId = null
        }
    }

    private fun clearUiStateOnSessionEnd(forUserId: String? = lastObservedSessionUserId) {
        if (forUserId != null && clearedSessionForUserId == forUserId) {
            return
        }
        syncNowJob?.cancel()
        syncNowJob = null
        connectivityRetryJob?.cancel()
        connectivityRetryJob = null

        _showAddPersonDialog.value = false
        _editingPerson.value = null
        _personDialogError.value = null
        _showAddTransactionDialog.value = false
        _editingTransaction.value = null
        _preselectedPersonId.value = null
        _transactionDialogError.value = null
        _showRecordPaymentDialog.value = false
        _transactionForPaymentId.value = null
        _repaymentDialogError.value = null
        _showGuestAccountRequiredDialog.value = false
        _showConfirmGoogleLinkDialog.value = false
        _confirmGoogleLinkError.value = null
        _isLinkingGoogle.value = false
        _showAppLockRecoveryDialog.value = false
        _showAppLockSetPinDialog.value = false
        _showSettingsDialog.value = false
        _showAuthDialog.value = false

        _searchQuery.value = ""
        _archivedSearchQuery.value = ""
        _unlinkedGooglePrompt.value = null
        setSelectedPersonId(null)
        setPendingNotificationTxId(null)

        resetChangeEmailState()
        resetManagePasswordState()
        resetDeleteAccountState()
        resetReplaceGoogleState()
        resetAppLockRecoveryState()
        syncManager.resetSyncState()

        clearAppLockState()
        clearedSessionForUserId = forUserId
    }

    suspend fun deleteAccountWithPassword(password: String): Result<Unit> {
        return viewModelScope.async {
            val uid = currentSession.value?.userId
            val res = authManager.deleteAccountWithPassword(password) { targetUid ->
                repository.deleteAllUserData(targetUid)
            }
            if (res.isSuccess) {
                clearUiStateOnSessionEnd(forUserId = uid)
                _snackbarEvent.emit(curStrings().successAccountDeleted)
            }
            res
        }.await()
    }

    suspend fun deleteAccountWithGoogle(context: android.content.Context): Result<Unit> {
        return viewModelScope.async {
            val uid = currentSession.value?.userId
            val res = authManager.deleteAccountWithGoogle(context) { targetUid ->
                repository.deleteAllUserData(targetUid)
            }
            if (res.isSuccess) {
                clearUiStateOnSessionEnd(forUserId = uid)
                _snackbarEvent.emit(curStrings().successAccountDeleted)
            }
            res
        }.await()
    }

    fun signOut() {
        val uid = currentSession.value?.userId
        if (com.duyuni.app.BuildConfig.DEBUG) {
            android.util.Log.d("UnifiedFlowLog", "[MainViewModel.signOut] called")
        }
        clearUiStateOnSessionEnd(forUserId = uid)
        viewModelScope.launch {
            if (!uid.isNullOrBlank()) {
                repository.cancelAllRemindersForUser(uid)
            }
            authManager.signOut(cancelReminders = false)
            _snackbarEvent.emit(curStrings().snackbarSignedOut)
        }
    }

    fun refreshAppLockStatus() {
        _appLockEnabled.value = appLockStore.isEnabled()
        _appLockRemainingAttempts.value = maxOf(0, AppLockStore.MAX_FAILED_ATTEMPTS - appLockStore.getFailedAttempts())
        _appLockLockoutUntil.value = appLockStore.getLockoutUntil()
    }

    fun onAppLockPinEntered(pin: String) {
        viewModelScope.launch {
            verifyAppLockPin(pin)
        }
    }

    private val pinVerificationMutex = Mutex()

    suspend fun verifyAppLockPin(pin: String): Boolean = pinVerificationMutex.withLock {
        if (appLockStore.isLockedOut()) {
            refreshAppLockStatus()
            return@withLock false
        }
        val valid = appLockStore.verifyPin(pin)
        if (valid) {
            appLockManager.unlock()
            refreshAppLockStatus()
            true
        } else {
            appLockStore.recordFailedAttempt()
            refreshAppLockStatus()
            false
        }
    }

    fun submitAppLockRecoveryPassword(password: String) {
        if (_appLockRecoveryState.value.isLoading) return
        _appLockRecoveryState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val result = reauthenticateForAppLockRecoveryPassword(password)
            if (result.isSuccess) {
                _appLockRecoveryState.value = AccountMutationState(isCompleted = true)
            } else {
                _appLockRecoveryState.value = AccountMutationState(
                    errorMessage = AuthErrorResolver.resolve(
                        result.exceptionOrNull(),
                        curStrings(),
                        curStrings().appLockRecoveryFailed
                    )
                )
            }
        }
    }

    fun submitAppLockRecoveryGoogle() {
        if (_appLockRecoveryState.value.isLoading) return
        _appLockRecoveryState.value = AccountMutationState(isLoading = true)
        viewModelScope.launch {
            val activityContext = awaitActivityContext() ?: run {
                _appLockRecoveryState.value = AccountMutationState(errorMessage = curStrings().appLockRecoveryFailed)
                return@launch
            }
            val result = reauthenticateForAppLockRecoveryGoogle(activityContext)
            if (result.isSuccess) {
                _appLockRecoveryState.value = AccountMutationState(isCompleted = true)
            } else {
                _appLockRecoveryState.value = AccountMutationState(
                    errorMessage = AuthErrorResolver.resolve(
                        result.exceptionOrNull(),
                        curStrings(),
                        curStrings().appLockRecoveryFailed
                    )
                )
            }
        }
    }

    suspend fun reauthenticateForAppLockRecoveryPassword(password: String): Result<Unit> {
        return viewModelScope.async {
            val result = authManager.reauthenticateWithPassword(password)
            if (result.isSuccess) {
                appLockStore.clearFailedAttempts()
                refreshAppLockStatus()
            }
            result
        }.await()
    }

    suspend fun reauthenticateForAppLockRecoveryGoogle(context: Context): Result<Unit> {
        return viewModelScope.async {
            val result = authManager.reauthenticateWithGoogle(context)
            if (result.isSuccess) {
                appLockStore.clearFailedAttempts()
                refreshAppLockStatus()
            }
            result
        }.await()
    }

    fun setAppLockPin(newPin: String) {
        viewModelScope.launch {
            appLockStore.setPin(newPin, ownerUid = currentSession.value?.userId)
            _appLockEnabled.value = true
            appLockManager.unlock()
            _showAppLockSetPinDialog.value = false
            refreshAppLockStatus()
            _snackbarEvent.emit(curStrings().appLockPinSetSuccess)
        }
    }

    fun disableAppLock() {
        appLockStore.disable()
        appLockManager.unlock()
        _appLockEnabled.value = false
        refreshAppLockStatus()
    }

    override fun onCleared() {
        super.onCleared()
        connectivityRetryJob?.cancel()
        connectivityRetryJob = null
        if (hasRegisteredNetworkCallback) {
            try {
                connectivityManager?.unregisterNetworkCallback(networkCallback)
            } catch (_: Exception) {}
            hasRegisteredNetworkCallback = false
        }
    }

    companion object {
        private const val KEY_SELECTED_PERSON_ID = "selected_person_id"
        private const val KEY_PENDING_NOTIFICATION_TX_ID = "pending_notification_tx_id"
    }
}
