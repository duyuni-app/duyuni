package com.duyuni.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Duyuni", appName)
  }

  @Test
  fun `display name can be updated independently`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE).edit().clear().commit()

    val authManager = com.duyuni.app.data.AuthManager(context)
    authManager.testFirebaseOps = object : com.duyuni.app.data.AuthManager.FirebaseEmailTestOps {
      override suspend fun signIn(email: String, pass: String): Result<com.google.firebase.auth.FirebaseUser?> = Result.success(null)
      override fun getCurrentEmail(): String = "tester@example.com"
      override fun isEmailVerified(): Boolean = true
    }
    val result = authManager.signInWithEmail("tester@example.com", "password123")
    org.junit.Assert.assertTrue(result.isSuccess)

    val updatedResult = authManager.updateDisplayName("Ahmed Duyuni")
    org.junit.Assert.assertTrue(updatedResult.isSuccess)
    assertEquals("Ahmed Duyuni", authManager.currentSession.value?.displayName)

    // Verify persisted across restart
    val restartedAuthManager = com.duyuni.app.data.AuthManager(context)
    assertEquals("Ahmed Duyuni", restartedAuthManager.currentSession.value?.displayName)
  }

  @Test
  fun `verify dzd formatting with Western digits`() {
    val formattedAr = com.duyuni.app.util.Formatters.formatDzd(10000.0)
    assertEquals("10,000 دج", formattedAr)
    val formattedEn = com.duyuni.app.util.Formatters.formatDzd(10000.0, language = "en")
    assertEquals("10,000 DZD", formattedEn)
  }

  @Test
  fun `unauthenticated on fresh start`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    // Clear any leftover prefs
    context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE).edit().clear().commit()

    val authManager = com.duyuni.app.data.AuthManager(context)
    assertEquals(com.duyuni.app.data.AuthState.Unauthenticated, authManager.authState.value)
    org.junit.Assert.assertNull(authManager.currentSession.value)
  }

  @Test
  fun `persistent session persists across app restarts until explicit sign out`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE).edit().clear().commit()

    // 1. Initial launch: unauthenticated
    val authManager = com.duyuni.app.data.AuthManager(context)
    assertEquals(com.duyuni.app.data.AuthState.Unauthenticated, authManager.authState.value)

    // 2. User signs in with email/password
    authManager.testFirebaseOps = object : com.duyuni.app.data.AuthManager.FirebaseEmailTestOps {
      override suspend fun signIn(email: String, pass: String): Result<com.google.firebase.auth.FirebaseUser?> = Result.success(null)
      override fun getCurrentEmail(): String = "user@example.com"
      override fun isEmailVerified(): Boolean = true
    }
    val result = authManager.signInWithEmail("user@example.com", "password123")
    org.junit.Assert.assertTrue(result.isSuccess)
    val session = result.getOrNull()!!
    assertEquals("user@example.com", session.email)
    org.junit.Assert.assertTrue(authManager.authState.value is com.duyuni.app.data.AuthState.Authenticated)

    // 3. App closed, killed, removed from recent apps, device restarted -> new AuthManager instance initialized
    val restartedAuthManager = com.duyuni.app.data.AuthManager(context)
    val restoredState = restartedAuthManager.authState.value
    org.junit.Assert.assertTrue("Session must survive app restarts", restoredState is com.duyuni.app.data.AuthState.Authenticated)
    val restoredSession = (restoredState as com.duyuni.app.data.AuthState.Authenticated).session
    assertEquals(session.userId, restoredSession.userId)
    assertEquals("user@example.com", restoredSession.email)

    // 4. Explicit sign out
    restartedAuthManager.signOut()
    assertEquals(com.duyuni.app.data.AuthState.Unauthenticated, restartedAuthManager.authState.value)
    org.junit.Assert.assertNull(restartedAuthManager.currentSession.value)

    // 5. Subsequent app launch after explicit sign out: remains unauthenticated
    val postSignOutAuthManager = com.duyuni.app.data.AuthManager(context)
    assertEquals(com.duyuni.app.data.AuthState.Unauthenticated, postSignOutAuthManager.authState.value)
    org.junit.Assert.assertNull(postSignOutAuthManager.currentSession.value)
  }

  @Test
  fun `stale local session without email is rejected on startup`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE)
    // Simulate legacy local account without email
    prefs.edit()
      .putString("user_id", "local_12345")
      .remove("email")
      .putBoolean("is_local", true)
      .commit()

    val authManager = com.duyuni.app.data.AuthManager(context)
    assertEquals(com.duyuni.app.data.AuthState.Unauthenticated, authManager.authState.value)
    org.junit.Assert.assertNull(authManager.currentSession.value)
  }

  @Test
  fun `check firebase availability`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val apps = com.google.firebase.FirebaseApp.getApps(context)
    println("Firebase apps count: ${apps.size}")
  }

  @Test
  fun `auth operations fail explicitly when Firebase Auth is not initialized`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    val authManager = com.duyuni.app.data.AuthManager(context)

    val signInRes = authManager.signInWithEmail("user@example.com", "password123")
    org.junit.Assert.assertTrue(signInRes.isFailure)
    assertEquals("Firebase Auth is not initialized.", signInRes.exceptionOrNull()?.message)

    val signUpRes = authManager.signUpWithEmail("user@example.com", "password123")
    org.junit.Assert.assertTrue(signUpRes.isFailure)
    assertEquals("Firebase Auth is not initialized.", signUpRes.exceptionOrNull()?.message)

    val resendRes = authManager.resendVerificationEmail()
    org.junit.Assert.assertTrue(resendRes.isFailure)
    assertEquals("Firebase Auth is not initialized.", resendRes.exceptionOrNull()?.message)

    val reauthPassRes = authManager.reauthenticateWithPassword("password123")
    org.junit.Assert.assertTrue(reauthPassRes.isFailure)
    assertEquals("Firebase Auth is not initialized.", reauthPassRes.exceptionOrNull()?.message)

    val reauthGoogleRes = authManager.reauthenticateWithGoogle(context)
    org.junit.Assert.assertTrue(reauthGoogleRes.isFailure)
    assertEquals("Google session is unavailable. Please sign in again.", reauthGoogleRes.exceptionOrNull()?.message)

    val changePassRes = authManager.changePassword("oldPass123", "newPass123")
    org.junit.Assert.assertTrue(changePassRes.isFailure)
    assertEquals("Firebase Auth is not initialized.", changePassRes.exceptionOrNull()?.message)

    val createPassRes = authManager.createPassword("newPass123", context)
    org.junit.Assert.assertTrue(createPassRes.isFailure)
    assertEquals("Firebase Auth is not initialized.", createPassRes.exceptionOrNull()?.message)

    val deletePassRes = authManager.deleteAccountWithPassword("password123") {}
    org.junit.Assert.assertTrue(deletePassRes.isFailure)
    assertEquals("Firebase Auth is not initialized.", deletePassRes.exceptionOrNull()?.message)

    val deleteGoogleRes = authManager.deleteAccountWithGoogle(context) {}
    org.junit.Assert.assertTrue(deleteGoogleRes.isFailure)
    assertEquals("Firebase Auth is not initialized.", deleteGoogleRes.exceptionOrNull()?.message)
  }

  @Test
  fun `verify max combined font scale constant and clamp formula`() {
    assertEquals(1.5f, com.duyuni.app.ui.theme.MAX_COMBINED_FONT_SCALE, 0.001f)

    // system=2.0, in-app=1.15 -> combined=2.3 -> clamp to 1.5
    val inAppLarge = 1.15f
    val systemLarge = 2.0f
    val clampedSystemLarge = minOf(systemLarge, com.duyuni.app.ui.theme.MAX_COMBINED_FONT_SCALE / inAppLarge)
    val combinedLarge = inAppLarge * clampedSystemLarge
    assertEquals(1.5f, combinedLarge, 0.001f)

    // system=1.0, in-app=1.15 -> combined=1.15 -> unchanged
    val systemNormal = 1.0f
    val clampedSystemNormal = minOf(systemNormal, com.duyuni.app.ui.theme.MAX_COMBINED_FONT_SCALE / inAppLarge)
    val combinedNormal = inAppLarge * clampedSystemNormal
    assertEquals(1.15f, combinedNormal, 0.001f)

    // system=1.5, in-app=1.0 -> combined=1.5 -> unchanged
    val inAppMedium = 1.0f
    val systemMedium = 1.5f
    val clampedSystemMedium = minOf(systemMedium, com.duyuni.app.ui.theme.MAX_COMBINED_FONT_SCALE / inAppMedium)
    val combinedMedium = inAppMedium * clampedSystemMedium
    assertEquals(1.5f, combinedMedium, 0.001f)

    // system=2.0, in-app=0.85 -> combined=1.5 -> clamped
    val inAppSmall = 0.85f
    val clampedSystemSmall = minOf(systemLarge, com.duyuni.app.ui.theme.MAX_COMBINED_FONT_SCALE / inAppSmall)
    val combinedSmall = inAppSmall * clampedSystemSmall
    assertEquals(1.5f, combinedSmall, 0.001f)
  }

  @Test
  fun `verify room migration 1 to 2 adds isArchived column`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = context.getDatabasePath("test_migration.db")
    dbFile.delete()

    val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
      .name("test_migration.db")
      .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `people` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `firstName` TEXT NOT NULL,
              `lastName` TEXT NOT NULL,
              `phoneNumber` TEXT NOT NULL,
              `notes` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_userId` ON `people` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_userId_phoneNumber` ON `people` (`userId`, `phoneNumber`)")
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `debt_transactions` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `personId` TEXT NOT NULL,
              `type` TEXT NOT NULL,
              `amount` REAL NOT NULL,
              `transactionDate` INTEGER NOT NULL,
              `dueDate` INTEGER,
              `note` TEXT NOT NULL,
              `status` TEXT NOT NULL,
              `reminderDaysBefore` INTEGER,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_userId` ON `debt_transactions` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_personId` ON `debt_transactions` (`personId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_dueDate` ON `debt_transactions` (`dueDate`)")
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `repayments` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `transactionId` TEXT NOT NULL,
              `personId` TEXT NOT NULL,
              `amount` REAL NOT NULL,
              `repaymentDate` INTEGER NOT NULL,
              `note` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_userId` ON `repayments` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_transactionId` ON `repayments` (`transactionId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_personId` ON `repayments` (`personId`)")
          db.execSQL("INSERT INTO people (id, userId, firstName, lastName, phoneNumber, notes, createdAt, updatedAt, isDeleted) VALUES ('p1', 'u1', 'Omar', '', '', '', 1000, 1000, 0)")
        }
        override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
      })
      .build()
    val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(config)
    val v1Db = helper.writableDatabase
    v1Db.close()

    val roomDb = androidx.room.Room.databaseBuilder(context, com.duyuni.app.data.AppDatabase::class.java, "test_migration.db")
      .addMigrations(
        com.duyuni.app.data.AppDatabase.MIGRATION_1_2,
        com.duyuni.app.data.AppDatabase.MIGRATION_2_3,
        com.duyuni.app.data.AppDatabase.MIGRATION_3_4,
        com.duyuni.app.data.AppDatabase.MIGRATION_4_5
      )
      .build()

    val people = kotlinx.coroutines.runBlocking {
      roomDb.personDao().getPeopleListDirect("u1")
    }
    assertEquals(1, people.size)
    assertEquals("Omar", people[0].firstName)
    org.junit.Assert.assertFalse(people[0].isArchived)

    val archivedPerson = com.duyuni.app.model.Person(
      id = "p2",
      userId = "u1",
      firstName = "Ali",
      isArchived = true
    )
    kotlinx.coroutines.runBlocking {
      roomDb.personDao().insertPerson(archivedPerson)
      val updatedList = roomDb.personDao().getPeopleListDirect("u1")
      assertEquals(2, updatedList.size)
      val p2 = updatedList.first { it.id == "p2" }
      org.junit.Assert.assertTrue(p2.isArchived)
    }

    roomDb.close()
    dbFile.delete()
  }

  @Test
  fun `verify room migration 2 to 3 adds currencyCode column to debt_transactions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = context.getDatabasePath("test_migration_2_3.db")
    dbFile.delete()

    val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
      .name("test_migration_2_3.db")
      .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `people` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `firstName` TEXT NOT NULL,
              `lastName` TEXT NOT NULL,
              `phoneNumber` TEXT NOT NULL,
              `notes` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              `isArchived` INTEGER NOT NULL DEFAULT 0,
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_userId` ON `people` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_userId_phoneNumber` ON `people` (`userId`, `phoneNumber`)")
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `debt_transactions` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `personId` TEXT NOT NULL,
              `type` TEXT NOT NULL,
              `amount` REAL NOT NULL,
              `transactionDate` INTEGER NOT NULL,
              `dueDate` INTEGER,
              `note` TEXT NOT NULL,
              `status` TEXT NOT NULL,
              `reminderDaysBefore` INTEGER,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_userId` ON `debt_transactions` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_personId` ON `debt_transactions` (`personId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_dueDate` ON `debt_transactions` (`dueDate`)")
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `repayments` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `transactionId` TEXT NOT NULL,
              `personId` TEXT NOT NULL,
              `amount` REAL NOT NULL,
              `repaymentDate` INTEGER NOT NULL,
              `note` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_userId` ON `repayments` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_transactionId` ON `repayments` (`transactionId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_personId` ON `repayments` (`personId`)")
          db.execSQL("INSERT INTO debt_transactions (id, userId, personId, type, amount, transactionDate, dueDate, note, status, reminderDaysBefore, createdAt, updatedAt, isDeleted) VALUES ('tx1', 'u1', 'p1', 'LENT', 1500.0, 1000, null, 'Test Note', 'ACTIVE', 3, 1000, 1000, 0)")
        }
        override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
      })
      .build()
    val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(config)
    val v2Db = helper.writableDatabase
    v2Db.close()

    val roomDb = androidx.room.Room.databaseBuilder(context, com.duyuni.app.data.AppDatabase::class.java, "test_migration_2_3.db")
      .addMigrations(
        com.duyuni.app.data.AppDatabase.MIGRATION_2_3,
        com.duyuni.app.data.AppDatabase.MIGRATION_3_4,
        com.duyuni.app.data.AppDatabase.MIGRATION_4_5
      )
      .build()

    val txs = kotlinx.coroutines.runBlocking {
      roomDb.transactionDao().getTransactionsListDirect("u1")
    }
    assertEquals(1, txs.size)
    assertEquals("tx1", txs[0].id)
    assertEquals(1500.0, txs[0].amount, 0.001)
    assertEquals("DZD", txs[0].currencyCode)

    val newTx = com.duyuni.app.model.DebtTransaction(
      id = "tx2",
      userId = "u1",
      personId = "p1",
      type = com.duyuni.app.model.TransactionType.BORROWED,
      amount = 75.0,
      currencyCode = "EUR"
    )
    kotlinx.coroutines.runBlocking {
      roomDb.transactionDao().insertTransaction(newTx)
      val updatedList = roomDb.transactionDao().getTransactionsListDirect("u1")
      assertEquals(2, updatedList.size)
      val tx2 = updatedList.first { it.id == "tx2" }
      assertEquals("EUR", tx2.currencyCode)
    }

    roomDb.close()
    dbFile.delete()
  }

  @Test
  fun `verify room migration 3 to 4 adds updatedAt and isDeleted columns to repayments`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = context.getDatabasePath("test_migration_3_4.db")
    dbFile.delete()

    val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
      .name("test_migration_3_4.db")
      .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(3) {
        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `people` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `firstName` TEXT NOT NULL,
              `lastName` TEXT NOT NULL,
              `phoneNumber` TEXT NOT NULL,
              `notes` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              `isArchived` INTEGER NOT NULL DEFAULT 0,
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_userId` ON `people` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_userId_phoneNumber` ON `people` (`userId`, `phoneNumber`)")
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `debt_transactions` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `personId` TEXT NOT NULL,
              `type` TEXT NOT NULL,
              `amount` REAL NOT NULL,
              `transactionDate` INTEGER NOT NULL,
              `dueDate` INTEGER,
              `note` TEXT NOT NULL,
              `status` TEXT NOT NULL,
              `reminderDaysBefore` INTEGER,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              `currencyCode` TEXT NOT NULL DEFAULT 'DZD',
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_userId` ON `debt_transactions` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_personId` ON `debt_transactions` (`personId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_dueDate` ON `debt_transactions` (`dueDate`)")
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `repayments` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `transactionId` TEXT NOT NULL,
              `personId` TEXT NOT NULL,
              `amount` REAL NOT NULL,
              `repaymentDate` INTEGER NOT NULL,
              `note` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_userId` ON `repayments` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_transactionId` ON `repayments` (`transactionId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_personId` ON `repayments` (`personId`)")
          db.execSQL("INSERT INTO repayments (id, userId, transactionId, personId, amount, repaymentDate, note, createdAt) VALUES ('r1', 'u1', 'tx1', 'p1', 250.0, 5000, 'Partial', 123456)")
        }
        override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
      })
      .build()
    val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(config)
    val v3Db = helper.writableDatabase
    v3Db.close()

    val roomDb = androidx.room.Room.databaseBuilder(context, com.duyuni.app.data.AppDatabase::class.java, "test_migration_3_4.db")
      .addMigrations(
        com.duyuni.app.data.AppDatabase.MIGRATION_3_4,
        com.duyuni.app.data.AppDatabase.MIGRATION_4_5
      )
      .build()

    kotlinx.coroutines.runBlocking {
      val activeRepayments = roomDb.repaymentDao().getRepaymentsListDirect("u1")
      assertEquals(1, activeRepayments.size)
      assertEquals("r1", activeRepayments[0].id)
      assertEquals(123456L, activeRepayments[0].updatedAt)
      org.junit.Assert.assertFalse(activeRepayments[0].isDeleted)

      roomDb.repaymentDao().markRepaymentDeleted("r1", 999999L)
      assertEquals(0, roomDb.repaymentDao().getRepaymentsListDirect("u1").size)
      val allRepayments = roomDb.repaymentDao().getAllRepaymentsListDirect("u1")
      assertEquals(1, allRepayments.size)
      org.junit.Assert.assertTrue(allRepayments[0].isDeleted)
      assertEquals(999999L, allRepayments[0].updatedAt)
    }

    roomDb.close()
    dbFile.delete()
  }

  @Test
  fun `verify room migration 4 to 5 adds isDirty column to people transactions and repayments`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = context.getDatabasePath("test_migration_4_5.db")
    dbFile.delete()

    val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
      .name("test_migration_4_5.db")
      .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(4) {
        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `people` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `firstName` TEXT NOT NULL,
              `lastName` TEXT NOT NULL,
              `phoneNumber` TEXT NOT NULL,
              `notes` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              `isArchived` INTEGER NOT NULL DEFAULT 0,
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_userId` ON `people` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_people_userId_phoneNumber` ON `people` (`userId`, `phoneNumber`)")
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `debt_transactions` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `personId` TEXT NOT NULL,
              `type` TEXT NOT NULL,
              `amount` REAL NOT NULL,
              `transactionDate` INTEGER NOT NULL,
              `dueDate` INTEGER,
              `note` TEXT NOT NULL,
              `status` TEXT NOT NULL,
              `reminderDaysBefore` INTEGER,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              `currencyCode` TEXT NOT NULL DEFAULT 'DZD',
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_userId` ON `debt_transactions` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_personId` ON `debt_transactions` (`personId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_transactions_dueDate` ON `debt_transactions` (`dueDate`)")
          db.execSQL("""
            CREATE TABLE IF NOT EXISTS `repayments` (
              `id` TEXT NOT NULL,
              `userId` TEXT NOT NULL,
              `transactionId` TEXT NOT NULL,
              `personId` TEXT NOT NULL,
              `amount` REAL NOT NULL,
              `repaymentDate` INTEGER NOT NULL,
              `note` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL DEFAULT 0,
              `isDeleted` INTEGER NOT NULL DEFAULT 0,
              PRIMARY KEY(`id`)
            )
          """.trimIndent())
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_userId` ON `repayments` (`userId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_transactionId` ON `repayments` (`transactionId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_repayments_personId` ON `repayments` (`personId`)")
          db.execSQL("INSERT INTO people (id, userId, firstName, lastName, phoneNumber, notes, createdAt, updatedAt, isDeleted, isArchived) VALUES ('p1', 'u1', 'Karim', '', '', '', 1000, 1000, 0, 0)")
          db.execSQL("INSERT INTO debt_transactions (id, userId, personId, type, amount, transactionDate, dueDate, note, status, reminderDaysBefore, createdAt, updatedAt, isDeleted, currencyCode) VALUES ('tx1', 'u1', 'p1', 'LENT', 500.0, 1000, null, '', 'ACTIVE', 3, 1000, 1000, 0, 'DZD')")
          db.execSQL("INSERT INTO repayments (id, userId, transactionId, personId, amount, repaymentDate, note, createdAt, updatedAt, isDeleted) VALUES ('r1', 'u1', 'tx1', 'p1', 100.0, 2000, '', 2000, 2000, 0)")
        }
        override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
      })
      .build()
    val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(config)
    val v4Db = helper.writableDatabase
    v4Db.close()

    val roomDb = androidx.room.Room.databaseBuilder(context, com.duyuni.app.data.AppDatabase::class.java, "test_migration_4_5.db")
      .addMigrations(com.duyuni.app.data.AppDatabase.MIGRATION_4_5)
      .build()

    kotlinx.coroutines.runBlocking {
      val existingPerson = roomDb.personDao().getAllPeopleListDirect("u1").single()
      val existingTx = roomDb.transactionDao().getAllTransactionsListDirect("u1").single()
      val existingRep = roomDb.repaymentDao().getAllRepaymentsListDirect("u1").single()
      org.junit.Assert.assertFalse(existingPerson.isDirty)
      org.junit.Assert.assertFalse(existingTx.isDirty)
      org.junit.Assert.assertFalse(existingRep.isDirty)
      org.junit.Assert.assertTrue(roomDb.personDao().getDirtyPeople("u1").isEmpty())

      roomDb.personDao().insertPerson(
        com.duyuni.app.model.Person(id = "p2", userId = "u1", firstName = "Dirty Person")
      )
      assertEquals(listOf("p2"), roomDb.personDao().getDirtyPeople("u1").map { it.id })
      roomDb.personDao().markPersonClean("p2")
      org.junit.Assert.assertTrue(roomDb.personDao().getDirtyPeople("u1").isEmpty())
    }

    roomDb.close()
    dbFile.delete()
  }
}
