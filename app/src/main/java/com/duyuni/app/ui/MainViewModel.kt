package com.duyuni.app.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.AndroidViewModel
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
import com.duyuni.app.util.Formatters
import kotlinx.coroutines.Job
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
import kotlin.coroutines.resume

class MainViewModel(application: Application) : AndroidViewModel(application) {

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

    val showAppLockRecoveryDialog = MutableStateFlow(false)
    val showAppLockSetPinDialog = MutableStateFlow(false)

    private var syncNowJob: Job? = null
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

    init {
        authManager.reconcileGhostSessionIfNeeded()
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
            updateManager.checkForUpdate()
        }
        viewModelScope.launch {
            try {
                repository.purgeOldTombstones(onlyClean = currentSession.value?.userId != "guest")
            } catch (_: Exception) {}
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

    fun onUserAcceptedUpdate(context: Context) {
        _updateDialogInfo.value = null
        downloadAndInstallUpdate(context)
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

    fun downloadAndInstallUpdate(context: Context) {
        viewModelScope.launch {
            if (!updateManager.canRequestPackageInstalls()) {
                context.startActivity(updateManager.createManageUnknownAppSourcesIntent())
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

    private val _unlinkedGooglePrompt = MutableStateFlow<UnlinkedGooglePrompt?>(null)
    val unlinkedGooglePrompt: StateFlow<UnlinkedGooglePrompt?> = _unlinkedGooglePrompt.asStateFlow()

    private fun curStrings(): com.duyuni.app.util.AppStrings =
        com.duyuni.app.util.AppStringsProvider.get(currentLanguage.value)

    fun setLanguage(langCode: String) {
        com.duyuni.app.util.AppLanguageManager.setLanguage(getApplication(), langCode)
    }

    val searchQuery = MutableStateFlow("")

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

    val archivedSearchQuery = MutableStateFlow("")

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

    private val _selectedPersonId = MutableStateFlow<String?>(null)
    val selectedPersonId: StateFlow<String?> = _selectedPersonId.asStateFlow()

    private val _pendingNotificationTxId = MutableStateFlow<String?>(null)
    val pendingNotificationTxId: StateFlow<String?> = _pendingNotificationTxId.asStateFlow()

    fun openTransactionFromNotification(transactionId: String?) {
        if (!transactionId.isNullOrBlank()) {
            _pendingNotificationTxId.value = transactionId
        }
    }

    suspend fun resolvePendingNotificationNavigation(transactionId: String, userId: String): Boolean {
        val personId = repository.getPersonIdForTransaction(transactionId, userId)
        _pendingNotificationTxId.value = null
        if (personId != null) {
            showSettingsDialog.value = false
            showAuthDialog.value = false
            showAddPersonDialog.value = false
            showAddTransactionDialog.value = false
            showRecordPaymentDialog.value = false
            _selectedPersonId.value = personId
            return true
        }
        return false
    }

    val selectedPersonWithBalance: StateFlow<PersonWithBalance?> = combine(
        _rawPeopleWithBalances,
        _selectedPersonId
    ) { list, id ->
        if (id == null) null else list.find { it.person.id == id }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    // Dialog & UI Sheet states
    var showAddPersonDialog = MutableStateFlow(false)
    var editingPerson = MutableStateFlow<Person?>(null)

    var showAddTransactionDialog = MutableStateFlow(false)
    var preselectedPersonId = MutableStateFlow<String?>(null)
    var preselectedTransactionType = MutableStateFlow(TransactionType.LENT)
    var editingTransaction = MutableStateFlow<DebtTransaction?>(null)

    var showRecordPaymentDialog = MutableStateFlow(false)
    var transactionForPayment = MutableStateFlow<TransactionWithRepayments?>(null)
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

    var showAuthDialog = MutableStateFlow(false)
    var showSettingsDialog = MutableStateFlow(false)
    val showGuestAccountRequiredDialog = MutableStateFlow(false)

    fun isGuest(): Boolean = currentSession.value?.userId == "guest" || currentSession.value?.isLocalOnly == true

    fun checkGuestProtectedAction(): Boolean {
        if (isGuest()) {
            showGuestAccountRequiredDialog.value = true
            return true
        }
        return false
    }

    private val _snackbarEvent = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvent: SharedFlow<String> = _snackbarEvent.asSharedFlow()

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectPerson(personId: String?) {
        _selectedPersonId.value = personId
    }

    fun openAddPerson() {
        if (checkGuestProtectedAction()) return
        editingPerson.value = null
        showAddPersonDialog.value = true
    }

    fun openEditPerson(person: Person) {
        if (checkGuestProtectedAction()) return
        editingPerson.value = person
        showAddPersonDialog.value = true
    }

    fun openAddTransaction(personId: String? = null, defaultType: TransactionType = TransactionType.LENT) {
        if (checkGuestProtectedAction()) return
        editingTransaction.value = null
        preselectedPersonId.value = personId ?: _selectedPersonId.value
        preselectedTransactionType.value = defaultType
        showAddTransactionDialog.value = true
    }

    fun openEditTransaction(tx: DebtTransaction) {
        if (checkGuestProtectedAction()) return
        editingTransaction.value = tx
        preselectedPersonId.value = tx.personId
        preselectedTransactionType.value = tx.type
        showAddTransactionDialog.value = true
    }

    fun openRecordPayment(txWithRepayments: TransactionWithRepayments) {
        if (checkGuestProtectedAction()) return
        transactionForPayment.value = txWithRepayments.copy(
            remainingAmount = maxOf(0.0, txWithRepayments.remainingAmount)
        )
        showRecordPaymentDialog.value = true
    }

    fun savePerson(
        firstName: String,
        lastName: String,
        phone: String,
        notes: String,
        onCreated: ((Person) -> Unit)? = null
    ) {
        if (checkGuestProtectedAction()) return
        val current = editingPerson.value
        val userId = currentSession.value?.userId ?: return
        viewModelScope.launch {
            if (current == null) {
                val res = repository.addPerson(userId, firstName, lastName, phone, notes)
                if (res.isSuccess) {
                    showAddPersonDialog.value = false
                    res.getOrNull()?.let { created ->
                        onCreated?.invoke(created)
                    }
                    _snackbarEvent.emit(curStrings().snackbarPersonAdded)
                } else {
                    _snackbarEvent.emit(res.exceptionOrNull()?.message ?: "Error")
                }
            } else {
                val res = repository.updatePerson(
                    current.copy(firstName = firstName, lastName = lastName, phoneNumber = phone, notes = notes),
                    userId
                )
                if (res.isSuccess) {
                    showAddPersonDialog.value = false
                    editingPerson.value = null
                    _snackbarEvent.emit(curStrings().snackbarPersonUpdated)
                } else {
                    _snackbarEvent.emit(res.exceptionOrNull()?.message ?: "Error")
                }
            }
        }
    }

    fun deletePerson(personId: String) {
        if (checkGuestProtectedAction()) return
        val userId = currentSession.value?.userId ?: return
        viewModelScope.launch {
            repository.deletePerson(personId, userId)
            if (_selectedPersonId.value == personId) {
                _selectedPersonId.value = null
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
            if (personIds.contains(_selectedPersonId.value)) {
                _selectedPersonId.value = null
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
                if (_selectedPersonId.value == personId) {
                    _selectedPersonId.value = null
                }
                // TODO: Stage 3 will add dedicated AppStrings keys for archive/restore snackbars
            } else {
                _snackbarEvent.emit(res.exceptionOrNull()?.message ?: "Error")
            }
        }
    }

    fun restorePerson(personId: String) {
        if (checkGuestProtectedAction()) return
        val userId = currentSession.value?.userId ?: return
        viewModelScope.launch {
            val res = repository.restorePerson(personId, userId)
            if (res.isSuccess) {
                if (_selectedPersonId.value == personId) {
                    _selectedPersonId.value = null
                }
                // TODO: Stage 3 will add dedicated AppStrings keys for archive/restore snackbars
            } else {
                _snackbarEvent.emit(res.exceptionOrNull()?.message ?: "Error")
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
                if (personIds.contains(_selectedPersonId.value)) {
                    _selectedPersonId.value = null
                }
                // TODO: Stage 3 will add dedicated AppStrings keys for archive/restore snackbars
            } else {
                _snackbarEvent.emit(res.exceptionOrNull()?.message ?: "Error")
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
                if (personIds.contains(_selectedPersonId.value)) {
                    _selectedPersonId.value = null
                }
                // TODO: Stage 3 will add dedicated AppStrings keys for archive/restore snackbars
            } else {
                _snackbarEvent.emit(res.exceptionOrNull()?.message ?: "Error")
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
        val current = editingTransaction.value
        val userId = currentSession.value?.userId ?: return
        _isSavingTransaction.value = true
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
                        showAddTransactionDialog.value = false
                        _snackbarEvent.emit(curStrings().snackbarTxRecorded)
                    } else {
                        _snackbarEvent.emit(res.exceptionOrNull()?.message ?: "Error")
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
                        showAddTransactionDialog.value = false
                        editingTransaction.value = null
                        _snackbarEvent.emit(curStrings().snackbarTxUpdated)
                    } else {
                        _snackbarEvent.emit(res.exceptionOrNull()?.message ?: "Error")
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
                _snackbarEvent.emit(res.exceptionOrNull()?.message ?: curStrings().errorTransactionDeleteFailed)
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
                    showRecordPaymentDialog.value = false
                    transactionForPayment.value = null
                    _snackbarEvent.emit("${curStrings().snackbarPaymentRecorded} (${Formatters.formatCurrency(amount, currencyCode, currentLanguage.value)})")
                } else {
                    _snackbarEvent.emit(res.exceptionOrNull()?.message ?: "Error")
                }
            } finally {
                _isSavingRepayment.value = false
            }
        }
    }

    internal fun onConnectivityRestored() {
        viewModelScope.launch {
            val session = currentSession.value ?: return@launch
            if (session.userId == "guest" || session.isLocalOnly || !session.isEmailVerified) {
                return@launch
            }
            val currentSync = syncManager.syncState.value
            if (currentSync.status == SyncStatus.SYNCING) {
                return@launch
            }
            if (currentSync.message is SyncMessage.DeferredTimeout || currentSync.message is SyncMessage.Offline) {
                syncNow()
            }
        }
    }

    fun syncNow() {
        val session = currentSession.value ?: return
        if (session.userId == "guest" || session.isLocalOnly) {
            viewModelScope.launch {
                _snackbarEvent.emit(curStrings().guestSyncUnavailable)
            }
            return
        }
        if (syncNowJob?.isActive == true) return
        syncNowJob = viewModelScope.launch {
            syncManager.syncUserData(session.userId)
            val state = syncManager.syncState.value
            when {
                state.status == SyncStatus.SYNCED -> {
                    repository.purgeOldTombstones()
                    _snackbarEvent.emit(curStrings().successSyncComplete)
                }
                state.message is SyncMessage.DeferredTimeout -> {
                    _snackbarEvent.emit(curStrings().snackbarSyncDeferredRetry)
                }
                state.status == SyncStatus.ERROR -> {
                    _snackbarEvent.emit(String.format(curStrings().errorSyncFailed, state.resolveMessage(curStrings())))
                }
            }
        }
    }

    fun signIn(email: String, pass: String, onComplete: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val res = authManager.signInWithEmail(email, pass)
            if (res.isSuccess) {
                showAuthDialog.value = false
                _snackbarEvent.emit("${curStrings().snackbarSignedIn} (${res.getOrNull()?.email})")
                syncNow()
                onComplete(true, null)
            } else {
                val errMsg = AuthErrorResolver.resolve(res.exceptionOrNull(), curStrings(), curStrings().errorSignInFailed)
                _snackbarEvent.emit(errMsg)
                onComplete(false, errMsg)
            }
        }
    }

    fun signUp(email: String, pass: String, onComplete: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val res = authManager.signUpWithEmail(email, pass)
            if (res.isSuccess) {
                showAuthDialog.value = false
                _snackbarEvent.emit(curStrings().verifyEmailSentSuccess)
                syncNow()
                onComplete(true, null)
            } else {
                val errMsg = AuthErrorResolver.resolve(res.exceptionOrNull(), curStrings(), curStrings().errorSignUpFailed)
                _snackbarEvent.emit(errMsg)
                onComplete(false, errMsg)
            }
        }
    }

    fun signInWithGoogle(context: android.content.Context, onComplete: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val res = authManager.signInWithGoogle(
                activityContext = context,
                onConfirmCreateNewAccount = { email ->
                    suspendCancellableCoroutine { cont ->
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
                showAuthDialog.value = false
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
                _snackbarEvent.emit(errMsg)
                onComplete(false, errMsg)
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
        showAuthDialog.value = false
        authManager.enterGuestMode()
    }

    val pendingEmail: StateFlow<String?> = authManager.pendingEmail
    val isPendingUnifiedAccountChange: StateFlow<Boolean> = authManager.isPendingUnifiedAccountChange

    val showConfirmGoogleLinkDialog = MutableStateFlow(false)
    val confirmGoogleLinkError = MutableStateFlow<String?>(null)
    val isLinkingGoogle = MutableStateFlow(false)

    fun dismissConfirmGoogleLinkDialog() {
        showConfirmGoogleLinkDialog.value = false
        confirmGoogleLinkError.value = null
    }

    fun openConfirmGoogleLinkDialog() {
        confirmGoogleLinkError.value = null
        showConfirmGoogleLinkDialog.value = true
    }

    fun getPendingUnifiedEmail(): String? = authManager.getPendingUnifiedEmail()

    fun isGoogleUser(): Boolean = authManager.isGoogleUser()

    fun hasPasswordProvider(): Boolean = authManager.hasPasswordProvider()

    fun isUnifiedEmailVerified(): Boolean = authManager.isUnifiedEmailVerified()

    suspend fun checkUnifiedEmailConfirmed(): Boolean {
        val confirmed = authManager.reloadAndCheckUnifiedEmailConfirmed()
        if (confirmed) {
            confirmGoogleLinkError.value = null
            showConfirmGoogleLinkDialog.value = true
        }
        return confirmed
    }

    suspend fun checkAndResumeUnifiedAccountChange(
        context: android.content.Context
    ): Result<Boolean> {
        val confirmed = checkUnifiedEmailConfirmed()
        return Result.success(confirmed)
    }

    suspend fun startUnifiedAccountChange(
        newEmail: String,
        passwordConfirmation: String,
        context: android.content.Context
    ): Result<com.duyuni.app.data.EmailUpdateResult> {
        val res = authManager.startUnifiedAccountChange(newEmail, passwordConfirmation, context)
        if (res.isSuccess) {
            val updateRes = res.getOrNull()
            if (updateRes != null && !updateRes.isVerificationPending) {
                _snackbarEvent.emit(curStrings().successUnifiedChangeLinkSent)
            }
        }
        return res
    }

    suspend fun completeUnifiedGoogleReplacement(
        context: android.content.Context
    ): Result<Unit> {
        isLinkingGoogle.value = true
        confirmGoogleLinkError.value = null
        val res = authManager.completeUnifiedGoogleReplacement(context)
        isLinkingGoogle.value = false
        if (res.isSuccess) {
            showConfirmGoogleLinkDialog.value = false
            _snackbarEvent.emit(curStrings().successEmailChanged)
        } else {
            val err = AuthErrorResolver.resolve(res.exceptionOrNull(), curStrings(), curStrings().errorUnifiedLinkFailed)
            confirmGoogleLinkError.value = err
            _snackbarEvent.emit(err)
        }
        return res
    }

    suspend fun updateEmailWithPassword(newEmail: String, currentPassword: String): Result<com.duyuni.app.data.EmailUpdateResult> {
        val res = authManager.updateEmailWithPassword(newEmail, currentPassword)
        if (res.isSuccess) {
            val updateRes = res.getOrNull()
            if (updateRes != null && !updateRes.isVerificationPending) {
                _snackbarEvent.emit(curStrings().successEmailUpdated)
            }
        }
        return res
    }

    suspend fun updateEmailWithGoogle(newEmail: String, context: android.content.Context): Result<com.duyuni.app.data.EmailUpdateResult> {
        val res = authManager.updateEmailWithGoogle(newEmail, context)
        if (res.isSuccess) {
            val updateRes = res.getOrNull()
            if (updateRes != null && !updateRes.isVerificationPending) {
                _snackbarEvent.emit(curStrings().successEmailUpdated)
            }
        }
        return res
    }

    suspend fun checkPendingEmailVerification(): Result<Boolean> {
        val res = authManager.checkPendingEmailVerification()
        if (res.isSuccess && res.getOrNull() == true) {
            _snackbarEvent.emit(curStrings().successEmailConfirmedAndUpdated)
        }
        return res
    }

    fun cancelPendingEmailVerification() {
        authManager.cancelPendingEmailVerification()
    }

    suspend fun changePassword(currentPassword: String, newPassword: String): Result<Unit> {
        val res = authManager.changePassword(currentPassword, newPassword)
        if (res.isSuccess) {
            _snackbarEvent.emit(curStrings().successPasswordChanged)
        }
        return res
    }

    suspend fun createPassword(newPassword: String, context: android.content.Context): Result<Unit> {
        val res = authManager.createPassword(newPassword, context)
        if (res.isSuccess) {
            _snackbarEvent.emit(curStrings().successPasswordCreated)
        }
        return res
    }

    suspend fun replaceGoogleProviderWithNewAccount(passwordConfirmation: String, context: android.content.Context): Result<Unit> {
        val res = authManager.replaceGoogleProviderWithNewAccount(passwordConfirmation, context)
        if (res.isSuccess) {
            _snackbarEvent.emit(curStrings().successGoogleLinked)
        } else {
            val err = AuthErrorResolver.resolve(res.exceptionOrNull(), curStrings(), curStrings().errorGoogleReplaceFailed)
            _snackbarEvent.emit(err)
        }
        return res
    }

    suspend fun deleteAccountWithPassword(password: String): Result<Unit> {
        val res = authManager.deleteAccountWithPassword(password) { uid ->
            repository.deleteAllUserData(uid)
        }
        if (res.isSuccess) {
            appLockStore.clearAll()
            appLockManager.unlock()
            _appLockEnabled.value = false
            refreshAppLockStatus()
            showSettingsDialog.value = false
            _selectedPersonId.value = null
            _snackbarEvent.emit(curStrings().successAccountDeleted)
        }
        return res
    }

    suspend fun deleteAccountWithGoogle(context: android.content.Context): Result<Unit> {
        val res = authManager.deleteAccountWithGoogle(context) { uid ->
            repository.deleteAllUserData(uid)
        }
        if (res.isSuccess) {
            appLockStore.clearAll()
            appLockManager.unlock()
            _appLockEnabled.value = false
            refreshAppLockStatus()
            showSettingsDialog.value = false
            _selectedPersonId.value = null
            _snackbarEvent.emit(curStrings().successAccountDeleted)
        }
        return res
    }

    fun signOut() {
        val uid = currentSession.value?.userId
        if (com.duyuni.app.BuildConfig.DEBUG) {
            android.util.Log.d("UnifiedFlowLog", "[MainViewModel.signOut] called")
        }
        showSettingsDialog.value = false
        showAuthDialog.value = false
        _selectedPersonId.value = null
        _pendingNotificationTxId.value = null
        viewModelScope.launch {
            if (!uid.isNullOrBlank()) {
                repository.cancelAllRemindersForUser(uid)
            }
            authManager.signOut()
            _snackbarEvent.emit(curStrings().snackbarSignedOut)
        }
    }

    fun refreshAppLockStatus() {
        _appLockEnabled.value = appLockStore.isEnabled()
        _appLockRemainingAttempts.value = maxOf(0, AppLockStore.MAX_FAILED_ATTEMPTS - appLockStore.getFailedAttempts())
        _appLockLockoutUntil.value = appLockStore.getLockoutUntil()
    }

    fun verifyAppLockPin(pin: String): Boolean {
        if (appLockStore.isLockedOut()) {
            refreshAppLockStatus()
            return false
        }
        val valid = appLockStore.verifyPin(pin)
        if (valid) {
            appLockManager.unlock()
            refreshAppLockStatus()
            return true
        } else {
            appLockStore.recordFailedAttempt()
            refreshAppLockStatus()
            return false
        }
    }

    suspend fun reauthenticateForAppLockRecoveryPassword(password: String): Result<Unit> {
        val result = authManager.reauthenticateWithPassword(password)
        if (result.isSuccess) {
            appLockStore.clearFailedAttempts()
            refreshAppLockStatus()
        }
        return result
    }

    suspend fun reauthenticateForAppLockRecoveryGoogle(context: Context): Result<Unit> {
        val result = authManager.reauthenticateWithGoogle(context)
        if (result.isSuccess) {
            appLockStore.clearFailedAttempts()
            refreshAppLockStatus()
        }
        return result
    }

    fun setAppLockPin(newPin: String) {
        appLockStore.setPin(newPin)
        _appLockEnabled.value = true
        appLockManager.unlock()
        showAppLockSetPinDialog.value = false
        refreshAppLockStatus()
        viewModelScope.launch {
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
        if (hasRegisteredNetworkCallback) {
            try {
                connectivityManager?.unregisterNetworkCallback(networkCallback)
            } catch (_: Exception) {}
            hasRegisteredNetworkCallback = false
        }
    }
}
