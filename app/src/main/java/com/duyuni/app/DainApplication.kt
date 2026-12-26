package com.duyuni.app

import android.app.Application
import com.duyuni.app.data.AppDatabase
import com.duyuni.app.data.AppLockManager
import com.duyuni.app.data.AppLockStore
import com.duyuni.app.data.AppUpdateManager
import com.duyuni.app.data.AuthManager
import com.duyuni.app.data.DebtRepository
import com.duyuni.app.data.FirestoreSyncManager
import com.duyuni.app.data.UpdatePostponeStore
import com.duyuni.app.notifications.DebtReminderReceiver
import com.google.firebase.firestore.FirebaseFirestore

class DainApplication : Application() {

    val appUpdateManager: AppUpdateManager by lazy { AppUpdateManager(this) }
    val updatePostponeStore: UpdatePostponeStore by lazy { UpdatePostponeStore(this) }
    val appLockStore: AppLockStore by lazy { AppLockStore(this) }
    val appLockManager: AppLockManager by lazy { AppLockManager(appLockStore) }

    lateinit var database: AppDatabase
        private set

    lateinit var authManager: AuthManager
        private set

    lateinit var syncManager: FirestoreSyncManager
        private set

    lateinit var repository: DebtRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        if (BuildConfig.DEBUG) {
            try {
                FirebaseFirestore.setLoggingEnabled(true)
            } catch (_: Exception) {}
        }

        database = AppDatabase.getInstance(this)
        authManager = AuthManager(this)
        syncManager = FirestoreSyncManager(this, database)
        repository = DebtRepository(
            context = this,
            appDb = database,
            syncManager = syncManager,
            isUserActive = { uid ->
                authManager.currentSession.value?.let {
                    it.userId == uid && !it.isLocalOnly && it.isEmailVerified
                } == true
            }
        )

        DebtReminderReceiver.createNotificationChannel(this)
        com.duyuni.app.util.AppLanguageManager.init(this)
        com.duyuni.app.util.AppFontSizeManager.init(this)
        com.duyuni.app.util.AppThemeManager.init(this)
        com.duyuni.app.util.AppPrivacyManager.init(this)
    }

    companion object {
        lateinit var instance: DainApplication
            private set
    }
}
