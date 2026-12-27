package com.duyuni.app.data

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import android.util.Log
import android.util.Patterns
import androidx.room.withTransaction
import com.duyuni.app.BuildConfig
import com.duyuni.app.R
import com.duyuni.app.notifications.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class EmailUpdateResult(
    val updatedEmail: String,
    val isVerificationPending: Boolean,
    val pendingEmail: String? = null
)

data class UserSession(
    val userId: String,
    val email: String?,
    val displayName: String?,
    val photoUrl: String? = null,
    val isLocalOnly: Boolean = false,
    val isEmailVerified: Boolean = true
)

sealed interface AuthState {
    data object Loading : AuthState
    data class Authenticated(val session: UserSession) : AuthState
    data class NeedsEmailVerification(val session: UserSession) : AuthState
    data object Unauthenticated : AuthState
}

class AuthManager(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE)

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _currentSession = MutableStateFlow<UserSession?>(null)
    val currentSession: StateFlow<UserSession?> = _currentSession.asStateFlow()

    private val _pendingEmail = MutableStateFlow<String?>(prefs.getString(KEY_PENDING_EMAIL, null))
    val pendingEmail: StateFlow<String?> = _pendingEmail.asStateFlow()

    private val _isGoogleProviderOutOfSync = MutableStateFlow(false)
    val isGoogleProviderOutOfSync: StateFlow<Boolean> = _isGoogleProviderOutOfSync.asStateFlow()

    fun checkGoogleProviderSyncStatus() {
        val user = firebaseAuth?.currentUser
        if (user != null) {
            val userEmail = user.email?.trim()
            val googleProvider = user.providerData.firstOrNull { it.providerId == "google.com" }
            val googleEmail = googleProvider?.email?.trim()
            val isOutOfSync = !userEmail.isNullOrBlank() &&
                    !googleEmail.isNullOrBlank() &&
                    !googleEmail.equals(userEmail, ignoreCase = true)
            _isGoogleProviderOutOfSync.value = isOutOfSync
        } else {
            _isGoogleProviderOutOfSync.value = false
        }
    }

    init {
        // Clean any temporary diagnostic SharedPreferences data that may have been stored
        prefs.edit()
            .remove("key_latest_google_replacement_diagnostic")
            .remove("key_saved_diagnostic_report")
            .remove("key_last_unified_replacement_error")
            .remove("latest_diagnostic_report")
            .remove("diagnostic_report")
            .apply()
    }

    fun getPendingEmail(): String? = prefs.getString(KEY_PENDING_EMAIL, null)

    private fun getDefaultWebClientId(context: Context): String {
        return try {
            val clientId = context.getString(R.string.default_web_client_id).trim()
            if (clientId.isBlank()) {
                throw IllegalStateException("Missing default_web_client_id resource from google-services.json")
            }
            clientId
        } catch (e: Exception) {
            val apkSha1 = logAppSigningSha1(context)
            val errorMessage = buildString {
                appendLine("Type: ${e::class.java.simpleName}")
                appendLine("Message: ${e.message}")
                appendLine("APK SHA-1: $apkSha1")
            }
            Log.e("GoogleAuth", errorMessage, e)
            throw e
        }
    }

    private fun logAppSigningSha1(context: Context): String {
        return try {
            val packageManager = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val packageInfo = packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signingInfo = packageInfo.signingInfo
                if (signingInfo?.hasMultipleSigners() == true) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo?.signingCertificateHistory
                }
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                ).signatures
            }

            if (signatures.isNullOrEmpty()) {
                Log.e("GoogleAuth", "Runtime APK SHA-1: No signing certificates found")
                return "no-certificates"
            }

            val md = MessageDigest.getInstance("SHA-1")
            val sha1List = signatures.map { sig ->
                val digest = md.digest(sig.toByteArray())
                val colonHex = digest.joinToString(":") { "%02X".format(it) }
                val plainLowerHex = digest.joinToString("") { "%02x".format(it) }
                "$colonHex ($plainLowerHex)"
            }
            val result = sha1List.joinToString("; ")
            Log.i("GoogleAuth", "Runtime APK SHA-1: $result")
            result
        } catch (e: Exception) {
            Log.e("GoogleAuth", "Failed to compute runtime APK SHA-1: ${e.message}", e)
            "error:${e.message}"
        }
    }

    fun cancelPendingEmailVerification() {
        clearPendingEmail()
        clearPendingUnifiedAccountChange()
    }

    private fun setPendingEmail(email: String) {
        val clean = email.trim()
        prefs.edit().putString(KEY_PENDING_EMAIL, clean).apply()
        _pendingEmail.value = clean
    }

    private fun clearPendingEmail() {
        prefs.edit().remove(KEY_PENDING_EMAIL).apply()
        _pendingEmail.value = null
    }

    private val KEY_PENDING_UNIFIED_CHANGE = "key_pending_unified_change"
    private val KEY_PENDING_UNIFIED_EMAIL = "key_pending_unified_email"
    private val KEY_PENDING_UNIFIED_ORIGINAL_UID = "key_pending_unified_original_uid"

    private val _isPendingUnifiedAccountChange = MutableStateFlow(prefs.getBoolean(KEY_PENDING_UNIFIED_CHANGE, false))
    val isPendingUnifiedAccountChange: StateFlow<Boolean> = _isPendingUnifiedAccountChange.asStateFlow()

    private val _pendingUnifiedEmail = MutableStateFlow(prefs.getString(KEY_PENDING_UNIFIED_EMAIL, null))
    val pendingUnifiedEmail: StateFlow<String?> = _pendingUnifiedEmail.asStateFlow()

    private val _isGoogleUserFlow = MutableStateFlow(prefs.getBoolean(KEY_IS_GOOGLE_USER, false))
    val isGoogleUserFlow: StateFlow<Boolean> = _isGoogleUserFlow.asStateFlow()

    private val _hasPasswordProviderFlow = MutableStateFlow(
        prefs.getBoolean(KEY_HAS_PASSWORD_PROVIDER, !prefs.getBoolean(KEY_IS_GOOGLE_USER, false))
    )
    val hasPasswordProviderFlow: StateFlow<Boolean> = _hasPasswordProviderFlow.asStateFlow()

    fun refreshAuthProviderFlows() {
        _isGoogleUserFlow.value = isGoogleUser()
        _hasPasswordProviderFlow.value = hasPasswordProvider()
    }

    fun isPendingUnifiedAccountChange(): Boolean = prefs.getBoolean(KEY_PENDING_UNIFIED_CHANGE, false)

    fun getPendingUnifiedEmail(): String? = prefs.getString(KEY_PENDING_UNIFIED_EMAIL, null)

    fun getPendingUnifiedOriginalUid(): String? = prefs.getString(KEY_PENDING_UNIFIED_ORIGINAL_UID, null)

    fun clearPendingUnifiedAccountChange() {
        setPendingUnifiedAccountChange(false)
        prefs.edit()
            .remove(KEY_PENDING_UNIFIED_EMAIL)
            .remove(KEY_PENDING_UNIFIED_ORIGINAL_UID)
            .apply()
        _pendingUnifiedEmail.value = null
    }

    fun isUnifiedEmailVerified(): Boolean {
        if (!isPendingUnifiedAccountChange()) return false
        val target = getPendingUnifiedEmail() ?: getPendingEmail()
        val ops = if (BuildConfig.DEBUG) testFirebaseOps else null
        val currentEmail = (ops?.getCurrentEmail() ?: firebaseAuth?.currentUser?.email ?: _currentSession.value?.email)?.trim()
        val googleProvider = firebaseAuth?.currentUser?.providerData?.firstOrNull { it.providerId == "google.com" }
        val googleEmail = googleProvider?.email?.trim()
        if (!target.isNullOrBlank() && currentEmail != null) {
            return currentEmail.equals(target.trim(), ignoreCase = true)
        }
        return currentEmail != null && !googleEmail.isNullOrBlank() && !currentEmail.equals(googleEmail, ignoreCase = true)
    }

    var lastAuthStateChangeReason: String = "initialized"
        private set

    fun getFirebaseCurrentUserForLogging(): com.google.firebase.auth.FirebaseUser? = firebaseAuth?.currentUser

    suspend fun reloadAndCheckUnifiedEmailConfirmed(): Boolean {
        val isPending = isPendingUnifiedAccountChange()
        val ops = if (BuildConfig.DEBUG) testFirebaseOps else null
        val auth = firebaseAuth
        val user = auth?.currentUser
        val uid = user?.uid ?: _currentSession.value?.userId
        val targetEmail = (getPendingUnifiedEmail() ?: getPendingEmail())?.trim()
        val emailBefore = (ops?.getCurrentEmail() ?: user?.email ?: _currentSession.value?.email)?.trim()
        val isVerifiedBefore = ops?.isEmailVerified() ?: user?.isEmailVerified ?: false

        if (BuildConfig.DEBUG) {
            Log.d("UnifiedFlowLog", "[reloadAndCheckUnifiedEmailConfirmed] isPending=$isPending, targetEmail=${maskEmail(targetEmail)}, userExists=${user != null}, uid=${maskUid(uid)}, emailBefore=${maskEmail(emailBefore)}, isVerifiedBefore=$isVerifiedBefore")
        }

        if (!isPending) return false

        var reloadError: String? = null
        if (ops != null) {
            ops.reloadUser()
        } else if (user != null) {
            try {
                suspendCancellableCoroutine<Unit> { cont ->
                    user.reload()
                        .addOnCompleteListener { task ->
                            if (!task.isSuccessful) {
                                reloadError = "${task.exception?.javaClass?.simpleName}: ${task.exception?.message}"
                            }
                            cont.resume(Unit)
                        }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reloadError = "${e.javaClass.simpleName}: ${e.message}"
                if (BuildConfig.DEBUG) {
                    Log.w("UnifiedFlowLog", "[reloadAndCheckUnifiedEmailConfirmed] User reload threw: $reloadError")
                }
            }
        }
        val refreshedUser = auth?.currentUser ?: user
        val emailAfter = (ops?.getCurrentEmail() ?: refreshedUser?.email)?.trim()
        val isVerifiedAfter = ops?.isEmailVerified() ?: refreshedUser?.isEmailVerified ?: false
        val matched = !targetEmail.isNullOrBlank() && emailAfter != null && emailAfter.equals(targetEmail, ignoreCase = true)

        if (BuildConfig.DEBUG) {
            Log.d("UnifiedFlowLog", "[reloadAndCheckUnifiedEmailConfirmed] reloadError=$reloadError, refreshedUserExists=${refreshedUser != null}, emailAfter=${maskEmail(emailAfter)}, isVerifiedAfter=$isVerifiedAfter, matchedWithTarget=$matched")
        }

        if (!targetEmail.isNullOrBlank() && emailAfter != null) {
            return emailAfter.equals(targetEmail, ignoreCase = true)
        }
        return false
    }

    fun setPendingUnifiedAccountChange(pending: Boolean) {
        prefs.edit().putBoolean(KEY_PENDING_UNIFIED_CHANGE, pending).apply()
        _isPendingUnifiedAccountChange.value = pending
    }

    private val isResumingUnifiedAccountChange = java.util.concurrent.atomic.AtomicBoolean(false)

    internal var unifiedAccountChangeStarter: (suspend (newEmail: String, passwordConfirm: String, activityContext: Context) -> Result<EmailUpdateResult>)? = null
    internal var unifiedAccountChangeCompleter: (suspend (activityContext: Context) -> Result<Unit>)? = null
    internal var testGoogleUnlinker: (suspend () -> Result<Unit>)? = null
    internal var testGoogleLinker: (suspend (credential: com.google.firebase.auth.AuthCredential) -> Result<Unit>)? = null

    internal interface FirebaseGoogleReplacementDelegate {
        suspend fun reloadUser(): Result<Unit> = Result.success(Unit)
        fun getInitialUid(): String = "test_primary_uid"
        fun getInitialEmail(): String? = "new_target@duyuni.com"
        fun getProviderData(): List<Pair<String, String?>> = listOf("password" to "new_target@duyuni.com", "google.com" to "old@gmail.com")
        suspend fun unlinkGoogle(): Result<String /* user instance token */> = Result.success("user_instance_after_unlink")
        suspend fun linkGoogle(credential: com.google.firebase.auth.AuthCredential, onUserInstanceId: String?): Result<Unit> = Result.success(Unit)
        fun getProviderDataAfterLink(): List<Pair<String, String?>> = listOf("password" to "new_target@duyuni.com", "google.com" to "new_target@duyuni.com")
        fun getUidAfterLink(): String = "test_primary_uid"
        fun getEmailAfterLink(): String = "new_target@duyuni.com"
        fun getPhotoUrlAfterLink(): String? = null
    }

    internal var testGoogleReplacementDelegate: FirebaseGoogleReplacementDelegate? = null

    internal interface FirebaseEmailTestOps {
        suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
        suspend fun updateEmail(newEmail: String): Result<Unit> = Result.success(Unit)
        suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> = Result.success(Unit)
        suspend fun reloadUser(): Result<Unit> = Result.success(Unit)
        suspend fun signIn(email: String, pass: String): Result<FirebaseUser?> =
            Result.failure(AuthException(AuthError.SIGN_IN_FAILED))
        fun getCurrentEmail(): String? = null
        fun isEmailVerified(): Boolean = true
    }

    internal var testFirebaseOps: FirebaseEmailTestOps? = null

    private var firebaseAuth: FirebaseAuth? = null
    internal var appDbOverride: AppDatabase? = null
    internal var firestoreDeleter: (suspend (userId: String) -> Result<Unit>)? = null
    internal var authUserDeleter: (suspend (user: FirebaseUser) -> Result<Unit>)? = null
    internal var googleReauthenticator: (suspend (user: FirebaseUser?, context: Context) -> Result<Unit>)? = null
    internal var isGoogleUserOverride: Boolean? = null
    internal var hasPasswordProviderOverride: Boolean? = null
    internal var emailUpdater: (suspend (newEmail: String) -> Result<EmailUpdateResult>)? = null
    internal var passwordUpdater: (suspend (currentPassword: String, newPassword: String) -> Result<Unit>)? = null
    internal var passwordCreator: (suspend (newPassword: String) -> Result<Unit>)? = null
    internal var googleProviderReplacer: (suspend (passwordConfirmation: String, activityContext: Context) -> Result<Unit>)? = null

    @Volatile
    private var isReplacingGoogleProvider = false

    fun isReplacingGoogleProvider(): Boolean = isReplacingGoogleProvider

    @Volatile
    private var isPendingNewGoogleUserConfirmation = false

    fun isPendingNewGoogleUserConfirmation(): Boolean = isPendingNewGoogleUserConfirmation

    internal data class SimulatedGoogleAuthResult(
        val user: FirebaseUser? = null,
        val userId: String = "sim_uid",
        val email: String? = null,
        val displayName: String? = null,
        val photoUrl: String? = null,
        val isNewUser: Boolean,
        val exception: Exception? = null
    )

    internal data class TestGoogleCredential(
        val idToken: String,
        val email: String,
        val displayName: String? = null,
        val photoUrl: String? = null
    )

    internal var googleAuthResultSimulator: (suspend (idToken: String, email: String) -> SimulatedGoogleAuthResult)? = null
    internal var googleCredentialProvider: (suspend (context: Context) -> TestGoogleCredential)? = null
    internal var testUserDeleter: (suspend (user: FirebaseUser) -> Result<Unit>)? = null
    internal var testUserDeleterById: (suspend (userId: String) -> Result<Unit>)? = null
    internal var onProfileCreatedForTesting: ((userId: String, email: String?) -> Unit)? = null
    internal var testRemoteDisplayNamesForTesting: MutableMap<String, String>? = null

    internal suspend fun deleteNewlyCreatedFirebaseUser(user: FirebaseUser): Result<Unit> {
        if (BuildConfig.DEBUG) {
            val testDeleter = testUserDeleter
            if (testDeleter != null) {
                return testDeleter(user)
            }
        }
        return try {
            suspendCancellableCoroutine { cont ->
                user.delete()
                    .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun setSessionForTesting(session: UserSession?) {
        if (!BuildConfig.DEBUG) return
        _currentSession.value = session
        _authState.value = if (session != null) {
            AuthState.Authenticated(session)
        } else {
            AuthState.Unauthenticated
        }
    }

    init {
        try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                firebaseAuth = FirebaseAuth.getInstance()
                firebaseAuth?.addAuthStateListener { auth ->
                    val user = auth.currentUser
                    val isPending = isPendingUnifiedAccountChange()
                    val pEmail = getPendingEmail()
                    if (BuildConfig.DEBUG) {
                        Log.d("UnifiedFlowLog", "[AuthStateListener] fired: userExists=${user != null}, uid=${maskUid(user?.uid)}, email=${maskEmail(user?.email)}, isEmailVerified=${user?.isEmailVerified}, isAnon=${user?.isAnonymous}, isPendingUnified=$isPending, pendingEmail=${maskEmail(pEmail)}, isReplacingGoogle=$isReplacingGoogleProvider")
                    }

                    if (isReplacingGoogleProvider || isPendingNewGoogleUserConfirmation) {
                        if (BuildConfig.DEBUG) {
                            Log.d("UnifiedFlowLog", "[AuthStateListener] Ignored because isReplacingGoogleProvider=$isReplacingGoogleProvider or isPendingNewGoogleUserConfirmation=$isPendingNewGoogleUserConfirmation")
                        }
                        return@addAuthStateListener
                    }
                    val userForSession = auth.currentUser
                    if (userForSession != null && !userForSession.isAnonymous && !userForSession.email.isNullOrBlank()) {
                        val isGoogle = userForSession.providerData.any { it.providerId == "google.com" }
                        val isVerified = isGoogle || userForSession.isEmailVerified

                        // If user completed email verification link for a pending change, reconcile it
                        val pending = getPendingEmail()
                        if (!pending.isNullOrBlank() && userForSession.email?.trim().equals(pending.trim(), ignoreCase = true)) {
                            if (!isPendingUnifiedAccountChange()) {
                                clearPendingEmail()
                            }
                            syncEmailToFirestore(userForSession.uid, userForSession.email!!)
                        }

                        val cachedCustomName = prefs.getString("custom_display_name_${userForSession.uid}", null)?.takeIf { it.isNotBlank() }
                        val savedCustomName = cachedCustomName ?: prefs.getString(KEY_DISPLAY_NAME, null)
                        val effectiveDisplayName = savedCustomName?.takeIf { it.isNotBlank() }
                            ?: userForSession.displayName
                            ?: userForSession.email?.substringBefore('@')
                        val cachedPhoto = prefs.getString("google_photo_url_${userForSession.uid}", null)
                        val googleProviderPhoto = userForSession.providerData.firstOrNull { it.providerId == "google.com" }?.photoUrl?.toString()
                        val effectivePhotoUrl = prefs.getString(KEY_PHOTO_URL, null)
                            ?: cachedPhoto
                            ?: googleProviderPhoto
                            ?: userForSession.photoUrl?.toString()
                        val session = UserSession(
                            userId = userForSession.uid,
                            email = userForSession.email,
                            displayName = effectiveDisplayName,
                            photoUrl = effectivePhotoUrl,
                            isLocalOnly = false,
                            isEmailVerified = isVerified
                        )
                        saveSession(session, isGoogle)
                        _currentSession.value = session
                        if (isVerified) {
                            lastAuthStateChangeReason = "AuthStateListener: user authenticated and verified (email=${maskEmail(userForSession.email)})"
                            if (BuildConfig.DEBUG) {
                                Log.d("UnifiedFlowLog", "[AuthStateListener] Setting AuthState.Authenticated")
                            }
                            _authState.value = AuthState.Authenticated(session)
                        } else {
                            lastAuthStateChangeReason = "AuthStateListener: user exists but isEmailVerified is false (email=${maskEmail(userForSession.email)})"
                            if (BuildConfig.DEBUG) {
                                Log.d("UnifiedFlowLog", "[AuthStateListener] Setting AuthState.NeedsEmailVerification")
                            }
                            _authState.value = AuthState.NeedsEmailVerification(session)
                        }
                    } else {
                        if (isGuestMode() || isReplacingGoogleProvider || isPendingNewGoogleUserConfirmation) {
                            if (BuildConfig.DEBUG) {
                                Log.d("UnifiedFlowLog", "[AuthStateListener] Ignoring null/anonymous user (isGuest=${isGuestMode()}, isReplacingGoogle=$isReplacingGoogleProvider, isPendingNewGoogleUserConfirmation=$isPendingNewGoogleUserConfirmation)")
                            }
                            return@addAuthStateListener
                        }
                        val reason = "AuthStateListener: user is null or anonymous (userExists=${userForSession != null})"
                        lastAuthStateChangeReason = reason
                        if (BuildConfig.DEBUG) {
                            Log.d("UnifiedFlowLog", "[AuthStateListener] Setting AuthState.Unauthenticated ($reason)")
                        }
                        clearSession()
                        _currentSession.value = null
                        _authState.value = AuthState.Unauthenticated
                    }
                }
            } else {
                Log.e("AuthManager", "FirebaseApp is not initialized; FirebaseAuth is unavailable.")
            }
        } catch (e: Exception) {
            Log.e("AuthManager", "Failed to initialize FirebaseAuth: ${e.message}", e)
        }

        val existing = loadExistingSession()
        if (existing != null) {
            _currentSession.value = existing
            if (existing.isEmailVerified) {
                lastAuthStateChangeReason = "init: existing session verified (email=${maskEmail(existing.email)})"
                _authState.value = AuthState.Authenticated(existing)
            } else {
                lastAuthStateChangeReason = "init: existing session unverified (email=${maskEmail(existing.email)})"
                _authState.value = AuthState.NeedsEmailVerification(existing)
            }
        } else {
            lastAuthStateChangeReason = "init: no existing session found"
            _currentSession.value = null
            _authState.value = AuthState.Unauthenticated
        }
    }

    internal var enforceFirebaseSessionCheckOverride: Boolean? = null

    internal fun reloadSessionForTesting() {
        if (!BuildConfig.DEBUG) return
        val existing = loadExistingSession()
        if (existing != null) {
            _currentSession.value = existing
            _authState.value = if (existing.isEmailVerified) {
                AuthState.Authenticated(existing)
            } else {
                AuthState.NeedsEmailVerification(existing)
            }
        } else {
            _currentSession.value = null
            _authState.value = AuthState.Unauthenticated
        }
    }

    fun reconcileGhostSessionIfNeeded() {
        if (isReplacingGoogleProvider || isPendingNewGoogleUserConfirmation) return
        val activeFirebaseAuth = firebaseAuth
        val shouldEnforce = activeFirebaseAuth != null || (BuildConfig.DEBUG && enforceFirebaseSessionCheckOverride == true)
        if (!shouldEnforce) return

        val user = activeFirebaseAuth?.currentUser
        if (user == null || user.isAnonymous || user.email.isNullOrBlank()) {
            val hasPrefsSession = !prefs.getString(KEY_USER_ID, null).isNullOrBlank() ||
                !prefs.getString(KEY_EMAIL, null).isNullOrBlank()
            val hasMemorySession = _currentSession.value != null && !isGuestMode()
            if (hasPrefsSession || hasMemorySession) {
                val ghostUid = (_currentSession.value?.userId?.takeIf { it.isNotBlank() && it != "guest" }
                    ?: prefs.getString(KEY_USER_ID, null)?.takeIf { it.isNotBlank() && it != "guest" })
                Log.w("AuthManager", "Detected ghost session without active FirebaseAuth user; forcing local sign-out.")
                if (!ghostUid.isNullOrBlank()) {
                    cancelRemindersForUserAsync(ghostUid, "ghost session")
                }
                try {
                    activeFirebaseAuth?.signOut()
                } catch (_: Exception) {}
                clearSession()
                _currentSession.value = null
                _authState.value = AuthState.Unauthenticated
            }
        }
    }

    private fun loadExistingSession(): UserSession? {
        val activeFirebaseAuth = firebaseAuth
        val shouldEnforceFirebaseSession =
            activeFirebaseAuth != null || (BuildConfig.DEBUG && enforceFirebaseSessionCheckOverride == true)

        // 1. Check official Firebase Auth session if available
        if (shouldEnforceFirebaseSession) {
            val user = activeFirebaseAuth?.currentUser
            if (BuildConfig.DEBUG) {
                Log.d("UnifiedFlowLog", "[loadExistingSession] firebaseAuth.currentUser exists=${user != null}, uid=${maskUid(user?.uid)}, email=${maskEmail(user?.email)}")
            }
            if (user != null && !user.isAnonymous && !user.email.isNullOrBlank()) {
                val isGoogle = user.providerData.any { it.providerId == "google.com" }
                val isVerified = isGoogle || user.isEmailVerified
                val cachedCustomName = prefs.getString("custom_display_name_${user.uid}", null)?.takeIf { it.isNotBlank() }
                val savedCustomName = cachedCustomName ?: prefs.getString(KEY_DISPLAY_NAME, null)
                val effectiveDisplayName = savedCustomName?.takeIf { it.isNotBlank() }
                    ?: user.displayName
                    ?: user.email?.substringBefore('@')
                val cachedPhoto = prefs.getString("google_photo_url_${user.uid}", null)
                val googleProviderPhoto = user.providerData.firstOrNull { it.providerId == "google.com" }?.photoUrl?.toString()
                val effectivePhotoUrl = prefs.getString(KEY_PHOTO_URL, null)
                    ?: cachedPhoto
                    ?: googleProviderPhoto
                    ?: user.photoUrl?.toString()
                val session = UserSession(
                    userId = user.uid,
                    email = user.email,
                    displayName = effectiveDisplayName,
                    photoUrl = effectivePhotoUrl,
                    isLocalOnly = false,
                    isEmailVerified = isVerified
                )
                saveSession(session)
                return session
            }

            // Firebase Auth is active, yet currentUser is null/anonymous/invalid -> force local sign-out & clear ghost session
            val hadSavedSession = !prefs.getString(KEY_USER_ID, null).isNullOrBlank() ||
                !prefs.getString(KEY_EMAIL, null).isNullOrBlank()
            if (hadSavedSession) {
                Log.w("AuthManager", "FirebaseAuth currentUser is null while SharedPreferences holds a saved session; clearing ghost session.")
                try {
                    activeFirebaseAuth?.signOut()
                } catch (_: Exception) {}
                clearSession()
            }
            return null
        }

        // 2. Fallback to saved session in SharedPreferences only when FirebaseAuth is unavailable (e.g. unit tests)
        val savedUserId = prefs.getString(KEY_USER_ID, null)
        val savedEmail = prefs.getString(KEY_EMAIL, null)
        if (BuildConfig.DEBUG) {
            Log.d("UnifiedFlowLog", "[loadExistingSession] prefs: savedUserId=${maskUid(savedUserId)}, savedEmail=${maskEmail(savedEmail)}")
        }
        // Must be a real authenticated account with email
        if (!savedUserId.isNullOrBlank() && !savedEmail.isNullOrBlank()) {
            val savedDisplayName = prefs.getString(KEY_DISPLAY_NAME, savedEmail.substringBefore('@'))
            val savedPhotoUrl = prefs.getString(KEY_PHOTO_URL, null)
            val isVerified = prefs.getBoolean(KEY_IS_EMAIL_VERIFIED, true)
            return UserSession(
                userId = savedUserId,
                email = savedEmail,
                displayName = savedDisplayName,
                photoUrl = savedPhotoUrl,
                isLocalOnly = false,
                isEmailVerified = isVerified
            )
        }

        if (BuildConfig.DEBUG) {
            Log.d("UnifiedFlowLog", "[loadExistingSession] No session found, calling clearSession()")
        }
        clearSession()
        return null
    }

    private fun saveSession(session: UserSession, isGoogle: Boolean? = null) {
        val googleFlag = isGoogle ?: isGoogleUser()
        val hasPassword = firebaseAuth?.currentUser?.providerData?.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
            ?: (!googleFlag)
        prefs.edit()
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_DISPLAY_NAME, session.displayName)
            .putString(KEY_PHOTO_URL, session.photoUrl)
            .putBoolean(KEY_IS_LOCAL, false)
            .putBoolean(KEY_IS_EMAIL_VERIFIED, session.isEmailVerified)
            .putBoolean(KEY_IS_GOOGLE_USER, googleFlag)
            .putBoolean(KEY_HAS_PASSWORD_PROVIDER, hasPassword)
            .apply()
        _isGoogleUserFlow.value = googleFlag
        _hasPasswordProviderFlow.value = hasPassword
    }

    private fun clearSession(forceClearPendingUnified: Boolean = false) {
        val caller = Exception().stackTrace.getOrNull(1)?.let { "${it.className}.${it.methodName}:${it.lineNumber}" } ?: "unknown"
        if (BuildConfig.DEBUG) {
            Log.d("UnifiedFlowLog", "[clearSession] caller=$caller, pendingEmailBefore=${maskEmail(getPendingEmail())}, isPendingUnifiedBefore=${isPendingUnifiedAccountChange()}, forceClearPendingUnified=$forceClearPendingUnified")
        }
        val activeUid = prefs.getString(KEY_USER_ID, null)
            ?: _currentSession.value?.userId
            ?: firebaseAuth?.currentUser?.uid
        val isPending = isPendingUnifiedAccountChange()
        val editor = prefs.edit()
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_DISPLAY_NAME)
            .remove(KEY_PHOTO_URL)
            .remove(KEY_IS_LOCAL)
            .remove(KEY_IS_EMAIL_VERIFIED)
            .remove(KEY_IS_GOOGLE_USER)
            .remove(KEY_HAS_PASSWORD_PROVIDER)

        if (!activeUid.isNullOrBlank()) {
            editor.remove("google_photo_url_$activeUid")
            editor.remove("custom_display_name_$activeUid")
        }

        if (!isPending || forceClearPendingUnified) {
            prefs.all.keys
                .filter { it.startsWith("google_photo_url_") || it.startsWith("custom_display_name_") }
                .forEach { editor.remove(it) }
            editor.remove(KEY_PENDING_EMAIL)
            editor.remove(KEY_PENDING_UNIFIED_CHANGE)
            editor.remove(KEY_PENDING_UNIFIED_EMAIL)
            editor.remove(KEY_PENDING_UNIFIED_ORIGINAL_UID)
            _pendingEmail.value = null
            _isPendingUnifiedAccountChange.value = false
            _pendingUnifiedEmail.value = null
        }
        editor.commit()
        refreshAuthProviderFlows()
    }

    private suspend fun updateFirebaseUserPhoto(photoUrl: String?) {
        if (photoUrl.isNullOrBlank()) return
        try {
            val user = firebaseAuth?.currentUser ?: return
            val profileUpdates = UserProfileChangeRequest.Builder()
                .setPhotoUri(Uri.parse(photoUrl))
                .build()
            suspendCancellableCoroutine<Unit> { cont ->
                user.updateProfile(profileUpdates)
                    .addOnSuccessListener { cont.resume(Unit) }
                    .addOnFailureListener {
                        Log.w("AuthManager", "Could not update Firebase user photo: ${it.message}")
                        cont.resume(Unit)
                    }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AuthManager", "Error updating Firebase user photo: ${e.message}")
        }
    }

    private suspend fun syncUserProfileWithFirestore(
        userId: String,
        email: String?,
        providerDisplayName: String?,
        providerPhotoUrl: String?,
        isVerified: Boolean
    ): UserSession {
        val cachedCustomName = prefs.getString("custom_display_name_$userId", null)?.takeIf { it.isNotBlank() }
        var effectiveDisplayName = cachedCustomName ?: prefs.getString(KEY_DISPLAY_NAME, null)?.takeIf { it.isNotBlank() }
        val cachedPhoto = prefs.getString("google_photo_url_$userId", null)
        var effectivePhotoUrl = prefs.getString(KEY_PHOTO_URL, null) ?: cachedPhoto

        if (effectiveDisplayName == null) {
            effectiveDisplayName = providerDisplayName?.takeIf { it.isNotBlank() }
                ?: email?.substringBefore('@')
                ?: "User"
        }

        // If a Google or provider profile photo URL changes and a new valid URL is available, synchronize it
        if (!providerPhotoUrl.isNullOrBlank()) {
            effectivePhotoUrl = providerPhotoUrl
        }

        try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                val db = FirebaseFirestore.getInstance()
                val docRef = db.collection("users").document(userId)

                val snapshot = withTimeoutOrNull(10_000L) {
                    suspendCancellableCoroutine { cont ->
                        docRef.get()
                            .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                    }
                }
                if (snapshot == null) {
                    Log.w("AuthManager", "User profile fetch returned null or timed out; continuing locally")
                }

                if (snapshot != null && snapshot.exists()) {
                    val remoteDisplayName = snapshot.getString("displayName")
                    // If user previously set a custom Duyuni display name, preserve it
                    if (!remoteDisplayName.isNullOrBlank()) {
                        effectiveDisplayName = remoteDisplayName
                        prefs.edit().putString("custom_display_name_$userId", remoteDisplayName).apply()
                    }
                    val remotePhotoUrl = snapshot.getString("photoUrl")
                    if (providerPhotoUrl.isNullOrBlank() && !remotePhotoUrl.isNullOrBlank()) {
                        effectivePhotoUrl = remotePhotoUrl
                        prefs.edit().putString("google_photo_url_$userId", remotePhotoUrl).apply()
                    }
                }

                val profileData = mutableMapOf<String, Any>(
                    "userId" to userId,
                    "email" to (email ?: ""),
                    "displayName" to effectiveDisplayName,
                    "updatedAt" to System.currentTimeMillis()
                )
                if (!effectivePhotoUrl.isNullOrBlank()) {
                    profileData["photoUrl"] = effectivePhotoUrl
                }
                if (snapshot == null || !snapshot.exists()) {
                    profileData["createdAt"] = System.currentTimeMillis()
                }

                val writeCompleted = withTimeoutOrNull(10_000L) {
                    suspendCancellableCoroutine<Unit> { cont ->
                        docRef.set(profileData, SetOptions.merge())
                            .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                            .addOnFailureListener { e ->
                                Log.w("AuthManager", "Error storing user profile to Firestore: ${e.message}")
                                if (cont.isActive) cont.resume(Unit)
                            }
                    }
                    true
                } ?: false
                if (!writeCompleted) {
                    Log.w("AuthManager", "Timed out storing user profile to Firestore after 10s; continuing locally")
                }
            } else if (BuildConfig.DEBUG) {
                val simulatedRemoteName = testRemoteDisplayNamesForTesting?.get(userId)?.takeIf { it.isNotBlank() }
                if (simulatedRemoteName != null) {
                    effectiveDisplayName = simulatedRemoteName
                    prefs.edit().putString("custom_display_name_$userId", simulatedRemoteName).apply()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AuthManager", "Could not sync user profile to Firestore: ${e.message}")
        }

        if (!effectivePhotoUrl.isNullOrBlank()) {
            updateFirebaseUserPhoto(effectivePhotoUrl)
            prefs.edit().putString("google_photo_url_$userId", effectivePhotoUrl).apply()
        }

        val session = UserSession(
            userId = userId,
            email = email,
            displayName = effectiveDisplayName,
            photoUrl = effectivePhotoUrl,
            isLocalOnly = false,
            isEmailVerified = isVerified
        )
        saveSession(session)
        if (BuildConfig.DEBUG) {
            onProfileCreatedForTesting?.invoke(userId, email)
        }
        return session
    }

    suspend fun signInWithEmail(email: String, pass: String): Result<UserSession> {
        if (BuildConfig.DEBUG) {
            val ops = testFirebaseOps
            if (ops != null) {
            val res = ops.signIn(email.trim(), pass)
            if (res.isSuccess) {
                val user = res.getOrNull()
                val currentEmail = ops.getCurrentEmail() ?: user?.email ?: email.trim()
                val isVerified = ops.isEmailVerified()
                val session = UserSession(
                    userId = user?.uid ?: "test_uid",
                    email = currentEmail,
                    displayName = user?.displayName ?: currentEmail.substringBefore('@'),
                    photoUrl = null,
                    isLocalOnly = false,
                    isEmailVerified = isVerified
                )
                saveSession(session)
                _currentSession.value = session
                if (isVerified) {
                    _authState.value = AuthState.Authenticated(session)
                } else {
                    _authState.value = AuthState.NeedsEmailVerification(session)
                }
                return Result.success(session)
            } else {
                return Result.failure(res.exceptionOrNull() ?: AuthException(AuthError.SIGN_IN_FAILED))
            }
            }
        }

        val auth = firebaseAuth
            ?: return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        return try {
                val task = auth.signInWithEmailAndPassword(email.trim(), pass)
                val user = suspendCancellableCoroutine<FirebaseUser?> { cont ->
                    task.addOnSuccessListener { authResult ->
                        cont.resume(authResult.user)
                    }.addOnFailureListener { exc ->
                        cont.resumeWith(Result.failure(exc))
                    }
                } ?: throw AuthException(AuthError.USER_NOT_FOUND)

                val isGoogle = user.providerData.any { it.providerId == "google.com" }
                val isVerified = isGoogle || user.isEmailVerified

                val cachedPhoto = prefs.getString("google_photo_url_${user.uid}", null)
                val providerPhoto = user.providerData.firstOrNull { it.providerId == "google.com" }?.photoUrl?.toString()
                    ?: cachedPhoto
                    ?: user.photoUrl?.toString()

                val session = syncUserProfileWithFirestore(
                    userId = user.uid,
                    email = user.email,
                    providerDisplayName = user.displayName,
                    providerPhotoUrl = providerPhoto,
                    isVerified = isVerified
                )
                _currentSession.value = session
                if (isVerified) {
                    _authState.value = AuthState.Authenticated(session)
                } else {
                    _authState.value = AuthState.NeedsEmailVerification(session)
                }
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signUpWithEmail(email: String, pass: String): Result<UserSession> {
        val auth = firebaseAuth
            ?: return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        return try {
                val task = auth.createUserWithEmailAndPassword(email.trim(), pass)
                val user = suspendCancellableCoroutine<FirebaseUser?> { cont ->
                    task.addOnSuccessListener { authResult ->
                        cont.resume(authResult.user)
                    }.addOnFailureListener { exc ->
                        cont.resumeWith(Result.failure(exc))
                    }
                } ?: throw AuthException(AuthError.ACCOUNT_CREATION_FAILED)

                // Immediately send verification email
                try {
                    suspendCancellableCoroutine<Unit> { cont ->
                        user.sendEmailVerification()
                            .addOnSuccessListener { cont.resume(Unit) }
                            .addOnFailureListener { _ -> cont.resume(Unit) }
                    }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {}

                val session = syncUserProfileWithFirestore(
                    userId = user.uid,
                    email = user.email,
                    providerDisplayName = user.displayName,
                    providerPhotoUrl = null,
                    isVerified = false
                )
                _currentSession.value = session
                _authState.value = AuthState.NeedsEmailVerification(session)
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkEmailVerification(): Result<Boolean> {
        val auth = firebaseAuth
        if (auth != null) {
            val user = auth.currentUser
            if (user != null) {
                return try {
                    suspendCancellableCoroutine<Unit> { cont ->
                        user.reload()
                            .addOnSuccessListener { cont.resume(Unit) }
                            .addOnFailureListener { e -> cont.resumeWith(Result.failure(e)) }
                    }
                    val isGoogle = user.providerData.any { it.providerId == "google.com" }
                    val isVerified = isGoogle || user.isEmailVerified

                    // Check if pending email got confirmed on this reload
                    val pending = getPendingEmail()
                    if (!pending.isNullOrBlank() && user.email?.trim().equals(pending.trim(), ignoreCase = true)) {
                        clearPendingEmail()
                        syncEmailToFirestore(user.uid, user.email!!)
                    }

                    if (isVerified) {
                        val session = UserSession(
                            userId = user.uid,
                            email = user.email,
                            displayName = user.displayName ?: user.email?.substringBefore('@'),
                            isLocalOnly = false,
                            isEmailVerified = true
                        )
                        saveSession(session)
                        _currentSession.value = session
                        _authState.value = AuthState.Authenticated(session)
                        Result.success(true)
                    } else {
                        Result.success(false)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }

        val isVerified = prefs.getBoolean(KEY_IS_EMAIL_VERIFIED, false)
        if (isVerified) {
            val curr = _currentSession.value
            if (curr != null) {
                val updated = curr.copy(isEmailVerified = true)
                saveSession(updated)
                _currentSession.value = updated
                _authState.value = AuthState.Authenticated(updated)
                return Result.success(true)
            }
        }
        return Result.success(false)
    }

    suspend fun resendVerificationEmail(): Result<Unit> {
        val auth = firebaseAuth
            ?: return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        val user = auth.currentUser
            ?: return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        return try {
            suspendCancellableCoroutine { cont ->
                user.sendEmailVerification()
                    .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                    .addOnFailureListener { e -> cont.resume(Result.failure(e)) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private data class ExtractedGoogleCredential(
        val idToken: String,
        val email: String,
        val displayName: String,
        val photoUri: String?
    )

    suspend fun signInWithGoogle(
        activityContext: Context,
        onConfirmCreateNewAccount: (suspend (email: String) -> Boolean)? = null
    ): Result<UserSession> {
        return try {
            val customCredProvider = if (BuildConfig.DEBUG) googleCredentialProvider else null
            val extracted = if (customCredProvider != null) {
                val cred = customCredProvider(activityContext)
                val cleanEmail = cred.email.trim()
                ExtractedGoogleCredential(
                    idToken = cred.idToken,
                    email = cleanEmail,
                    displayName = cred.displayName ?: cleanEmail.substringBefore('@'),
                    photoUri = cred.photoUrl
                )
            } else {
                val credentialManager = CredentialManager.create(activityContext)
                val webClientId = getDefaultWebClientId(activityContext)

                val googleIdOptionBuilder = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setAutoSelectEnabled(false)
                    .setServerClientId(webClientId)

                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOptionBuilder.build())
                    .build()

                val response = try {
                    credentialManager.getCredential(activityContext, request)
                } catch (e: GetCredentialCancellationException) {
                    return Result.failure(e)
                } catch (e: GetCredentialException) {
                    val apkSha1 = logAppSigningSha1(activityContext)
                    val errorMessage = buildString {
                        appendLine("Type: ${e::class.java.simpleName}")
                        appendLine("CredentialType: ${e.type}")
                        appendLine("Message: ${e.message}")
                        appendLine("WebClientId: $webClientId")
                        appendLine("APK SHA-1: $apkSha1")
                    }
                    Log.e("GoogleAuth", errorMessage, e)
                    return Result.failure(AuthException(AuthError.GOOGLE_SIGN_IN_FAILED, cause = e))
                }
                val credential = response.credential

                if (credential !is CustomCredential ||
                    credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    return Result.failure(AuthException(AuthError.UNSUPPORTED_CREDENTIAL_TYPE, detail = credential.type))
                }

                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val cleanEmail = googleIdTokenCredential.id.trim()
                ExtractedGoogleCredential(
                    idToken = googleIdTokenCredential.idToken,
                    email = cleanEmail,
                    displayName = googleIdTokenCredential.displayName ?: cleanEmail.substringBefore('@'),
                    photoUri = googleIdTokenCredential.profilePictureUri?.toString()
                )
            }

            val idToken = extracted.idToken
            val email = extracted.email
            val googleDisplayName = extracted.displayName
            val googlePhotoUri = extracted.photoUri

            val auth = firebaseAuth
            val sim = if (BuildConfig.DEBUG) googleAuthResultSimulator?.invoke(idToken, email) else null

            if (BuildConfig.DEBUG && sim != null) {
                if (sim.exception != null) {
                    return Result.failure(sim.exception)
                }
                val targetUid = sim.user?.uid ?: sim.userId
                val targetEmail = sim.user?.email ?: sim.email ?: email
                val targetDisplayName = sim.user?.displayName ?: sim.displayName ?: googleDisplayName
                val targetPhotoUrl = googlePhotoUri
                    ?: sim.user?.providerData?.firstOrNull { it.providerId == "google.com" }?.photoUrl?.toString()
                    ?: sim.photoUrl
                    ?: prefs.getString("google_photo_url_$targetUid", null)
                    ?: sim.user?.photoUrl?.toString()
                val isNewUser = sim.isNewUser

                if (isNewUser && onConfirmCreateNewAccount != null) {
                    isPendingNewGoogleUserConfirmation = true
                    val confirmed = try {
                        onConfirmCreateNewAccount(targetEmail)
                    } finally {
                        isPendingNewGoogleUserConfirmation = false
                    }

                    if (!confirmed) {
                        val delRes = if (sim.user != null) {
                            deleteNewlyCreatedFirebaseUser(sim.user)
                        } else {
                            (if (BuildConfig.DEBUG) testUserDeleterById?.invoke(targetUid) else null) ?: Result.success(Unit)
                        }
                        clearSession()
                        _currentSession.value = null
                        _authState.value = AuthState.Unauthenticated
                        if (delRes.isFailure) {
                            val delEx = delRes.exceptionOrNull()
                            Log.e("AuthManager", "Failed to delete newly-created Firebase user on cancel: ${delEx?.message}")
                            return Result.failure(
                                AuthException(
                                    AuthError.ACCOUNT_CANCELLED_DELETE_FAILED,
                                    detail = delEx?.localizedMessage ?: delEx?.message,
                                    cause = delEx
                                )
                            )
                        }
                        return Result.failure(GetCredentialCancellationException(AuthError.ACCOUNT_CREATION_CANCELLED.name))
                    }
                }

                val session = syncUserProfileWithFirestore(
                    userId = targetUid,
                    email = targetEmail,
                    providerDisplayName = targetDisplayName,
                    providerPhotoUrl = targetPhotoUrl,
                    isVerified = true
                )
                _currentSession.value = session
                _authState.value = AuthState.Authenticated(session)
                checkGoogleProviderSyncStatus()
                Log.i("AuthManager", "Google sign-in successful for user: ${maskEmail(targetEmail)} (simulated isNewUser=$isNewUser)")
                return Result.success(session)
            }

            if (auth == null) {
                return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
            }
            val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)

            isPendingNewGoogleUserConfirmation = true
            val authResult = try {
                suspendCancellableCoroutine<com.google.firebase.auth.AuthResult> { cont ->
                    auth.signInWithCredential(firebaseCredential)
                        .addOnSuccessListener { cont.resume(it) }
                        .addOnFailureListener { cont.resumeWithException(it) }
                }
            } catch (e: CancellationException) {
                isPendingNewGoogleUserConfirmation = false
                throw e
            } catch (e: Exception) {
                isPendingNewGoogleUserConfirmation = false
                return Result.failure(e)
            }

            val user = authResult.user ?: throw AuthException(AuthError.GOOGLE_SIGN_IN_NULL_USER)
            val isNewUser = authResult.additionalUserInfo?.isNewUser == true

            if (isNewUser && onConfirmCreateNewAccount != null) {
                val confirmed = try {
                    onConfirmCreateNewAccount(user.email ?: email)
                } finally {
                    isPendingNewGoogleUserConfirmation = false
                }

                if (!confirmed) {
                    val delRes = deleteNewlyCreatedFirebaseUser(user)
                    try {
                        auth.signOut()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {}
                    clearSession()
                    _currentSession.value = null
                    _authState.value = AuthState.Unauthenticated
                    if (delRes.isFailure) {
                        val delEx = delRes.exceptionOrNull()
                        Log.e("AuthManager", "Failed to delete newly-created Firebase user on cancel: ${delEx?.message}")
                        return Result.failure(
                            AuthException(
                                AuthError.ACCOUNT_CANCELLED_DELETE_FAILED,
                                detail = delEx?.localizedMessage ?: delEx?.message,
                                cause = delEx
                            )
                        )
                    }
                    return Result.failure(GetCredentialCancellationException(AuthError.ACCOUNT_CREATION_CANCELLED.name))
                }
            } else {
                isPendingNewGoogleUserConfirmation = false
            }

            val effectiveGooglePhoto = googlePhotoUri
                ?: user.providerData.firstOrNull { it.providerId == "google.com" }?.photoUrl?.toString()
                ?: prefs.getString("google_photo_url_${user.uid}", null)
                ?: user.photoUrl?.toString()

            val session = syncUserProfileWithFirestore(
                userId = user.uid,
                email = user.email ?: email,
                providerDisplayName = user.displayName ?: googleDisplayName,
                providerPhotoUrl = effectiveGooglePhoto,
                isVerified = true
            )
            _currentSession.value = session
            _authState.value = AuthState.Authenticated(session)
            checkGoogleProviderSyncStatus()
            Log.i("AuthManager", "Google sign-in successful for user: ${maskEmail(user.email)} (isNewUser=$isNewUser)")
            Result.success(session)
        } catch (e: CancellationException) {
            isPendingNewGoogleUserConfirmation = false
            throw e
        } catch (e: GetCredentialCancellationException) {
            isPendingNewGoogleUserConfirmation = false
            Result.failure(e)
        } catch (e: Exception) {
            isPendingNewGoogleUserConfirmation = false
            Result.failure(e)
        }
    }

    fun markEmailVerifiedForTesting() {
        if (!BuildConfig.DEBUG) return
        val current = _currentSession.value
        if (current != null) {
            val updated = current.copy(isEmailVerified = true)
            saveSession(updated)
            _currentSession.value = updated
            _authState.value = AuthState.Authenticated(updated)
        }
    }

    suspend fun updateDisplayName(newDisplayName: String): Result<UserSession> {
        val trimmed = newDisplayName.trim()
        if (trimmed.isBlank()) {
            return Result.failure(AuthException(AuthError.DISPLAY_NAME_EMPTY))
        }
        val current = _currentSession.value ?: return Result.failure(AuthException(AuthError.NO_ACTIVE_SESSION))
        val updated = current.copy(displayName = trimmed)
        prefs.edit().putString("custom_display_name_${updated.userId}", trimmed).apply()
        saveSession(updated)
        _currentSession.value = updated
        if (updated.isEmailVerified) {
            _authState.value = AuthState.Authenticated(updated)
        }

        // Changing the Duyuni display name must NOT change the Google account name.
        // We sync the updated Duyuni display name to the user's Firestore profile only.
        try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                val db = FirebaseFirestore.getInstance()
                val profileMap = mapOf(
                    "userId" to updated.userId,
                    "displayName" to trimmed,
                    "email" to (updated.email ?: ""),
                    "photoUrl" to (updated.photoUrl ?: ""),
                    "updatedAt" to System.currentTimeMillis()
                )
                db.collection("users").document(updated.userId)
                    .set(profileMap, SetOptions.merge())
            } else if (BuildConfig.DEBUG) {
                testRemoteDisplayNamesForTesting?.set(updated.userId, trimmed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AuthManager", "Could not sync display name to Firestore: ${e.message}")
        }

        return Result.success(updated)
    }

    private fun syncEmailToFirestore(userId: String, newEmail: String) {
        try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                val db = FirebaseFirestore.getInstance()
                db.collection("users").document(userId)
                    .set(
                        mapOf(
                            "email" to newEmail,
                            "updatedAt" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
            }
        } catch (e: Exception) {
            Log.w("AuthManager", "Could not sync email to Firestore: ${e.message}")
        }
    }

    private fun syncEmailAndPhotoToFirestore(userId: String, newEmail: String, newPhotoUrl: String?) {
        try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                val db = FirebaseFirestore.getInstance()
                val updates = mutableMapOf<String, Any>(
                    "email" to newEmail,
                    "updatedAt" to System.currentTimeMillis()
                )
                if (newPhotoUrl != null) {
                    updates["photoUrl"] = newPhotoUrl
                }
                db.collection("users").document(userId)
                    .set(updates, SetOptions.merge())
            }
        } catch (e: Exception) {
            Log.w("AuthManager", "Could not sync email/photo to Firestore: ${e.message}")
        }
    }

    private fun getDb(): AppDatabase = appDbOverride ?: AppDatabase.getInstance(context)

    private fun cancelRemindersForUserAsync(userId: String, reason: String) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val txs = getDb().transactionDao().getAllTransactionsListDirect(userId)
                for (tx in txs) {
                    ReminderScheduler.cancelReminder(context, tx.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AuthManager", "Error cancelling reminders on $reason: ${e.message}")
            }
        }
    }

    fun signOut(cancelReminders: Boolean = true) {
        val caller = Exception().stackTrace.getOrNull(1)?.let { "${it.className}.${it.methodName}:${it.lineNumber}" } ?: "unknown"
        if (BuildConfig.DEBUG) {
            Log.d("UnifiedFlowLog", "[signOut] caller=$caller")
        }
        val activeUid = _currentSession.value?.userId ?: prefs.getString(KEY_USER_ID, null)
        if (cancelReminders && !activeUid.isNullOrBlank()) {
            cancelRemindersForUserAsync(activeUid, "signOut")
        }
        try {
            firebaseAuth?.signOut()
        } catch (_: Exception) {}
        clearSession(forceClearPendingUnified = true)
        _currentSession.value = null
        lastAuthStateChangeReason = "Explicit signOut() called from $caller"
        _authState.value = AuthState.Unauthenticated
    }

    fun isGoogleUser(): Boolean {
        if (BuildConfig.DEBUG) {
            isGoogleUserOverride?.let { return it }
        }
        val user = firebaseAuth?.currentUser
        if (user != null) {
            return user.providerData.any { it.providerId == "google.com" }
        }
        return prefs.getBoolean(KEY_IS_GOOGLE_USER, false)
    }

    fun hasGoogleProvider(): Boolean = isGoogleUser()

    fun hasPasswordProvider(): Boolean {
        if (BuildConfig.DEBUG) {
            hasPasswordProviderOverride?.let { return it }
        }
        val user = firebaseAuth?.currentUser
        if (user != null) {
            return user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
        }
        return prefs.getBoolean(KEY_HAS_PASSWORD_PROVIDER, !isGoogleUser())
    }

    suspend fun reauthenticateWithGoogle(activityContext: Context): Result<Unit> {
        val auth = firebaseAuth
        val user = auth?.currentUser
        if (BuildConfig.DEBUG) {
            val customReauth = googleReauthenticator
            if (customReauth != null) {
                return customReauth(user, activityContext)
            }
        }
        if (auth == null || user == null) {
            return Result.failure(AuthException(AuthError.GOOGLE_SESSION_UNAVAILABLE))
        }
        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val webClientId = getDefaultWebClientId(activityContext)

            val googleIdOptionBuilder = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .setServerClientId(webClientId)

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOptionBuilder.build())
                .build()

            val response = credentialManager.getCredential(activityContext, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                suspendCancellableCoroutine<Result<Unit>> { cont ->
                    user.reauthenticate(firebaseCredential)
                        .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                        .addOnFailureListener { cont.resume(Result.failure(it)) }
                }
            } else {
                Result.failure(AuthException(AuthError.GOOGLE_REAUTH_FAILED))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reauthenticateWithPassword(password: String): Result<Unit> {
        if (BuildConfig.DEBUG) {
            val ops = testFirebaseOps
            if (ops != null) {
                val currentEmail = ops.getCurrentEmail() ?: _currentSession.value?.email ?: ""
                return ops.reauthenticate(currentEmail, password)
            }
        }
        val auth = firebaseAuth
            ?: return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        val user = auth.currentUser
            ?: return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        val email = user.email ?: _currentSession.value?.email
        if (email.isNullOrBlank()) {
            return Result.failure(AuthException(AuthError.NO_EMAIL_ASSOCIATED))
        }
        val credential = EmailAuthProvider.getCredential(email, password)
        return suspendCancellableCoroutine { cont ->
            user.reauthenticate(credential)
                .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                .addOnFailureListener { cont.resume(Result.failure(mapFirebaseEmailException(it))) }
        }
    }

    suspend fun getCanonicalFirebaseEmail(forceReload: Boolean = true): String? {
        val ops = if (BuildConfig.DEBUG) testFirebaseOps else null
        if (ops != null) {
            if (forceReload) {
                try { ops.reloadUser() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }
            val canonical = ops.getCurrentEmail()?.trim()
            if (!canonical.isNullOrBlank()) {
                val current = _currentSession.value
                if (current != null && !canonical.equals(current.email?.trim(), ignoreCase = true)) {
                    val isVerified = ops.isEmailVerified()
                    val reconciled = current.copy(email = canonical, isEmailVerified = isVerified)
                    saveSession(reconciled)
                    _currentSession.value = reconciled
                    syncEmailToFirestore(current.userId, canonical)
                }
                return canonical
            }
            return ops.getCurrentEmail()
        }
        val auth = firebaseAuth
        val user = auth?.currentUser
        if (user != null) {
            if (forceReload) {
                try {
                    suspendCancellableCoroutine<Unit> { cont ->
                        user.reload()
                            .addOnSuccessListener { cont.resume(Unit) }
                            .addOnFailureListener { cont.resume(Unit) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
            val refreshed = auth.currentUser ?: user
            val canonicalEmail = refreshed.email?.trim()
            if (!canonicalEmail.isNullOrBlank()) {
                val current = _currentSession.value
                if (current != null && !canonicalEmail.equals(current.email?.trim(), ignoreCase = true)) {
                    val isGoogle = refreshed.providerData.any { it.providerId == "google.com" }
                    val isVerified = isGoogle || refreshed.isEmailVerified
                    val reconciled = current.copy(email = canonicalEmail, isEmailVerified = isVerified)
                    saveSession(reconciled, isGoogle)
                    _currentSession.value = reconciled
                    syncEmailToFirestore(current.userId, canonicalEmail)
                }
                return canonicalEmail
            }
        }
        return _currentSession.value?.email
    }

    private suspend fun reloadAndGetFirebaseUser(): FirebaseUser? {
        val auth = firebaseAuth ?: return null
        val user = auth.currentUser ?: return null
        try {
            suspendCancellableCoroutine<Unit> { cont ->
                user.reload()
                    .addOnSuccessListener { cont.resume(Unit) }
                    .addOnFailureListener { cont.resume(Unit) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}
        return auth.currentUser
    }

    suspend fun updateEmailWithPassword(
        newEmail: String,
        currentPassword: String
    ): Result<EmailUpdateResult> {
        val sanitizedNewEmail = sanitizeEmail(newEmail)

        if (sanitizedNewEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(sanitizedNewEmail).matches()) {
            return Result.failure(AuthException(AuthError.INVALID_EMAIL_FORMAT))
        }

        // Canonical email MUST come from Firebase Auth after reload!
        val canonicalEmail = getCanonicalFirebaseEmail(forceReload = true)
            ?: _currentSession.value?.email
            ?: return Result.failure(AuthException(AuthError.NO_ACTIVE_SESSION))

        if (sanitizedNewEmail.equals(canonicalEmail, ignoreCase = true)) {
            return Result.failure(AuthException(AuthError.NEW_EMAIL_SAME_AS_CURRENT))
        }

        if (isGoogleUser() && !hasPasswordProvider()) {
            return Result.failure(AuthException(AuthError.GOOGLE_ONLY_ACCOUNT_USE_GOOGLE))
        }

        if (BuildConfig.DEBUG) {
            val customUpdater = emailUpdater
            if (customUpdater != null) {
                val res = customUpdater(sanitizedNewEmail)
                if (res.isSuccess) {
                    val emailRes = res.getOrNull()
                    val isPending = emailRes?.isVerificationPending ?: true
                    if (isPending) {
                        setPendingEmail(sanitizedNewEmail)
                    } else {
                        clearPendingEmail()
                        val current = _currentSession.value ?: UserSession(
                            userId = "test_user",
                            email = sanitizedNewEmail,
                            displayName = sanitizedNewEmail.substringBefore('@')
                        )
                        val updated = current.copy(email = sanitizedNewEmail)
                        saveSession(updated)
                        _currentSession.value = updated
                        syncEmailToFirestore(current.userId, sanitizedNewEmail)
                    }
                    return Result.success(emailRes ?: EmailUpdateResult(updatedEmail = canonicalEmail, isVerificationPending = isPending, pendingEmail = if (isPending) sanitizedNewEmail else null))
                } else {
                    return res
                }
            }
        }

        val ops = if (BuildConfig.DEBUG) testFirebaseOps else null
        val auth = firebaseAuth
        val user = auth?.currentUser

        val hasUserOrTest = (auth != null && user != null) || ops != null
        if (!hasUserOrTest) {
            return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        }

        val authEmail = canonicalEmail

        // 1. Re-authenticate using current password
        val reauthResult: Result<Unit> = if (ops != null) {
            ops.reauthenticate(authEmail, currentPassword)
        } else {
            val credential = EmailAuthProvider.getCredential(authEmail, currentPassword)
            suspendCancellableCoroutine { cont ->
                user!!.reauthenticate(credential)
                    .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }
        }
        if (reauthResult.isFailure) {
            val ex = reauthResult.exceptionOrNull()
            return Result.failure(mapFirebaseEmailException(ex))
        }

        val current = _currentSession.value
            ?: return Result.failure(AuthException(AuthError.NO_ACTIVE_SESSION))

        // 2. Perform Firebase Auth email update
        return tryUpdateFirebaseEmail(user, sanitizedNewEmail, current)
    }

    suspend fun updateEmailWithGoogle(
        newEmail: String,
        activityContext: Context
    ): Result<EmailUpdateResult> {
        val sanitizedNewEmail = sanitizeEmail(newEmail)

        if (sanitizedNewEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(sanitizedNewEmail).matches()) {
            return Result.failure(AuthException(AuthError.INVALID_EMAIL_FORMAT))
        }

        val canonicalEmail = getCanonicalFirebaseEmail(forceReload = true)
            ?: _currentSession.value?.email
            ?: return Result.failure(AuthException(AuthError.NO_ACTIVE_SESSION))

        if (sanitizedNewEmail.equals(canonicalEmail, ignoreCase = true)) {
            return Result.failure(AuthException(AuthError.NEW_EMAIL_SAME_AS_CURRENT))
        }

        if (BuildConfig.DEBUG) {
            val customUpdater = emailUpdater
            if (customUpdater != null) {
                val res = customUpdater(sanitizedNewEmail)
                if (res.isSuccess) {
                    val emailRes = res.getOrNull()
                    val isPending = emailRes?.isVerificationPending ?: true
                    if (isPending) {
                        setPendingEmail(sanitizedNewEmail)
                    } else {
                        clearPendingEmail()
                        val current = _currentSession.value ?: UserSession(
                            userId = "test_user",
                            email = sanitizedNewEmail,
                            displayName = sanitizedNewEmail.substringBefore('@')
                        )
                        val updated = current.copy(email = sanitizedNewEmail)
                        saveSession(updated)
                        _currentSession.value = updated
                        syncEmailToFirestore(current.userId, sanitizedNewEmail)
                    }
                    return Result.success(emailRes ?: EmailUpdateResult(updatedEmail = canonicalEmail, isVerificationPending = isPending, pendingEmail = if (isPending) sanitizedNewEmail else null))
                } else {
                    return res
                }
            }
        }

        val ops = if (BuildConfig.DEBUG) testFirebaseOps else null
        val auth = firebaseAuth
        val user = auth?.currentUser

        val hasUserOrTest = (auth != null && user != null) || ops != null
        if (!hasUserOrTest) {
            return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        }

        // 1. Re-authenticate with Google
        val reauthResult = reauthenticateWithGoogle(activityContext)
        if (reauthResult.isFailure) {
            return Result.failure(reauthResult.exceptionOrNull() ?: AuthException(AuthError.GOOGLE_REAUTH_FAILED))
        }

        val current = _currentSession.value
            ?: return Result.failure(AuthException(AuthError.NO_ACTIVE_SESSION))

        // 2. Perform Firebase Auth email update
        return tryUpdateFirebaseEmail(user, sanitizedNewEmail, current)
    }

    private suspend fun tryUpdateFirebaseEmail(
        user: FirebaseUser?,
        newEmail: String,
        current: UserSession
    ): Result<EmailUpdateResult> {
        val ops = if (BuildConfig.DEBUG) testFirebaseOps else null

        if (ops != null) {
            val verifyRes = ops.verifyBeforeUpdateEmail(newEmail)
            if (verifyRes.isSuccess) {
                setPendingEmail(newEmail)
                val currentAuthEmail = ops.getCurrentEmail() ?: current.email ?: ""
                return Result.success(
                    EmailUpdateResult(
                        updatedEmail = currentAuthEmail,
                        isVerificationPending = true,
                        pendingEmail = newEmail
                    )
                )
            } else {
                val ex = verifyRes.exceptionOrNull()
                return Result.failure(mapFirebaseEmailException(ex))
            }
        }

        if (user == null) {
            return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        }

        var verifySent = false
        var verifyException: Throwable? = null

        try {
            suspendCancellableCoroutine<Unit> { cont ->
                user.verifyBeforeUpdateEmail(newEmail)
                    .addOnSuccessListener {
                        verifySent = true
                        cont.resume(Unit)
                    }
                    .addOnFailureListener {
                        verifyException = it
                        cont.resumeWithException(it)
                    }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            verifyException = e
        }

        if (verifySent) {
            val refreshed = reloadAndGetFirebaseUser()
            val canonicalAfter = refreshed?.email?.trim()

            if (canonicalAfter != null && canonicalAfter.equals(newEmail, ignoreCase = true)) {
                clearPendingEmail()
                val isVerified = refreshed.isEmailVerified
                val updated = current.copy(email = canonicalAfter, isEmailVerified = isVerified)
                saveSession(updated)
                _currentSession.value = updated
                syncEmailToFirestore(current.userId, canonicalAfter)
                return Result.success(
                    EmailUpdateResult(
                        updatedEmail = canonicalAfter,
                        isVerificationPending = false,
                        pendingEmail = null
                    )
                )
            } else {
                setPendingEmail(newEmail)
                val activeEmail = canonicalAfter ?: current.email ?: ""
                return Result.success(
                    EmailUpdateResult(
                        updatedEmail = activeEmail,
                        isVerificationPending = true,
                        pendingEmail = newEmail
                    )
                )
            }
        }

        val mappedException = mapFirebaseEmailException(verifyException)
        return Result.failure(mappedException)
    }

    fun mapFirebaseEmailException(throwable: Throwable?): Exception {
        if (throwable == null) return AuthException(AuthError.EMAIL_UPDATE_REQUEST_FAILED)
        val msg = throwable.message.orEmpty()
        val errCode = if (throwable is com.google.firebase.auth.FirebaseAuthException) throwable.errorCode else ""

        return when {
            throwable is com.google.firebase.auth.FirebaseAuthUserCollisionException ||
            errCode == "ERROR_EMAIL_ALREADY_IN_USE" ||
            msg.contains("email-already-in-use", ignoreCase = true) ||
            msg.contains("already in use", ignoreCase = true) ||
            msg.contains("already exists", ignoreCase = true) -> {
                AuthException(AuthError.EMAIL_ALREADY_IN_USE, errorCode = errCode, cause = throwable)
            }
            errCode == "ERROR_INVALID_EMAIL" ||
            msg.contains("invalid-email", ignoreCase = true) ||
            msg.contains("invalid email", ignoreCase = true) -> {
                AuthException(AuthError.INVALID_EMAIL_FORMAT, errorCode = errCode, cause = throwable)
            }
            throwable is com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException ||
            errCode == "ERROR_REQUIRES_RECENT_LOGIN" ||
            msg.contains("requires-recent-login", ignoreCase = true) -> {
                AuthException(AuthError.REQUIRES_RECENT_LOGIN, errorCode = errCode, cause = throwable)
            }
            throwable is com.google.firebase.auth.FirebaseAuthInvalidCredentialsException ||
            errCode == "ERROR_WRONG_PASSWORD" ||
            msg.contains("wrong-password", ignoreCase = true) -> {
                AuthException(AuthError.WRONG_PASSWORD, errorCode = errCode, cause = throwable)
            }
            throwable is com.google.firebase.auth.FirebaseAuthInvalidUserException ||
            errCode == "ERROR_USER_NOT_FOUND" ||
            msg.contains("user-not-found", ignoreCase = true) -> {
                AuthException(AuthError.USER_NOT_FOUND, errorCode = errCode, cause = throwable)
            }
            throwable is com.google.firebase.FirebaseTooManyRequestsException ||
            errCode == "ERROR_TOO_MANY_REQUESTS" ||
            msg.contains("too-many-requests", ignoreCase = true) -> {
                AuthException(AuthError.TOO_MANY_REQUESTS, errorCode = errCode, cause = throwable)
            }
            errCode == "ERROR_OPERATION_NOT_ALLOWED" ||
            msg.contains("operation-not-allowed", ignoreCase = true) -> {
                AuthException(AuthError.OPERATION_NOT_ALLOWED, errorCode = errCode, cause = throwable)
            }
            msg.contains("network", ignoreCase = true) -> {
                AuthException(AuthError.NETWORK_ERROR, errorCode = errCode, cause = throwable)
            }
            else -> {
                AuthException(
                    AuthError.EMAIL_VERIFICATION_SEND_FAILED,
                    detail = throwable.localizedMessage,
                    errorCode = errCode.takeIf { it.isNotBlank() },
                    cause = throwable
                )
            }
        }
    }

    suspend fun checkPendingEmailVerification(): Result<Boolean> {
        val pending = getPendingEmail()
        val currentSessionEmail = _currentSession.value?.email
        if (pending == null && currentSessionEmail == null) {
            return Result.success(false)
        }
        val ops = if (BuildConfig.DEBUG) testFirebaseOps else null
        val auth = firebaseAuth
        val user = auth?.currentUser

        val hasUserOrTest = (auth != null && user != null) || ops != null
        if (!hasUserOrTest) {
            return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        }

        val reloadResult: Result<Unit> = if (ops != null) {
            ops.reloadUser()
        } else if (user != null) {
            try {
                suspendCancellableCoroutine { cont ->
                    user.reload()
                        .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                        .addOnFailureListener { cont.resume(Result.failure(it)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        } else {
            Result.failure(AuthException(AuthError.NO_ACTIVE_SESSION))
        }

        if (reloadResult.isFailure) {
            return Result.failure(reloadResult.exceptionOrNull() ?: AuthException(AuthError.USER_RELOAD_FAILED))
        }

        // CRITICAL: Always reload and obtain current user after reload
        val refreshedUser = auth?.currentUser ?: user
        val currentAuthEmail = (ops?.getCurrentEmail() ?: refreshedUser?.email)?.trim()
        val isConfirmed = if (pending != null) {
            currentAuthEmail != null && currentAuthEmail.equals(pending.trim(), ignoreCase = true)
        } else {
            currentAuthEmail != null && !currentAuthEmail.equals(currentSessionEmail?.trim(), ignoreCase = true)
        }

        if (isConfirmed && currentAuthEmail != null) {
            // Firebase Authentication confirmed the change!
            if (!isPendingUnifiedAccountChange()) {
                clearPendingEmail()
            }
            val isVerified = ops?.isEmailVerified() ?: refreshedUser?.isEmailVerified ?: false
            val current = _currentSession.value
            val updated = current?.copy(
                email = currentAuthEmail,
                isEmailVerified = isVerified
            ) ?: UserSession(
                userId = refreshedUser?.uid ?: "",
                email = currentAuthEmail,
                displayName = refreshedUser?.displayName ?: currentAuthEmail.substringBefore('@'),
                photoUrl = refreshedUser?.photoUrl?.toString(),
                isLocalOnly = false,
                isEmailVerified = isVerified
            )
            saveSession(updated)
            _currentSession.value = updated
            if (isVerified) {
                _authState.value = AuthState.Authenticated(updated)
            } else {
                _authState.value = AuthState.NeedsEmailVerification(updated)
            }
            syncEmailToFirestore(updated.userId, currentAuthEmail)
            return Result.success(true)
        } else {
            // Still old email; pending verification not completed
            return Result.success(false)
        }
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String
    ): Result<Unit> {
        if (newPassword.length < 6) {
            return Result.failure(AuthException(AuthError.PASSWORD_TOO_SHORT))
        }
        if (currentPassword.isBlank()) {
            return Result.failure(AuthException(AuthError.CURRENT_PASSWORD_REQUIRED))
        }

        if (BuildConfig.DEBUG) {
            val customUpdater = passwordUpdater
            if (customUpdater != null) {
                return customUpdater(currentPassword, newPassword)
            }
        }

        val auth = firebaseAuth
            ?: return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        val user = auth.currentUser
            ?: return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))

        val email = user.email ?: _currentSession.value?.email
            ?: return Result.failure(AuthException(AuthError.NO_EMAIL_ASSOCIATED))

        // 1. Re-authenticate
        val credential = EmailAuthProvider.getCredential(email, currentPassword)
        val reauthResult = suspendCancellableCoroutine<Result<Unit>> { cont ->
            user.reauthenticate(credential)
                .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                .addOnFailureListener { cont.resume(Result.failure(it)) }
        }
        if (reauthResult.isFailure) {
            return Result.failure(reauthResult.exceptionOrNull() ?: AuthException(AuthError.WRONG_PASSWORD))
        }

        // 2. Update password
        val updateResult = suspendCancellableCoroutine<Result<Unit>> { cont ->
            user.updatePassword(newPassword)
                .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                .addOnFailureListener { cont.resume(Result.failure(it)) }
        }
        if (updateResult.isSuccess) {
            prefs.edit().putBoolean(KEY_HAS_PASSWORD_PROVIDER, true).apply()
            _hasPasswordProviderFlow.value = true
        }
        return updateResult
    }

    suspend fun createPassword(
        newPassword: String,
        activityContext: Context
    ): Result<Unit> {
        if (newPassword.length < 6) {
            return Result.failure(AuthException(AuthError.PASSWORD_TOO_SHORT))
        }

        if (BuildConfig.DEBUG) {
            val customCreator = passwordCreator
            if (customCreator != null) {
                val res = customCreator(newPassword)
                if (res.isSuccess) {
                    prefs.edit().putBoolean(KEY_HAS_PASSWORD_PROVIDER, true).apply()
                    _hasPasswordProviderFlow.value = true
                }
                return res
            }
        }

        val auth = firebaseAuth
            ?: return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        val user = auth.currentUser
            ?: return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))

        val email = user.email ?: _currentSession.value?.email
            ?: return Result.failure(AuthException(AuthError.NO_EMAIL_ASSOCIATED))

        val credential = EmailAuthProvider.getCredential(email, newPassword)

        // Try linking password credential
        val linkResult = suspendCancellableCoroutine<Result<Unit>> { cont ->
            user.linkWithCredential(credential)
                .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                .addOnFailureListener { cont.resume(Result.failure(it)) }
        }

        if (linkResult.isFailure) {
            val ex = linkResult.exceptionOrNull()
            // If recent authentication is required, re-auth with Google and retry linking
            if (ex is FirebaseAuthRecentLoginRequiredException) {
                val reauth = reauthenticateWithGoogle(activityContext)
                if (reauth.isFailure) {
                    return Result.failure(reauth.exceptionOrNull() ?: AuthException(AuthError.GOOGLE_REAUTH_FAILED))
                }
                val retryResult = suspendCancellableCoroutine<Result<Unit>> { cont ->
                    user.linkWithCredential(credential)
                        .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                        .addOnFailureListener { cont.resume(Result.failure(it)) }
                }
                if (retryResult.isSuccess) {
                    prefs.edit().putBoolean(KEY_HAS_PASSWORD_PROVIDER, true).apply()
                    _hasPasswordProviderFlow.value = true
                }
                return retryResult
            } else {
                return linkResult
            }
        }

        prefs.edit().putBoolean(KEY_HAS_PASSWORD_PROVIDER, true).apply()
        _hasPasswordProviderFlow.value = true
        return Result.success(Unit)
    }

    /**
     * UNIFIED OPERATION - PHASE 1: Collect & Validate New Identity
     *
     * 1. Validates format of newEmail.
     * 2. Confirms active user session and current UID.
     * 3. Reauthenticates with current password (if password provider exists).
     * 4. Obtains fresh Google credential for the NEW Google account via CredentialManager.
     * 5. Strictly validates that the selected Google account's email matches newEmail.
     * 6. Calls verifyBeforeUpdateEmail(newEmail) on current FirebaseUser.
     * 7. Sets pending flags (KEY_PENDING_EMAIL and KEY_PENDING_UNIFIED_CHANGE).
     * 8. NEVER stores Google ID tokens persistently.
     * 9. Leaves old Google provider untouched at this non-destructive stage.
     */
    suspend fun startUnifiedAccountChange(
        newEmail: String,
        passwordConfirmation: String,
        activityContext: Context
    ): Result<EmailUpdateResult> {
        if (BuildConfig.DEBUG) {
            val customStarter = unifiedAccountChangeStarter
            if (customStarter != null) {
                return customStarter(newEmail, passwordConfirmation, activityContext)
            }
        }

        val sanitizedNewEmail = sanitizeEmail(newEmail)
        if (sanitizedNewEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(sanitizedNewEmail).matches()) {
            return Result.failure(AuthException(AuthError.INVALID_EMAIL_FORMAT))
        }

        val canonicalEmail = getCanonicalFirebaseEmail(forceReload = true)
            ?: _currentSession.value?.email
            ?: return Result.failure(AuthException(AuthError.NO_ACTIVE_SESSION))

        if (sanitizedNewEmail.equals(canonicalEmail, ignoreCase = true)) {
            return Result.failure(AuthException(AuthError.NEW_EMAIL_SAME_AS_CURRENT))
        }

        val auth = firebaseAuth
        val user = auth?.currentUser
        val ops = if (BuildConfig.DEBUG) testFirebaseOps else null

        if ((auth == null || user == null) && ops == null) {
            return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        }

        // 1. Re-authenticate current user with current password
        val hasPassword = hasPasswordProvider()
        if (hasPassword) {
            if (passwordConfirmation.isBlank()) {
                return Result.failure(AuthException(AuthError.PASSWORD_CONFIRMATION_REQUIRED))
            }

            val reauthResult: Result<Unit> = if (ops != null) {
                ops.reauthenticate(canonicalEmail, passwordConfirmation)
            } else {
                val credential = EmailAuthProvider.getCredential(canonicalEmail, passwordConfirmation)
                suspendCancellableCoroutine { cont ->
                    user!!.reauthenticate(credential)
                        .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                        .addOnFailureListener { cont.resume(Result.failure(it)) }
                }
            }

            if (reauthResult.isFailure) {
                val ex = reauthResult.exceptionOrNull()
                return if (ex is FirebaseAuthException && ex.errorCode == "ERROR_WRONG_PASSWORD") {
                    Result.failure(AuthException(AuthError.WRONG_PASSWORD, errorCode = ex.errorCode, cause = ex))
                } else {
                    Result.failure(AuthException(AuthError.PASSWORD_REAUTH_FAILED, detail = ex?.localizedMessage, cause = ex))
                }
            }
        }

        // 2. Send email verification link
        val verifyResult: Result<Unit> = if (ops != null) {
            ops.verifyBeforeUpdateEmail(sanitizedNewEmail)
        } else {
            suspendCancellableCoroutine { cont ->
                user!!.verifyBeforeUpdateEmail(sanitizedNewEmail)
                    .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }
        }

        if (verifyResult.isFailure) {
            val ex = verifyResult.exceptionOrNull()
            return Result.failure(mapFirebaseEmailException(ex))
        }

        // 3. Store pending markers
        setPendingEmail(sanitizedNewEmail)
        setPendingUnifiedAccountChange(true)
        val origUid = (user?.uid ?: _currentSession.value?.userId)?.trim()
        val editor = prefs.edit().putString(KEY_PENDING_UNIFIED_EMAIL, sanitizedNewEmail)
        if (!origUid.isNullOrBlank()) {
            editor.putString(KEY_PENDING_UNIFIED_ORIGINAL_UID, origUid)
        }
        editor.apply()
        _pendingUnifiedEmail.value = sanitizedNewEmail

        return Result.success(
            EmailUpdateResult(
                updatedEmail = canonicalEmail,
                isVerificationPending = true,
                pendingEmail = sanitizedNewEmail
            )
        )
    }

    /**
     * UNIFIED OPERATION - PHASE 3: Complete Google Provider Replacement
     *
     * Called after email verification link has been confirmed.
     * 1. Obtains a fresh Google credential for the confirmed new email.
     * 2. Validates it matches the newly verified email.
     * 3. Unlinks old "google.com" provider on the current FirebaseUser.
     * 4. Immediately links the new Google credential via user.linkWithCredential().
     * 5. Confirms the UID is 100% identical.
     * 6. Updates Firestore user profile under users/{sameUid} (email = newEmail).
     * 7. Clears pending state and updates local session.
     */
    suspend fun completeUnifiedGoogleReplacement(
        activityContext: Context
    ): Result<Unit> {
        if (BuildConfig.DEBUG) {
            val customCompleter = unifiedAccountChangeCompleter
            if (customCompleter != null) {
                return customCompleter(activityContext)
            }
        }
        return try {
            doCompleteUnifiedGoogleReplacement(activityContext)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e("AuthManager", "Unexpected exception in completeUnifiedGoogleReplacement: ${t.message}", t)
            Result.failure(t)
        }
    }

    private suspend fun doCompleteUnifiedGoogleReplacement(
        activityContext: Context
    ): Result<Unit> {
        val auth = firebaseAuth
        val initialUser = auth?.currentUser
        val ops = if (BuildConfig.DEBUG) testFirebaseOps else null
        val testDelegate = if (BuildConfig.DEBUG) testGoogleReplacementDelegate else null
        val legacyUnlinker = if (BuildConfig.DEBUG) testGoogleUnlinker else null
        val legacyLinker = if (BuildConfig.DEBUG) testGoogleLinker else null

        if ((auth == null || initialUser == null) && ops == null && legacyUnlinker == null && legacyLinker == null && testDelegate == null) {
            return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        }

        val pending = getPendingUnifiedEmail() ?: getPendingEmail() ?: _currentSession.value?.email ?: initialUser?.email
        if (pending.isNullOrBlank()) {
            setPendingUnifiedAccountChange(false)
            prefs.edit().remove(KEY_PENDING_UNIFIED_EMAIL).apply()
            _pendingUnifiedEmail.value = null
            return Result.failure(AuthException(AuthError.NO_PENDING_ACCOUNT_CHANGE))
        }

        // 1. Reload the current Firebase user and obtain the freshest reference available
        if (testDelegate != null) {
            testDelegate.reloadUser()
        } else if (initialUser != null) {
            try {
                suspendCancellableCoroutine<Unit> { cont ->
                    initialUser.reload()
                        .addOnCompleteListener { cont.resume(Unit) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AuthManager", "Reload before replacement: ${e.message}")
            }
        }

        val refreshedUser = auth?.currentUser ?: initialUser
        val originalUid = if (testDelegate != null) testDelegate.getInitialUid() else (refreshedUser?.uid ?: _currentSession.value?.userId ?: "")

        val initialProviders: List<Pair<String, String?>> = if (testDelegate != null) {
            testDelegate.getProviderData()
        } else {
            refreshedUser?.providerData?.map { it.providerId to it.email } ?: emptyList()
        }
        val hasGoogleBefore = initialProviders.any { it.first == "google.com" } || legacyUnlinker != null
        val oldGoogleEmail = initialProviders.firstOrNull { it.first == "google.com" }?.second

        // 2. Obtain fresh Google credential via Credential Manager
        val extractedGoogle = try {
            val customCredProvider = if (BuildConfig.DEBUG) googleCredentialProvider else null
            if (customCredProvider != null) {
                val testCred = customCredProvider(activityContext)
                ExtractedGoogleCredential(
                    idToken = testCred.idToken,
                    email = testCred.email.trim(),
                    displayName = testCred.displayName ?: testCred.email.substringBefore('@'),
                    photoUri = testCred.photoUrl
                )
            } else {
                val credentialManager = CredentialManager.create(activityContext)
                val webClientId = getDefaultWebClientId(activityContext)

                val googleIdOptionBuilder = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setAutoSelectEnabled(false)
                    .setServerClientId(webClientId)

                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOptionBuilder.build())
                    .build()

                val response = credentialManager.getCredential(activityContext, request)
                val credential = response.credential

                if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    return Result.failure(AuthException(AuthError.INVALID_GOOGLE_CREDENTIAL_TYPE, detail = credential.type))
                }

                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                var safeGoogleEmail: String? = null
                val rawId = googleIdTokenCredential.id.trim()
                if (rawId.contains("@")) {
                    safeGoogleEmail = rawId
                }

                if (safeGoogleEmail == null) {
                    val bEmail = credential.data.getString("email")
                        ?: credential.data.getString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID")
                    if (!bEmail.isNullOrBlank() && bEmail.contains("@")) {
                        safeGoogleEmail = bEmail.trim()
                    }
                }

                if (safeGoogleEmail == null && googleIdTokenCredential.idToken.isNotBlank()) {
                    try {
                        val jwtParts = googleIdTokenCredential.idToken.split(".")
                        if (jwtParts.size >= 2) {
                            val payloadJson = String(
                                android.util.Base64.decode(
                                    jwtParts[1],
                                    android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP
                                )
                            )
                            val jsonObject = org.json.JSONObject(payloadJson)
                            val tokenEmail = jsonObject.optString("email")
                            if (!tokenEmail.isNullOrBlank() && tokenEmail.contains("@")) {
                                safeGoogleEmail = tokenEmail.trim()
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("AuthManager", "Could not extract email from idToken JWT: ${e.message}")
                    }
                }

                if (safeGoogleEmail == null && rawId.isNotBlank()) {
                    safeGoogleEmail = rawId
                }

                ExtractedGoogleCredential(
                    idToken = googleIdTokenCredential.idToken,
                    email = safeGoogleEmail ?: rawId,
                    displayName = googleIdTokenCredential.displayName ?: safeGoogleEmail?.substringBefore('@') ?: rawId.substringBefore('@'),
                    photoUri = googleIdTokenCredential.profilePictureUri?.toString()
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
            return Result.failure(AuthException(AuthError.GOOGLE_PICKER_CANCELLED, cause = e))
        } catch (e: Throwable) {
            return Result.failure(AuthException(AuthError.GOOGLE_CREDENTIAL_FETCH_FAILED, detail = e.localizedMessage ?: e.message, cause = e))
        }

        // 3. Strict validation: Selected Google account email must match confirmed new Duyuni email
        if (!extractedGoogle.email.equals(pending, ignoreCase = true)) {
            return Result.failure(
                AuthException(
                    AuthError.UNIFIED_GOOGLE_EMAIL_MISMATCH,
                    args = listOf(maskEmail(extractedGoogle.email), maskEmail(pending))
                )
            )
        }

        val newGoogleCredential = try {
            GoogleAuthProvider.getCredential(extractedGoogle.idToken, null)
        } catch (t: Throwable) {
            return Result.failure(AuthException(AuthError.GOOGLE_CREDENTIAL_BUILD_FAILED, detail = t.localizedMessage ?: t.message, cause = t))
        }

        var userForLinking: FirebaseUser? = refreshedUser
        var userInstanceIdForLinking: String? = "initial_instance"

        // 4. Unlink old Google provider (if previously linked)
        if (hasGoogleBefore) {
            if (testDelegate != null) {
                val unlinkRes = testDelegate.unlinkGoogle()
                if (unlinkRes.isFailure) {
                    val ex = unlinkRes.exceptionOrNull()
                    return Result.failure(AuthException(AuthError.UNIFIED_UNLINK_OLD_GOOGLE_FAILED, detail = ex?.localizedMessage ?: ex?.message, cause = ex))
                }
                userInstanceIdForLinking = unlinkRes.getOrNull()
            } else if (legacyUnlinker != null) {
                val unlinkRes = legacyUnlinker.invoke()
                if (unlinkRes.isFailure) {
                    val ex = unlinkRes.exceptionOrNull()
                    return Result.failure(AuthException(AuthError.UNIFIED_UNLINK_OLD_GOOGLE_FAILED, detail = ex?.localizedMessage ?: ex?.message, cause = ex))
                }
            } else if (refreshedUser != null) {
                val unlinkResult = suspendCancellableCoroutine<Result<com.google.firebase.auth.AuthResult>> { cont ->
                    refreshedUser.unlink("google.com")
                        .addOnSuccessListener { cont.resume(Result.success(it)) }
                        .addOnFailureListener { cont.resume(Result.failure(it)) }
                }
                if (unlinkResult.isFailure) {
                    val ex = unlinkResult.exceptionOrNull()
                    return Result.failure(AuthException(AuthError.UNIFIED_UNLINK_OLD_GOOGLE_FAILED, detail = ex?.localizedMessage ?: ex?.message, cause = ex))
                }
                val authResult = unlinkResult.getOrNull()
                userForLinking = authResult?.user ?: auth?.currentUser ?: refreshedUser
            } else {
                return Result.failure(AuthException(AuthError.INVALID_USER_SESSION_FOR_UNLINK))
            }
        }

        // 5. Link NEW Google credential to the current user
        val targetUserForLinking = userForLinking
        val linkResult: Result<Unit> = if (testDelegate != null) {
            testDelegate.linkGoogle(newGoogleCredential, userInstanceIdForLinking)
        } else if (legacyLinker != null) {
            legacyLinker.invoke(newGoogleCredential)
        } else if (targetUserForLinking != null) {
            val rawLink = suspendCancellableCoroutine<Result<com.google.firebase.auth.AuthResult>> { cont ->
                targetUserForLinking.linkWithCredential(newGoogleCredential)
                    .addOnSuccessListener { cont.resume(Result.success(it)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }
            if (rawLink.isSuccess) {
                val linkedAuthResult = rawLink.getOrNull()
                if (linkedAuthResult?.user != null) {
                    userForLinking = linkedAuthResult.user
                }
                Result.success(Unit)
            } else {
                Result.failure(rawLink.exceptionOrNull()!!)
            }
        } else {
            Result.failure(AuthException(AuthError.NO_USER_FOR_LINKING))
        }

        if (linkResult.isFailure) {
            val ex = linkResult.exceptionOrNull()
            val mappedError = when {
                ex is FirebaseAuthException && (ex.errorCode == "ERROR_CREDENTIAL_ALREADY_IN_USE" || ex.errorCode == "CREDENTIAL_ALREADY_IN_USE") ->
                    AuthException(AuthError.UNIFIED_GOOGLE_ALREADY_LINKED_TO_OTHER, args = listOf(pending), errorCode = ex.errorCode, cause = ex)
                ex is FirebaseAuthException && ex.errorCode == "ERROR_NETWORK_REQUEST_FAILED" ->
                    AuthException(AuthError.UNIFIED_NETWORK_LINK_FAILED, errorCode = ex.errorCode, cause = ex)
                else ->
                    AuthException(AuthError.UNIFIED_LINK_FAILED, detail = ex?.localizedMessage ?: ex?.message, cause = ex)
            }
            return Result.failure(mappedError)
        }

        // 6. Post-link verification: Reload and verify UID is unchanged
        if (auth != null) {
            try {
                suspendCancellableCoroutine<Unit> { cont ->
                    auth.currentUser?.reload()
                        ?.addOnCompleteListener { cont.resume(Unit) }
                        ?: cont.resume(Unit)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AuthManager", "Reload after linking warning: ${e.message}")
            }
        }

        val finalUser = auth?.currentUser ?: userForLinking
        val finalUid = if (testDelegate != null) testDelegate.getUidAfterLink() else (finalUser?.uid ?: originalUid)
        val finalProviders = if (testDelegate != null) {
            testDelegate.getProviderDataAfterLink()
        } else {
            finalUser?.providerData?.map { it.providerId to it.email } ?: emptyList()
        }

        if (finalUid != originalUid) {
            return Result.failure(
                AuthException(
                    AuthError.UNIFIED_UID_MISMATCH,
                    args = listOf(originalUid, finalUid),
                    detail = "UID mismatch: original=$originalUid, new=$finalUid"
                )
            )
        }

        val googleProviderEntry = finalProviders.firstOrNull { it.first == "google.com" }
        if (googleProviderEntry == null && legacyLinker == null && testDelegate == null) {
            return Result.failure(AuthException(AuthError.UNIFIED_GOOGLE_PROVIDER_MISSING_AFTER_LINK))
        }

        if (googleProviderEntry?.second != null) {
            val linkedGoogleEmail = googleProviderEntry.second
            if (!linkedGoogleEmail.equals(extractedGoogle.email, ignoreCase = true)) {
                return Result.failure(
                    AuthException(
                        AuthError.UNIFIED_LINKED_GOOGLE_EMAIL_MISMATCH,
                        args = listOf(linkedGoogleEmail.orEmpty(), extractedGoogle.email)
                    )
                )
            }
        }

        if (oldGoogleEmail != null && !oldGoogleEmail.equals(extractedGoogle.email, ignoreCase = true)) {
            val hasOldGoogleLinked = finalProviders.any { it.first == "google.com" && it.second.equals(oldGoogleEmail, ignoreCase = true) }
            if (hasOldGoogleLinked) {
                return Result.failure(
                    AuthException(
                        AuthError.UNIFIED_OLD_GOOGLE_STILL_LINKED,
                        args = listOf(oldGoogleEmail)
                    )
                )
            }
        }

        // 7. Obtain new Google profile photo and update Firestore for the SAME UID
        val newPhotoUrl = (if (testDelegate != null) testDelegate.getPhotoUrlAfterLink() else null)
            ?: extractedGoogle.photoUri
            ?: finalUser?.providerData?.firstOrNull { it.providerId == "google.com" }?.photoUrl?.toString()
            ?: finalUser?.photoUrl?.toString()

        if (!newPhotoUrl.isNullOrBlank()) {
            updateFirebaseUserPhoto(newPhotoUrl)
            prefs.edit().putString("google_photo_url_$originalUid", newPhotoUrl).apply()
        }
        syncEmailAndPhotoToFirestore(originalUid, pending, newPhotoUrl)

        // 8. Clear pending unified state ONLY after successful completion and verification
        clearPendingEmail()
        clearPendingUnifiedAccountChange()

        // 9. Update local session state immediately
        val current = _currentSession.value
        val updated = (current ?: UserSession(
            userId = originalUid,
            email = pending,
            displayName = current?.displayName ?: extractedGoogle.displayName,
            photoUrl = newPhotoUrl,
            isLocalOnly = false,
            isEmailVerified = true
        )).copy(
            email = pending,
            displayName = current?.displayName ?: extractedGoogle.displayName,
            photoUrl = newPhotoUrl,
            isEmailVerified = true
        )
        saveSession(updated, isGoogle = true)
        _currentSession.value = updated
        _authState.value = AuthState.Authenticated(updated)
        checkGoogleProviderSyncStatus()

        if (BuildConfig.DEBUG) {
            Log.i("AuthManager", "Unified account change completed successfully for UID: ${maskUid(originalUid)} (newEmail=${maskEmail(pending)})")
        }
        return Result.success(Unit)
    }

    suspend fun checkAndResumeUnifiedAccountChange(activityContext: Context): Result<Boolean> {
        val confirmed = reloadAndCheckUnifiedEmailConfirmed()
        return Result.success(confirmed)
    }

    suspend fun replaceGoogleProviderWithNewAccount(
        passwordConfirmation: String,
        activityContext: Context
    ): Result<Unit> {
        if (passwordConfirmation.isBlank()) {
            return Result.failure(AuthException(AuthError.PASSWORD_CONFIRMATION_REQUIRED))
        }

        if (isReplacingGoogleProvider) {
            return Result.failure(AuthException(AuthError.GOOGLE_REPLACE_IN_PROGRESS))
        }

        if (BuildConfig.DEBUG) {
            val customReplacer = googleProviderReplacer
            if (customReplacer != null) {
                isReplacingGoogleProvider = true
                return try {
                    customReplacer(passwordConfirmation, activityContext)
                } finally {
                    isReplacingGoogleProvider = false
                }
            }
        }

        val auth = firebaseAuth
        val user = auth?.currentUser
        if (auth == null || user == null) {
            return Result.failure(AuthException(AuthError.NO_ACTIVE_SESSION))
        }

        val userEmail = user.email?.trim()
        if (userEmail.isNullOrBlank()) {
            return Result.failure(AuthException(AuthError.NO_EMAIL_ASSOCIATED))
        }

        // 1. Prevent duplicate concurrent execution
        isReplacingGoogleProvider = true
        try {
            // 2. Record original UID before any mutation
            val originalUid = user.uid

            // 3. Verify user currently has password provider and google.com provider
            val hasPassword = user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
            val hasGoogle = user.providerData.any { it.providerId == "google.com" }
            if (!hasPassword) {
                return Result.failure(AuthException(AuthError.PASSWORD_REQUIRED_BEFORE_GOOGLE_REPLACE))
            }
            if (!hasGoogle) {
                return Result.failure(AuthException(AuthError.GOOGLE_PROVIDER_NOT_LINKED))
            }

            // 4. Reauthenticate with CURRENT email + password confirmation
            val reauthCredential = EmailAuthProvider.getCredential(userEmail, passwordConfirmation)
            val reauthResult = suspendCancellableCoroutine<Result<Unit>> { cont ->
                user.reauthenticate(reauthCredential)
                    .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }
            if (reauthResult.isFailure) {
                val ex = reauthResult.exceptionOrNull()
                return if (ex is FirebaseAuthException && ex.errorCode == "ERROR_WRONG_PASSWORD") {
                    Result.failure(AuthException(AuthError.WRONG_PASSWORD_CHECK_NEW_EMAIL, errorCode = ex.errorCode, cause = ex))
                } else {
                    Result.failure(AuthException(AuthError.PASSWORD_REAUTH_FAILED, detail = ex?.localizedMessage, cause = ex))
                }
            }

            // 5. Launch Google Credential Manager to obtain the NEW Google account credential
            val credentialManager = CredentialManager.create(activityContext)
            val webClientId = getDefaultWebClientId(activityContext)

            val googleIdOptionBuilder = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .setServerClientId(webClientId)

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOptionBuilder.build())
                .build()

            val getCredResponse = try {
                credentialManager.getCredential(activityContext, request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
                return Result.failure(AuthException(AuthError.GOOGLE_PICKER_CANCELLED, cause = e))
            } catch (e: Throwable) {
                return Result.failure(AuthException(AuthError.GOOGLE_CREDENTIAL_FETCH_FAILED, detail = e.localizedMessage ?: e.message, cause = e))
            }

            val cred = getCredResponse.credential
            if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                return Result.failure(AuthException(AuthError.INVALID_GOOGLE_CREDENTIAL_TYPE, detail = cred.type))
            }

            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(cred.data)
            val newGoogleIdToken = googleIdTokenCredential.idToken
            var resolvedGoogleEmail: String? = null
            val rawId = googleIdTokenCredential.id.trim()
            if (rawId.contains("@")) {
                resolvedGoogleEmail = rawId
            }
            if (resolvedGoogleEmail == null) {
                val bEmail = cred.data.getString("email")
                    ?: cred.data.getString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID")
                if (!bEmail.isNullOrBlank() && bEmail.contains("@")) {
                    resolvedGoogleEmail = bEmail.trim()
                }
            }
            if (resolvedGoogleEmail == null && newGoogleIdToken.isNotBlank()) {
                try {
                    val jwtParts = newGoogleIdToken.split(".")
                    if (jwtParts.size >= 2) {
                        val payloadJson = String(
                            android.util.Base64.decode(
                                jwtParts[1],
                                android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP
                            )
                        )
                        val jsonObject = org.json.JSONObject(payloadJson)
                        val tokenEmail = jsonObject.optString("email")
                        if (!tokenEmail.isNullOrBlank() && tokenEmail.contains("@")) {
                            resolvedGoogleEmail = tokenEmail.trim()
                        }
                    }
                } catch (e: Exception) {
                    Log.w("AuthManager", "Could not extract email from idToken JWT: ${e.message}")
                }
            }
            val newGoogleEmail = resolvedGoogleEmail ?: rawId

            // 6. Strict validation: Google email must match the account's NEW email case-insensitively
            if (!newGoogleEmail.equals(userEmail, ignoreCase = true)) {
                return Result.failure(
                    AuthException(
                        AuthError.REPLACE_GOOGLE_EMAIL_MISMATCH,
                        args = listOf(maskEmail(newGoogleEmail), maskEmail(userEmail))
                    )
                )
            }

            val newGoogleCredential = GoogleAuthProvider.getCredential(newGoogleIdToken, null)

            // 7. Unlink old "google.com" provider
            val unlinkResult = suspendCancellableCoroutine<Result<com.google.firebase.auth.AuthResult>> { cont ->
                user.unlink("google.com")
                    .addOnSuccessListener { cont.resume(Result.success(it)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }

            if (unlinkResult.isFailure) {
                val ex = unlinkResult.exceptionOrNull()
                val mappedError = when {
                    ex is FirebaseAuthException && ex.errorCode == "ERROR_REQUIRES_RECENT_LOGIN" ->
                        AuthException(AuthError.REQUIRES_RECENT_LOGIN, errorCode = ex.errorCode, cause = ex)
                    ex is FirebaseAuthException && ex.errorCode == "ERROR_NO_SUCH_PROVIDER" ->
                        AuthException(AuthError.GOOGLE_PROVIDER_NOT_LINKED, errorCode = ex.errorCode, cause = ex)
                    else ->
                        AuthException(AuthError.UNIFIED_UNLINK_OLD_GOOGLE_FAILED, detail = ex?.localizedMessage ?: ex?.message, cause = ex)
                }
                return Result.failure(mappedError)
            }

            // 8. Immediately link NEW Google credential
            val linkResult = suspendCancellableCoroutine<Result<com.google.firebase.auth.AuthResult>> { cont ->
                user.linkWithCredential(newGoogleCredential)
                    .addOnSuccessListener { cont.resume(Result.success(it)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }

            if (linkResult.isFailure) {
                val ex = linkResult.exceptionOrNull()
                val mappedError = when {
                    ex is FirebaseAuthException && ex.errorCode == "ERROR_CREDENTIAL_ALREADY_IN_USE" ->
                        AuthException(AuthError.REPLACE_GOOGLE_ALREADY_IN_USE, args = listOf(maskEmail(newGoogleEmail)), errorCode = ex.errorCode, cause = ex)
                    ex is FirebaseAuthException && ex.errorCode == "ERROR_PROVIDER_ALREADY_LINKED" ->
                        AuthException(AuthError.GOOGLE_PROVIDER_ALREADY_LINKED, errorCode = ex.errorCode, cause = ex)
                    ex is FirebaseAuthException && ex.errorCode == "ERROR_NETWORK_REQUEST_FAILED" ->
                        AuthException(AuthError.UNIFIED_NETWORK_LINK_FAILED, errorCode = ex.errorCode, cause = ex)
                    ex is FirebaseAuthException && ex.errorCode == "ERROR_INVALID_CREDENTIAL" ->
                        AuthException(AuthError.GOOGLE_CREDENTIAL_INVALID_OR_EXPIRED, errorCode = ex.errorCode, cause = ex)
                    else ->
                        AuthException(AuthError.REPLACE_GOOGLE_LINK_FAILED_SAFE, detail = ex?.localizedMessage ?: ex?.message, cause = ex)
                }
                return Result.failure(mappedError)
            }

            // 9. Reload Firebase user and verify refreshed state
            val reloadResult = suspendCancellableCoroutine<Result<Unit>> { cont ->
                user.reload()
                    .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }
            if (reloadResult.isFailure) {
                Log.w("AuthManager", "User reload after Google link warning: ${reloadResult.exceptionOrNull()?.message}")
            }

            val refreshedUser = auth.currentUser ?: user

            // Verify UID is exactly unchanged
            if (refreshedUser.uid != originalUid) {
                Log.e("AuthManager", "CRITICAL WARNING: UID mismatch after Google link! original=${maskUid(originalUid)}, new=${maskUid(refreshedUser.uid)}")
            }

            // Update photo in Firestore if Google provided a new photo
            val newGooglePhoto = googleIdTokenCredential.profilePictureUri?.toString()
                ?: refreshedUser.providerData.firstOrNull { it.providerId == "google.com" }?.photoUrl?.toString()
                ?: refreshedUser.photoUrl?.toString()
            if (newGooglePhoto != null) {
                updateFirebaseUserPhoto(newGooglePhoto)
                prefs.edit().putString("google_photo_url_$originalUid", newGooglePhoto).apply()
                syncEmailAndPhotoToFirestore(originalUid, userEmail, newGooglePhoto)
            }

            // Update local session state
            prefs.edit()
                .putBoolean(KEY_IS_GOOGLE_USER, true)
                .putBoolean(KEY_HAS_PASSWORD_PROVIDER, true)
                .apply()
            _isGoogleUserFlow.value = true
            _hasPasswordProviderFlow.value = true

            val updatedSession = UserSession(
                userId = originalUid,
                email = userEmail,
                displayName = _currentSession.value?.displayName ?: refreshedUser.displayName ?: userEmail.substringBefore('@'),
                photoUrl = newGooglePhoto ?: _currentSession.value?.photoUrl,
                isLocalOnly = false,
                isEmailVerified = true
            )
            saveSession(updatedSession, isGoogle = true)
            _currentSession.value = updatedSession
            _authState.value = AuthState.Authenticated(updatedSession)

            if (BuildConfig.DEBUG) {
                Log.i("AuthManager", "Google provider successfully replaced with NEW Google identity on UID ${maskUid(originalUid)}. Google email=${maskEmail(newGoogleEmail)}")
            }
            return Result.success(Unit)
        } finally {
            isReplacingGoogleProvider = false
        }
    }

    suspend fun deleteAccountWithPassword(
        password: String,
        onCleanLocalData: suspend (String) -> Unit
    ): Result<Unit> {
        val auth = firebaseAuth
        val user = auth?.currentUser
        val ops = if (BuildConfig.DEBUG) testFirebaseOps else null
        val debugAuthDeleter = if (BuildConfig.DEBUG) authUserDeleter else null
        val debugFirestoreDeleter = if (BuildConfig.DEBUG) firestoreDeleter else null
        val hasDebugTestHooks = BuildConfig.DEBUG && (ops != null || (debugFirestoreDeleter != null && debugAuthDeleter != null))

        if ((auth == null || user == null) && !hasDebugTestHooks) {
            return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        }

        val uid = user?.uid ?: _currentSession.value?.userId
            ?: return Result.failure(AuthException(AuthError.NO_ACTIVE_SESSION))

        if (password.isBlank()) {
            return Result.failure(AuthException(AuthError.PASSWORD_CANNOT_BE_EMPTY))
        }

        if (auth != null && user != null) {
            val email = user.email ?: _currentSession.value?.email
            if (email.isNullOrBlank()) {
                return Result.failure(AuthException(AuthError.NO_EMAIL_ASSOCIATED))
            }

            // 1. Re-authenticate user and force-refresh ID token before deletion
            val credential = EmailAuthProvider.getCredential(email, password)
            val reauthResult = suspendCancellableCoroutine<Result<Unit>> { cont ->
                user.reauthenticate(credential)
                    .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }
            if (reauthResult.isFailure) {
                return reauthResult
            }

            val tokenRefreshResult = suspendCancellableCoroutine<Result<Unit>> { cont ->
                user.getIdToken(true)
                    .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }
            if (tokenRefreshResult.isFailure) {
                return tokenRefreshResult
            }

            // 2. Delete Firestore data under users/{uid} while authenticated
            // CRITICAL: Firestore rules require an active authenticated token.
            val firestoreResult = deleteFirestoreUserData(uid)
            if (firestoreResult.isFailure) {
                Log.e("AuthManager", "Firestore deletion failed; aborting account deletion: ${firestoreResult.exceptionOrNull()?.message}")
                return firestoreResult
            }

            // 3. Delete Firebase Auth user account BEFORE wiping local Room data
            val deleteAuthResult = debugAuthDeleter?.invoke(user)
                ?: suspendCancellableCoroutine<Result<Unit>> { cont ->
                    user.delete()
                        .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                        .addOnFailureListener { cont.resume(Result.failure(it)) }
                }
            if (deleteAuthResult.isFailure) {
                val authCause = deleteAuthResult.exceptionOrNull()
                Log.e("AuthManager", "Firebase Auth deletion failed after cloud wipe; local data preserved and marked dirty: ${authCause?.message}")
                recoverLocalSyncStateAfterPartialDeletion(uid)
                return Result.failure(
                    AuthException(
                        error = AuthError.CLOUD_WIPED_AUTH_DELETE_FAILED,
                        detail = authCause?.localizedMessage ?: authCause?.message,
                        cause = authCause
                    )
                )
            }

            // 4. Delete local Room database data ONLY after remote Auth deletion succeeds
            try {
                onCleanLocalData(uid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AuthManager", "Error cleaning local data", e)
                return Result.failure(e)
            }
        } else if (BuildConfig.DEBUG && hasDebugTestHooks) {
            val email = ops?.getCurrentEmail() ?: _currentSession.value?.email ?: ""
            if (ops != null) {
                val reauthResult = ops.reauthenticate(email, password)
                if (reauthResult.isFailure) {
                    return reauthResult
                }
            }
            val firestoreResult = deleteFirestoreUserData(uid)
            if (firestoreResult.isFailure) {
                Log.e("AuthManager", "Firestore deletion failed in debug test mode; aborting: ${firestoreResult.exceptionOrNull()?.message}")
                return firestoreResult
            }
            if (debugAuthDeleter != null) {
                val dummyUser: FirebaseUser? = null
                @Suppress("UNCHECKED_CAST")
                val deleteAuthResult = (debugAuthDeleter as (suspend (FirebaseUser?) -> Result<Unit>)).invoke(dummyUser)
                if (deleteAuthResult.isFailure) {
                    val authCause = deleteAuthResult.exceptionOrNull()
                    Log.e("AuthManager", "Debug Auth deletion failed after cloud wipe; local data preserved and marked dirty: ${authCause?.message}")
                    recoverLocalSyncStateAfterPartialDeletion(uid)
                    return Result.failure(
                        AuthException(
                            error = AuthError.CLOUD_WIPED_AUTH_DELETE_FAILED,
                            detail = authCause?.localizedMessage ?: authCause?.message,
                            cause = authCause
                        )
                    )
                }
            }
            try {
                onCleanLocalData(uid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return Result.failure(e)
            }
        } else {
            return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        }

        // 5. Clear local session & state ONLY after all required deletion steps succeed
        prefs.edit()
            .remove("google_photo_url_$uid")
            .remove("custom_display_name_$uid")
            .apply()
        clearSession(forceClearPendingUnified = true)
        _currentSession.value = null
        _authState.value = AuthState.Unauthenticated
        return Result.success(Unit)
    }

    suspend fun deleteAccountWithGoogle(
        activityContext: Context,
        onCleanLocalData: suspend (String) -> Unit
    ): Result<Unit> {
        val auth = firebaseAuth
        val user = auth?.currentUser
        val hasDebugGoogleHook = BuildConfig.DEBUG && googleReauthenticator != null
        if ((auth == null || user == null) && !hasDebugGoogleHook) {
            return Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        }
        val uid = user?.uid ?: _currentSession.value?.userId
            ?: return Result.failure(AuthException(AuthError.NO_ACTIVE_SESSION))

        // 1. Re-authenticate via Google and force-refresh ID token
        val reauthResult = reauthenticateWithGoogle(activityContext)
        if (reauthResult.isFailure) {
            Log.e("AuthManager", "Google re-authentication failed; aborting account deletion: ${reauthResult.exceptionOrNull()?.message}")
            return reauthResult
        }
        if (user != null) {
            val tokenRefreshResult = suspendCancellableCoroutine<Result<Unit>> { cont ->
                user.getIdToken(true)
                    .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }
            if (tokenRefreshResult.isFailure) {
                return tokenRefreshResult
            }
        }

        // 2. Delete Firestore data under users/{uid} while authenticated
        // CRITICAL: Firestore rules require an active authenticated token.
        val firestoreResult = deleteFirestoreUserData(uid)
        if (firestoreResult.isFailure) {
            Log.e("AuthManager", "Firestore deletion failed; aborting account deletion: ${firestoreResult.exceptionOrNull()?.message}")
            return firestoreResult
        }

        // 3. Delete Firebase Auth user account BEFORE wiping local Room data
        val debugAuthDeleter = if (BuildConfig.DEBUG) authUserDeleter else null
        val deleteAuthResult = if (user != null) {
            debugAuthDeleter?.invoke(user)
                ?: suspendCancellableCoroutine<Result<Unit>> { cont ->
                    user.delete()
                        .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                        .addOnFailureListener { cont.resume(Result.failure(it)) }
                }
        } else if (BuildConfig.DEBUG && debugAuthDeleter != null) {
            // For unit testing when user object is null but deleter hook is provided
            val dummyUser: FirebaseUser? = null
            @Suppress("UNCHECKED_CAST")
            (debugAuthDeleter as (suspend (FirebaseUser?) -> Result<Unit>)).invoke(dummyUser)
        } else {
            Result.failure(AuthException(AuthError.FIREBASE_SESSION_UNAVAILABLE))
        }
        if (deleteAuthResult.isFailure) {
            val authCause = deleteAuthResult.exceptionOrNull()
            Log.e("AuthManager", "Firebase Auth deletion failed after cloud wipe; local data preserved and marked dirty: ${authCause?.message}")
            recoverLocalSyncStateAfterPartialDeletion(uid)
            return Result.failure(
                AuthException(
                    error = AuthError.CLOUD_WIPED_AUTH_DELETE_FAILED,
                    detail = authCause?.localizedMessage ?: authCause?.message,
                    cause = authCause
                )
            )
        }

        // 4. Delete local Room database data ONLY after Auth deletion succeeds
        try {
            onCleanLocalData(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AuthManager", "Error cleaning local data", e)
            return Result.failure(e)
        }

        // 5. Clear local session & state ONLY after all required deletion steps succeed
        prefs.edit()
            .remove("google_photo_url_$uid")
            .remove("custom_display_name_$uid")
            .apply()
        clearSession(forceClearPendingUnified = true)
        _currentSession.value = null
        _authState.value = AuthState.Unauthenticated
        return Result.success(Unit)
    }

    fun enterGuestMode(): UserSession {
        val guestSession = UserSession(
            userId = "guest",
            email = null,
            displayName = null,
            photoUrl = null,
            isLocalOnly = true,
            isEmailVerified = true
        )
        _currentSession.value = guestSession
        _authState.value = AuthState.Authenticated(guestSession)
        return guestSession
    }

    fun isGuestMode(): Boolean {
        return _currentSession.value?.userId == "guest" || _currentSession.value?.isLocalOnly == true
    }

    suspend fun deleteFirestoreUserData(userId: String): Result<Unit> {
        if (userId.isBlank()) {
            return Result.failure(AuthException(AuthError.USER_ID_BLANK))
        }

        // Check for test/injected deleter
        if (BuildConfig.DEBUG) {
            val customDeleter = firestoreDeleter
            if (customDeleter != null) {
                return customDeleter(userId)
            }
        }

        if (FirebaseApp.getApps(context).isEmpty()) {
            Log.w("AuthManager", "FirebaseApp not initialized; skipping remote Firestore deletion")
            return Result.success(Unit)
        }

        return try {
            val db = FirebaseFirestore.getInstance()
            deleteFirestoreUserDataWithDb(userId, db)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AuthManager", "Firestore deletion failed for user ${maskUid(userId)}", e)
            Result.failure(e)
        }
    }

    suspend fun deleteFirestoreUserDataWithDb(
        userId: String,
        db: FirebaseFirestore,
        batchLimit: Long = 100L
    ): Result<Unit> {
        if (userId.isBlank()) {
            return Result.failure(AuthException(AuthError.USER_ID_BLANK))
        }

        return try {
            // Strict UID isolation: Root document scoped exclusively to current user's UID
            val userDoc = db.collection("users").document(userId)
            val collections = listOf("people", "transactions", "repayments")

            for (collName in collections) {
                val collRef = userDoc.collection(collName)
                FirestoreCollectionPaginator.deletePagesUntilEmpty(
                    pageSize = batchLimit,
                    fetchPage = { limit ->
                        val snapshot = suspendCancellableCoroutine<QuerySnapshot> { cont ->
                            collRef.limit(limit).get()
                                .addOnSuccessListener { cont.resume(it) }
                                .addOnFailureListener { cont.resumeWithException(it) }
                        }
                        snapshot.documents
                    },
                    deleteBatch = { docs ->
                        val batch = db.batch()
                        for (doc in docs) {
                            batch.delete(doc.reference)
                        }
                        val committed = withTimeoutOrNull(10_000L) {
                            suspendCancellableCoroutine<Unit> { cont ->
                                batch.commit()
                                    .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                                    .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
                            }
                            true
                        } ?: false
                        if (!committed) {
                            Log.e("AuthManager", "Timed out committing Firestore deletion batch for $collName after 10s")
                            throw AuthException(AuthError.DELETE_CLOUD_DATA_TIMEOUT, detail = collName)
                        }
                    }
                )
            }

            // Finally, delete the root document /users/{userId}
            val rootDeleted = withTimeoutOrNull(10_000L) {
                suspendCancellableCoroutine<Unit> { cont ->
                    userDoc.delete()
                        .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                        .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
                }
                true
            } ?: false
            if (!rootDeleted) {
                Log.e("AuthManager", "Timed out deleting Firestore root user document after 10s")
                throw AuthException(AuthError.DELETE_CLOUD_DATA_TIMEOUT, detail = "users/$userId")
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AuthManager", "Failed to delete Firestore data for user ${maskUid(userId)}", e)
            Result.failure(e)
        }
    }

    private suspend fun recoverLocalSyncStateAfterPartialDeletion(uid: String) {
        try {
            FirestoreSyncManager.resetSyncCursor(context, uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AuthManager", "Failed resetting sync cursor after partial deletion: ${e.message}", e)
        }
        try {
            withContext(Dispatchers.IO) {
                val db = getDb()
                db.withTransaction {
                    db.personDao().markAllPeopleDirtyForUser(uid)
                    db.transactionDao().markAllTransactionsDirtyForUser(uid)
                    db.repaymentDao().markAllRepaymentsDirtyForUser(uid)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AuthManager", "Failed marking local data dirty after partial deletion: ${e.message}", e)
        }
    }

    companion object {
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_PHOTO_URL = "photo_url"
        private const val KEY_IS_LOCAL = "is_local"
        private const val KEY_IS_EMAIL_VERIFIED = "is_email_verified"
        private const val KEY_IS_GOOGLE_USER = "is_google_user"
        private const val KEY_HAS_PASSWORD_PROVIDER = "has_password_provider"
        private const val KEY_PENDING_EMAIL = "pending_email"

        /**
         * Cleans and normalizes email input:
         * - Strips zero-width and invisible characters (\u200B-\u200D, \uFEFF)
         * - Strips bidirectional formatting characters common when copying text in Arabic (\u200E, \u200F, \u061C, \u202A-\u202E)
         * - Trims surrounding whitespace
         * - Normalizes to lowercase
         */
        fun sanitizeEmail(rawEmail: String): String {
            return rawEmail
                .replace("[\u200B-\u200D\uFEFF\u200E\u200F\u061C\u202A-\u202E]".toRegex(), "")
                .trim()
                .lowercase()
        }

        fun maskEmail(email: String?): String {
            if (email.isNullOrBlank()) return "N/A"
            val parts = email.split("@")
            if (parts.size != 2) return "***"
            val name = parts[0]
            val domain = parts[1]
            val maskedName = when {
                name.length <= 2 -> "${name.first()}***"
                name.length <= 4 -> "${name.take(1)}***${name.takeLast(1)}"
                else -> "${name.take(2)}***${name.takeLast(1)}"
            }
            return "$maskedName@$domain"
        }

        fun maskUid(uid: String?): String {
            if (uid.isNullOrBlank()) return "N/A"
            return if (uid.length <= 6) {
                "${uid.take(2)}***"
            } else {
                "${uid.take(3)}***${uid.takeLast(3)}"
            }
        }
    }
}

