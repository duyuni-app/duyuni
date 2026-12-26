package com.duyuni.app

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AuthError
import com.duyuni.app.data.AuthException
import com.duyuni.app.data.AuthManager
import com.duyuni.app.data.AuthState
import com.duyuni.app.data.FirestoreCollectionPaginator
import com.duyuni.app.data.UserSession
import com.duyuni.app.ui.dialogs.DeleteAccountDialog
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccountDeletionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var authManager: AuthManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        authManager = AuthManager(context)
    }

    /**
     * Requirement 9.a: Firestore deletion failure must prevent user.delete().
     * If remote Firestore deletion fails or is incomplete, the deletion flow must abort immediately,
     * Firebase user.delete() must NOT be called, local Room data must NOT be wiped,
     * and the active session must remain intact for retry.
     */
    @Test
    fun testFirestoreDeletionFailurePreventsAuthUserDeleteAndPreservesSession() = runBlocking {
        val testSession = UserSession(
            userId = "user_test_123",
            email = "test@example.com",
            displayName = "مستخدم تجريبي",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(testSession)
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override fun getCurrentEmail(): String = "test@example.com"
        }

        // Inject Firestore deleter that fails with a network exception
        authManager.firestoreDeleter = { uid ->
            Result.failure(IOException("Firestore network connection timed out"))
        }

        var authUserDeleted = false
        authManager.authUserDeleter = { user ->
            authUserDeleted = true
            Result.success(Unit)
        }

        var localDataCleaned = false
        val result = authManager.deleteAccountWithPassword("dummy_secret") { uid ->
            localDataCleaned = true
        }

        // 1. Result must be failure
        assertTrue("Deletion flow must return failure when Firestore fails", result.isFailure)
        assertEquals(
            "Firestore network connection timed out",
            result.exceptionOrNull()?.message
        )

        // 2. Auth user delete must NOT have been called
        assertFalse("CRITICAL: Firebase Auth user.delete() must NEVER be called after Firestore failure", authUserDeleted)

        // 3. Local data must NOT have been cleaned
        assertFalse("Local data must NOT be cleaned when remote Firestore deletion fails", localDataCleaned)

        // 4. User session must remain intact so the operation can be retried safely
        assertNotNull("Session must remain intact after Firestore deletion failure", authManager.currentSession.value)
        assertEquals("user_test_123", authManager.currentSession.value?.userId)
        assertTrue("Auth state must remain Authenticated", authManager.authState.value is AuthState.Authenticated)
    }

    /**
     * Requirement 9.b: Multiple batches/pages of Firestore records are all processed.
     * When collections have more documents than a single batch limit (e.g. 250 items with batch size 100),
     * pagination must fetch and delete every page until the collection is completely empty (0 documents remaining).
     */
    @Test
    fun testMultipleBatchesAndPagesOfFirestoreRecordsAreAllProcessed() = runBlocking {
        // Simulate a collection containing 250 documents
        val allDocumentsInCollection = (1..250).map { "doc_id_$it" }.toMutableList()
        val deletedDocBatches = mutableListOf<List<String>>()
        val batchLimit = 100L

        val totalDeleted = FirestoreCollectionPaginator.deletePagesUntilEmpty(
            pageSize = batchLimit,
            fetchPage = { limit ->
                // Fetch next chunk of up to `limit` items
                val page = allDocumentsInCollection.take(limit.toInt()).toList()
                page
            },
            deleteBatch = { batchDocs ->
                // Commit deletion batch
                deletedDocBatches.add(batchDocs)
                allDocumentsInCollection.removeAll(batchDocs)
            }
        )

        // Verifications:
        // 1. All 250 documents must be deleted
        assertEquals(250, totalDeleted)
        assertTrue("Collection must be completely empty after paginated deletion", allDocumentsInCollection.isEmpty())

        // 2. Exactly 3 deletion batches must have been executed (100, 100, 50)
        assertEquals(3, deletedDocBatches.size)
        assertEquals(100, deletedDocBatches[0].size)
        assertEquals(100, deletedDocBatches[1].size)
        assertEquals(50, deletedDocBatches[2].size)
    }

    /**
     * Requirement 9.b (error handling): If any batch commit fails, it must NEVER be swallowed.
     * Execution must stop immediately and throw the exception.
     */
    @Test
    fun testFirestorePaginationDoesNotSwallowExceptions() = runBlocking {
        val simulatedCollection = (1..150).map { "doc_$it" }.toMutableList()
        var batchCount = 0

        try {
            FirestoreCollectionPaginator.deletePagesUntilEmpty(
                pageSize = 50L,
                fetchPage = { limit ->
                    simulatedCollection.take(limit.toInt()).toList()
                },
                deleteBatch = { batchDocs ->
                    batchCount++
                    if (batchCount == 2) {
                        throw IOException("WriteBatch commit failure on page 2")
                    }
                    simulatedCollection.removeAll(batchDocs)
                }
            )
            fail("Expected exception to be thrown, but pagination swallowed the exception!")
        } catch (e: IOException) {
            assertEquals("WriteBatch commit failure on page 2", e.message)
        }

        // Verify it stopped on failure and did not continue to page 3
        assertEquals(2, batchCount)
        assertEquals(100, simulatedCollection.size) // Only first batch was deleted
    }

    /**
     * Requirement 9.c: Successful deletion proceeds in the strictly safe sequence:
     * 1. Re-authenticate
     * 2. Delete Firestore remote user data
     * 3. Delete Firebase Auth user account
     * 4. Delete local Room user data
     * 5. Clear local session
     */
    @Test
    fun testSuccessfulDeletionProceedsToFirebaseAuthDeletionAndClearsSession() = runBlocking {
        val testSession = UserSession(
            userId = "user_success_456",
            email = "success@example.com",
            displayName = "مستخدم ناجح",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(testSession)
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override fun getCurrentEmail(): String = "success@example.com"
        }

        val executionOrder = mutableListOf<String>()

        authManager.firestoreDeleter = { uid ->
            executionOrder.add("firestore_deleted:$uid")
            Result.success(Unit)
        }

        var authDeleted = false
        authManager.authUserDeleter = { user ->
            authDeleted = true
            executionOrder.add("auth_deleted")
            Result.success(Unit)
        }

        val result = authManager.deleteAccountWithPassword("valid_password") { uid ->
            executionOrder.add("local_room_deleted:$uid")
        }

        assertTrue("Deletion must succeed when all steps succeed", result.isSuccess)
        assertTrue("Firebase Auth deletion must be invoked", authDeleted)

        // Verify order: Firestore -> Firebase Auth -> Local Room -> Clear session
        assertEquals(
            listOf(
                "firestore_deleted:user_success_456",
                "auth_deleted",
                "local_room_deleted:user_success_456"
            ),
            executionOrder
        )

        // Verify session is cleared after complete success
        assertNull("Session must be null after successful account deletion", authManager.currentSession.value)
        assertTrue("Auth state must be Unauthenticated", authManager.authState.value is AuthState.Unauthenticated)
    }

    /**
     * If Firebase Auth deletion fails during password account deletion,
     * local Room data must NOT be wiped and the user session must remain intact.
     */
    @Test
    fun testAuthDeletionFailurePreservesLocalRoomDataAndSessionForPasswordUser() = runBlocking {
        val testSession = UserSession(
            userId = "user_auth_fail_101",
            email = "authfail@example.com",
            displayName = "مستخدم فشل الحذف",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(testSession)
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override fun getCurrentEmail(): String = "authfail@example.com"
        }

        authManager.firestoreDeleter = { Result.success(Unit) }
        authManager.authUserDeleter = {
            Result.failure(IllegalStateException("FirebaseAuthRecentLoginRequiredException"))
        }

        var localRoomCleaned = false
        val result = authManager.deleteAccountWithPassword("valid_password") {
            localRoomCleaned = true
        }

        assertTrue("Deletion must fail when Firebase Auth deletion fails", result.isFailure)
        assertFalse("Local Room data must NOT be wiped if Auth deletion fails", localRoomCleaned)
        assertNotNull("Session must remain intact after Auth deletion failure", authManager.currentSession.value)
        assertEquals("user_auth_fail_101", authManager.currentSession.value?.userId)
        assertTrue("Auth state must remain Authenticated", authManager.authState.value is AuthState.Authenticated)
    }

    /**
     * Requirement 9.d: UID isolation is preserved.
     * Remote deletion must only target documents strictly under /users/{currentUserId}/.
     * Blank or invalid user IDs must be rejected immediately without making any remote calls.
     */
    @Test
    fun testUidIsolationIsPreserved() = runBlocking {
        // Blank or invalid UID must fail immediately
        val blankResult = authManager.deleteFirestoreUserData("")
        assertTrue("Blank UID must fail", blankResult.isFailure)
        val blankEx = blankResult.exceptionOrNull() as? AuthException
        assertEquals("Must be AuthError.USER_ID_BLANK", AuthError.USER_ID_BLANK, blankEx?.error)

        val whitespaceResult = authManager.deleteFirestoreUserData("   ")
        assertTrue("Whitespace UID must fail", whitespaceResult.isFailure)

        // Verify target path verification: only target user's UID is passed and processed
        val targetUid = "user_isolation_789"
        var passedUid: String? = null
        authManager.firestoreDeleter = { uid ->
            passedUid = uid
            // Ensure no other user's path is accessed
            assertTrue("Path must strictly belong to target user", uid == targetUid)
            Result.success(Unit)
        }

        val deleteResult = authManager.deleteFirestoreUserData(targetUid)
        assertTrue(deleteResult.isSuccess)
        assertEquals(targetUid, passedUid)
    }

    /**
     * Requirement 9.C.1: Google-authenticated user:
     * - Uses Google re-authentication (not password).
     * - Successful Google re-auth proceeds through Firestore -> Auth -> Room -> Session.
     */
    @Test
    fun testGoogleAuthenticatedUserUsesGoogleReauth() = runBlocking {
        val googleSession = UserSession(
            userId = "google_user_123",
            email = "google_user@gmail.com",
            displayName = "مستخدم جوجل",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(googleSession)
        authManager.isGoogleUserOverride = true

        val executionOrder = mutableListOf<String>()

        var googleReauthCalled = false
        authManager.googleReauthenticator = { user, ctx ->
            googleReauthCalled = true
            executionOrder.add("google_reauth")
            Result.success(Unit)
        }

        var firestoreCalled = false
        authManager.firestoreDeleter = { uid ->
            firestoreCalled = true
            executionOrder.add("firestore_deleted")
            Result.success(Unit)
        }
        authManager.authUserDeleter = {
            executionOrder.add("auth_deleted")
            Result.success(Unit)
        }

        var roomCleaned = false
        val result = authManager.deleteAccountWithGoogle(context) { uid ->
            roomCleaned = true
            executionOrder.add("local_room_deleted")
        }

        assertTrue("Google account deletion must succeed when all steps succeed", result.isSuccess)
        assertTrue("Google re-authentication must be invoked", googleReauthCalled)
        assertTrue("Firestore deletion must be invoked after Google re-auth", firestoreCalled)
        assertTrue("Local Room cleanup must be invoked", roomCleaned)
        assertEquals(
            listOf("google_reauth", "firestore_deleted", "auth_deleted", "local_room_deleted"),
            executionOrder
        )
        assertNull("Session must be cleared after successful deletion", authManager.currentSession.value)
        assertTrue("Auth state must be Unauthenticated", authManager.authState.value is AuthState.Unauthenticated)
    }

    /**
     * If Firebase Auth deletion fails during Google account deletion,
     * local Room data must NOT be wiped and the session must remain intact.
     */
    @Test
    fun testAuthDeletionFailurePreservesLocalRoomDataAndSessionForGoogleUser() = runBlocking {
        val googleSession = UserSession(
            userId = "google_user_auth_fail_202",
            email = "authfail_google@gmail.com",
            displayName = "مستخدم جوجل",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(googleSession)
        authManager.isGoogleUserOverride = true

        authManager.googleReauthenticator = { _, _ -> Result.success(Unit) }
        authManager.firestoreDeleter = { Result.success(Unit) }
        authManager.authUserDeleter = {
            Result.failure(IllegalStateException("Auth deletion rejected"))
        }

        var localRoomCleaned = false
        val result = authManager.deleteAccountWithGoogle(context) {
            localRoomCleaned = true
        }

        assertTrue("Google deletion must fail when Firebase Auth deletion fails", result.isFailure)
        assertFalse("Local Room data must NOT be wiped if Auth deletion fails", localRoomCleaned)
        assertNotNull("Session must remain intact after Auth deletion failure", authManager.currentSession.value)
        assertEquals("google_user_auth_fail_202", authManager.currentSession.value?.userId)
        assertTrue("Auth state must remain Authenticated", authManager.authState.value is AuthState.Authenticated)
    }

    /**
     * Requirement 9.C.3: Failed Google re-authentication:
     * - Deletion stops immediately.
     * - Firebase Auth account remains.
     * - Firestore data remains (deleter is NEVER called).
     * - Room data remains (cleanup is NEVER called).
     * - Session remains intact.
     */
    @Test
    fun testFailedGoogleReauthStopsDeletionAndPreservesEverything() = runBlocking {
        val googleSession = UserSession(
            userId = "google_user_abort_999",
            email = "abort_google@gmail.com",
            displayName = "مستخدم متراجع",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(googleSession)
        authManager.isGoogleUserOverride = true

        // Simulate user cancelling or failure in Google Re-auth
        authManager.googleReauthenticator = { user, ctx ->
            Result.failure(Exception("Google Sign-In cancelled by user"))
        }

        var firestoreCalled = false
        authManager.firestoreDeleter = { uid ->
            firestoreCalled = true
            Result.success(Unit)
        }

        var authUserDeleted = false
        authManager.authUserDeleter = { user ->
            authUserDeleted = true
            Result.success(Unit)
        }

        var localCleaned = false
        val result = authManager.deleteAccountWithGoogle(context) { uid ->
            localCleaned = true
        }

        // 1. Result must be failure
        assertTrue("Deletion must fail when Google re-auth fails", result.isFailure)
        assertEquals("Google Sign-In cancelled by user", result.exceptionOrNull()?.message)

        // 2. Critical: Firestore MUST NOT be called
        assertFalse("Firestore data must remain untouched if Google re-auth fails", firestoreCalled)

        // 3. Critical: Local data MUST NOT be cleaned
        assertFalse("Local Room data must remain untouched if Google re-auth fails", localCleaned)

        // 4. Critical: Firebase Auth user MUST NOT be deleted
        assertFalse("Firebase Auth account must remain untouched if Google re-auth fails", authUserDeleted)

        // 5. Session & Auth state MUST remain intact
        assertNotNull("Session must remain intact after Google re-auth failure", authManager.currentSession.value)
        assertEquals("google_user_abort_999", authManager.currentSession.value?.userId)
        assertTrue("Auth state must remain Authenticated", authManager.authState.value is AuthState.Authenticated)
    }

    /**
     * Requirement 9.C.4: Google user + Firestore deletion failure:
     * - Firebase Auth account is NOT deleted.
     * - Room data is NOT cleaned.
     * - Session remains intact.
     */
    @Test
    fun testGoogleUserFirestoreFailurePreventsAuthDeletion() = runBlocking {
        val googleSession = UserSession(
            userId = "google_user_firestore_fail_555",
            email = "firestore_fail@gmail.com",
            displayName = "مستخدم فشل الفايرستور",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(googleSession)
        authManager.isGoogleUserOverride = true

        authManager.googleReauthenticator = { user, ctx ->
            Result.success(Unit)
        }

        authManager.firestoreDeleter = { uid ->
            Result.failure(IOException("Simulated Firestore timeout"))
        }

        var authUserDeleted = false
        authManager.authUserDeleter = { user ->
            authUserDeleted = true
            Result.success(Unit)
        }

        var localCleaned = false
        val result = authManager.deleteAccountWithGoogle(context) { uid ->
            localCleaned = true
        }

        assertTrue("Deletion must fail when Firestore fails", result.isFailure)
        assertFalse("Firebase Auth user must NEVER be deleted when Firestore deletion fails", authUserDeleted)
        assertFalse("Local Room data must NOT be wiped when Firestore deletion fails", localCleaned)
        assertNotNull("Session must remain intact", authManager.currentSession.value)
    }

    /**
     * Requirement 9.F: Verify font sizes:
     * - Small = 0.85x
     * - Medium = 1.00x
     * - Large = 1.15x
     */
    @Test
    fun testAppFontSizeScalingFactors() {
        assertEquals(0.85f, com.duyuni.app.util.AppFontSize.SMALL.scaleFactor, 0.001f)
        assertEquals(1.00f, com.duyuni.app.util.AppFontSize.MEDIUM.scaleFactor, 0.001f)
        assertEquals(1.15f, com.duyuni.app.util.AppFontSize.LARGE.scaleFactor, 0.001f)
    }

    /**
     * Requirement 9.D & 9.E: Verify Welcome Image & Launcher Icon resources exist and are distinct.
     */
    @Test
    fun testWelcomeImageAndLauncherAssetsExist() {
        val welcomeDrawable = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.duyuni_welcome_image)
        assertNotNull("duyuni_welcome_image drawable must exist", welcomeDrawable)

        val iconSourceDrawable = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.duyuni_icon_source)
        assertNotNull("duyuni_icon_source drawable must exist", iconSourceDrawable)
    }

    /**
     * Requirement 9.C.1: Google-authenticated user:
     * - Password dialog/field is NOT displayed.
     * - Google confirmation UI is displayed.
     */
    @Test
    fun testDeleteAccountDialogShowsNoPasswordFieldForGoogleUser() {
        composeTestRule.setContent {
            DeleteAccountDialog(
                isGoogleUser = true,
                onDismiss = {},
                onDeleteWithPassword = { Result.success(Unit) },
                onDeleteWithGoogle = { Result.success(Unit) }
            )
        }

        // 1. Password input must NOT exist
        composeTestRule.onAllNodesWithTag("delete_account_password_input").assertCountEquals(0)

        // 2. Google authentication confirmation indicator and confirm button are both displayed with the Google text
        composeTestRule.onAllNodesWithText("تأكيد الهوية باستخدام Google").assertCountEquals(2)
        composeTestRule.onNodeWithTag("confirm_delete_account_button").assertIsDisplayed()
    }

    /**
     * Requirement 9.C.2: Email/password user:
     * - Password input is displayed.
     * - Password re-authentication remains available.
     */
    @Test
    fun testDeleteAccountDialogShowsPasswordFieldForEmailPasswordUser() {
        composeTestRule.setContent {
            DeleteAccountDialog(
                isGoogleUser = false,
                onDismiss = {},
                onDeleteWithPassword = { Result.success(Unit) },
                onDeleteWithGoogle = { Result.success(Unit) }
            )
        }

        // 1. Password input MUST exist for email/password users
        composeTestRule.onNodeWithTag("delete_account_password_input").assertIsDisplayed()

        // 2. Standard final deletion button must exist
        composeTestRule.onNodeWithTag("confirm_delete_account_button").assertIsDisplayed()
    }

    @Test
    fun testSignOutAndDeleteAccountClearCachedUserProfilePrefs() = runBlocking {
        val uid = "uid_cleanup_test_99"
        val prefs = context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("google_photo_url_$uid", "https://example.com/photo.jpg")
            .putString("custom_display_name_$uid", "Custom Name")
            .commit()

        authManager.setSessionForTesting(
            UserSession(
                userId = uid,
                email = "cleanup@duyuni.com",
                displayName = "Custom Name",
                photoUrl = "https://example.com/photo.jpg",
                isLocalOnly = false,
                isEmailVerified = true
            )
        )

        authManager.signOut()

        assertFalse(prefs.contains("google_photo_url_$uid"))
        assertFalse(prefs.contains("custom_display_name_$uid"))

        // Also verify deleteAccountWithPassword removes them
        prefs.edit()
            .putString("google_photo_url_$uid", "https://example.com/photo2.jpg")
            .putString("custom_display_name_$uid", "Custom Name 2")
            .commit()
        authManager.setSessionForTesting(
            UserSession(
                userId = uid,
                email = "cleanup@duyuni.com",
                displayName = "Custom Name 2",
                isLocalOnly = false,
                isEmailVerified = true
            )
        )
        authManager.testFirebaseOps = object : com.duyuni.app.data.AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(email: String, pass: String): Result<Unit> = Result.success(Unit)
            override fun getCurrentEmail(): String = "cleanup@duyuni.com"
        }
        authManager.firestoreDeleter = { Result.success(Unit) }
        authManager.authUserDeleter = { Result.success(Unit) }

        val deleteResult = authManager.deleteAccountWithPassword("valid_pass") {}
        assertTrue(deleteResult.isSuccess)
        assertFalse(prefs.contains("google_photo_url_$uid"))
        assertFalse(prefs.contains("custom_display_name_$uid"))
    }

    @Test
    fun testPartialDeletionAuthFailureResetsSyncCursorAndMarksLocalRowsDirty() = runBlocking {
        val uid = "uid_partial_rollback"
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.duyuni.app.data.AppDatabase::class.java
        ).allowMainThreadQueries().build()

        try {
            val person = com.duyuni.app.model.Person(id = "p_rb", userId = uid, firstName = "Ali", isDirty = false)
            val tx = com.duyuni.app.model.DebtTransaction(
                id = "tx_rb",
                userId = uid,
                personId = person.id,
                type = com.duyuni.app.model.TransactionType.LENT,
                amount = 1500.0,
                isDirty = false
            )
            val rep = com.duyuni.app.model.Repayment(
                id = "rep_rb",
                userId = uid,
                transactionId = tx.id,
                personId = person.id,
                amount = 500.0,
                isDirty = false
            )
            db.personDao().insertSyncedPeople(listOf(person))
            db.transactionDao().insertSyncedTransactions(listOf(tx))
            db.repaymentDao().insertSyncedRepayments(listOf(rep))

            val cursorPrefs = context.getSharedPreferences("sync_cursor_prefs", Context.MODE_PRIVATE)
            cursorPrefs.edit()
                .putLong("lastSyncServerTime_$uid", 987654L)
                .putBoolean("initialDirtyBackfillDone_$uid", true)
                .commit()

            authManager.appDbOverride = db
            authManager.setSessionForTesting(
                UserSession(userId = uid, email = "rb@duyuni.com", displayName = "RB User", isLocalOnly = false, isEmailVerified = true)
            )
            authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
                override fun getCurrentEmail(): String = "rb@duyuni.com"
            }
            authManager.firestoreDeleter = { Result.success(Unit) }
            authManager.authUserDeleter = { Result.failure(IllegalStateException("Recent login required")) }

            val res = authManager.deleteAccountWithPassword("valid_pass") {
                fail("onCleanLocalData must not run when Auth deletion fails")
            }

            assertTrue(res.isFailure)
            val authEx = res.exceptionOrNull() as? com.duyuni.app.data.AuthException
            assertNotNull(authEx)
            assertEquals(com.duyuni.app.data.AuthError.CLOUD_WIPED_AUTH_DELETE_FAILED, authEx?.error)

            assertFalse("lastSyncServerTime must be cleared", cursorPrefs.contains("lastSyncServerTime_$uid"))
            assertFalse("initialDirtyBackfillDone must be cleared", cursorPrefs.contains("initialDirtyBackfillDone_$uid"))
            assertEquals(1, db.personDao().getDirtyPeople(uid).size)
            assertEquals(1, db.transactionDao().getDirtyTransactions(uid).size)
            assertEquals(1, db.repaymentDao().getDirtyRepayments(uid).size)
        } finally {
            db.close()
        }
    }

    @Test
    fun testSignOutAndDeleteAllUserDataCancelScheduledReminderAlarms() = runBlocking {
        val uid = "uid_alarm_cleanup"
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.duyuni.app.data.AppDatabase::class.java
        ).allowMainThreadQueries().build()

        try {
            val person = com.duyuni.app.model.Person(id = "p_alarm", userId = uid, firstName = "Nabil")
            val tx = com.duyuni.app.model.DebtTransaction(
                id = "tx_alarm_cleanup",
                userId = uid,
                personId = person.id,
                type = com.duyuni.app.model.TransactionType.LENT,
                amount = 2000.0,
                dueDate = System.currentTimeMillis() + java.util.concurrent.TimeUnit.DAYS.toMillis(4),
                reminderDaysBefore = 1,
                status = com.duyuni.app.model.DebtStatus.ACTIVE
            )
            db.personDao().insertPerson(person)
            db.transactionDao().insertTransaction(tx)

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
            val shadowAlarmManager = org.robolectric.Shadows.shadowOf(alarmManager)

            com.duyuni.app.notifications.ReminderScheduler.scheduleReminder(context, tx, person.fullName)
            assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

            authManager.appDbOverride = db
            authManager.setSessionForTesting(
                UserSession(userId = uid, email = "alarm@duyuni.com", displayName = "Alarm User", isLocalOnly = false, isEmailVerified = true)
            )
            authManager.signOut()
            val deadline = System.currentTimeMillis() + 2_000L
            while (shadowAlarmManager.scheduledAlarms.isNotEmpty() && System.currentTimeMillis() < deadline) {
                kotlinx.coroutines.delay(10L)
            }
            assertEquals("signOut must cancel user reminder alarms", 0, shadowAlarmManager.scheduledAlarms.size)

            // Re-arm and verify DebtRepository.deleteAllUserData also cancels alarms
            com.duyuni.app.notifications.ReminderScheduler.scheduleReminder(context, tx, person.fullName)
            assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

            val syncManager = com.duyuni.app.data.FirestoreSyncManager(context, db)
            val repo = com.duyuni.app.data.DebtRepository(context, db, syncManager)
            repo.deleteAllUserData(uid)
            assertEquals("deleteAllUserData must cancel user reminder alarms", 0, shadowAlarmManager.scheduledAlarms.size)
        } finally {
            db.close()
        }
    }
}
