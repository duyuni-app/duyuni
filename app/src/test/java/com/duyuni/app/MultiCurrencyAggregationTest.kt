package com.duyuni.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppDatabase
import com.duyuni.app.data.DebtRepository
import com.duyuni.app.data.FirestoreSyncManager
import com.duyuni.app.model.AppCurrency
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.TransactionType
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.Formatters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class MultiCurrencyAggregationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: DebtRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val syncManager = FirestoreSyncManager(context, db)
        repository = DebtRepository(context, db, syncManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun singleCurrencyDzdPersonHasMatchingLegacyFieldsAndSingleCurrencyBalance() = runBlocking {
        val person = Person(id = "p1", userId = "u1", firstName = "Ahmed")
        db.personDao().insertPerson(person)

        // Lent 1500 DZD
        db.transactionDao().insertTransaction(
            DebtTransaction(
                id = "tx1",
                userId = "u1",
                personId = "p1",
                type = TransactionType.LENT,
                amount = 1500.0,
                currencyCode = "DZD"
            )
        )
        // Borrowed 500 DZD
        db.transactionDao().insertTransaction(
            DebtTransaction(
                id = "tx2",
                userId = "u1",
                personId = "p1",
                type = TransactionType.BORROWED,
                amount = 500.0,
                currencyCode = "DZD"
            )
        )

        val people = repository.getPeopleWithBalances("u1").first()
        assertEquals(1, people.size)
        val p = people[0]

        // Legacy fields should reflect DZD totals
        assertEquals(1500.0, p.totalOwedToUser, 0.001)
        assertEquals(500.0, p.totalUserOwes, 0.001)
        assertEquals(1000.0, p.netBalance, 0.001)

        // balancesByCurrency should have exactly one entry for DZD
        assertEquals(1, p.balancesByCurrency.size)
        val dzdBalance = p.balancesByCurrency.first()
        assertEquals("DZD", dzdBalance.currencyCode)
        assertEquals(1500.0, dzdBalance.totalOwedToUser, 0.001)
        assertEquals(500.0, dzdBalance.totalUserOwes, 0.001)
        assertEquals(1000.0, dzdBalance.netBalance, 0.001)
    }

    @Test
    fun mixedCurrencyPersonPreservesDzdInLegacyFieldsAndProvidesFullBreakdown() = runBlocking {
        val person = Person(id = "p1", userId = "u1", firstName = "Karim")
        db.personDao().insertPerson(person)

        // DZD: Lent 2000, Borrowed 400 -> net = 1600
        db.transactionDao().insertTransaction(
            DebtTransaction(
                id = "tx_dzd_1",
                userId = "u1",
                personId = "p1",
                type = TransactionType.LENT,
                amount = 2000.0,
                currencyCode = "DZD"
            )
        )
        db.transactionDao().insertTransaction(
            DebtTransaction(
                id = "tx_dzd_2",
                userId = "u1",
                personId = "p1",
                type = TransactionType.BORROWED,
                amount = 400.0,
                currencyCode = "DZD"
            )
        )

        // EUR: Lent 150 -> net = 150
        db.transactionDao().insertTransaction(
            DebtTransaction(
                id = "tx_eur_1",
                userId = "u1",
                personId = "p1",
                type = TransactionType.LENT,
                amount = 150.0,
                currencyCode = "EUR"
            )
        )

        // USD: Borrowed 80 -> net = -80
        db.transactionDao().insertTransaction(
            DebtTransaction(
                id = "tx_usd_1",
                userId = "u1",
                personId = "p1",
                type = TransactionType.BORROWED,
                amount = 80.0,
                currencyCode = "USD"
            )
        )

        val people = repository.getPeopleWithBalances("u1").first()
        assertEquals(1, people.size)
        val p = people[0]

        // Legacy fields must contain DZD-ONLY totals
        assertEquals(2000.0, p.totalOwedToUser, 0.001)
        assertEquals(400.0, p.totalUserOwes, 0.001)
        assertEquals(1600.0, p.netBalance, 0.001)

        // balancesByCurrency must contain 3 distinct entries: DZD, EUR, USD
        assertEquals(3, p.balancesByCurrency.size)

        val dzd = p.balancesByCurrency.find { it.currencyCode == "DZD" }
        assertNotNull(dzd)
        assertEquals(2000.0, dzd!!.totalOwedToUser, 0.001)
        assertEquals(400.0, dzd.totalUserOwes, 0.001)
        assertEquals(1600.0, dzd.netBalance, 0.001)

        val eur = p.balancesByCurrency.find { it.currencyCode == "EUR" }
        assertNotNull(eur)
        assertEquals(150.0, eur!!.totalOwedToUser, 0.001)
        assertEquals(0.0, eur.totalUserOwes, 0.001)
        assertEquals(150.0, eur.netBalance, 0.001)

        val usd = p.balancesByCurrency.find { it.currencyCode == "USD" }
        assertNotNull(usd)
        assertEquals(0.0, usd!!.totalOwedToUser, 0.001)
        assertEquals(80.0, usd.totalUserOwes, 0.001)
        assertEquals(-80.0, usd.netBalance, 0.001)
    }

    @Test
    fun overallSummaryAggregatesAcrossMultiplePeopleWithMixedCurrencies() = runBlocking {
        val person1 = Person(id = "p1", userId = "u1", firstName = "Person 1")
        val person2 = Person(id = "p2", userId = "u1", firstName = "Person 2")
        db.personDao().insertPerson(person1)
        db.personDao().insertPerson(person2)

        // Person 1: DZD 1000 lent, EUR 50 lent
        db.transactionDao().insertTransaction(
            DebtTransaction(id = "tx1", userId = "u1", personId = "p1", type = TransactionType.LENT, amount = 1000.0, currencyCode = "DZD")
        )
        db.transactionDao().insertTransaction(
            DebtTransaction(id = "tx2", userId = "u1", personId = "p1", type = TransactionType.LENT, amount = 50.0, currencyCode = "EUR")
        )

        // Person 2: DZD 300 borrowed, EUR 20 borrowed, USD 70 lent
        db.transactionDao().insertTransaction(
            DebtTransaction(id = "tx3", userId = "u1", personId = "p2", type = TransactionType.BORROWED, amount = 300.0, currencyCode = "DZD")
        )
        db.transactionDao().insertTransaction(
            DebtTransaction(id = "tx4", userId = "u1", personId = "p2", type = TransactionType.BORROWED, amount = 20.0, currencyCode = "EUR")
        )
        db.transactionDao().insertTransaction(
            DebtTransaction(id = "tx5", userId = "u1", personId = "p2", type = TransactionType.LENT, amount = 70.0, currencyCode = "USD")
        )

        val summary = repository.getOverallDashboardSummary("u1").first()

        // Legacy fields must contain DZD totals only
        assertEquals(1000.0, summary.totalOwedToUser, 0.001)
        assertEquals(300.0, summary.totalUserOwes, 0.001)
        assertEquals(700.0, summary.netBalance, 0.001)

        // balancesByCurrency must have all 3 currencies aggregated
        assertEquals(3, summary.balancesByCurrency.size)

        val dzd = summary.balancesByCurrency.find { it.currencyCode == "DZD" }
        assertNotNull(dzd)
        assertEquals(1000.0, dzd!!.totalOwedToUser, 0.001)
        assertEquals(300.0, dzd.totalUserOwes, 0.001)
        assertEquals(700.0, dzd.netBalance, 0.001)

        val eur = summary.balancesByCurrency.find { it.currencyCode == "EUR" }
        assertNotNull(eur)
        assertEquals(50.0, eur!!.totalOwedToUser, 0.001)
        assertEquals(20.0, eur.totalUserOwes, 0.001)
        assertEquals(30.0, eur.netBalance, 0.001)

        val usd = summary.balancesByCurrency.find { it.currencyCode == "USD" }
        assertNotNull(usd)
        assertEquals(70.0, usd!!.totalOwedToUser, 0.001)
        assertEquals(0.0, usd.totalUserOwes, 0.001)
        assertEquals(70.0, usd.netBalance, 0.001)
    }

    @Test
    fun formatCurrencyOutputsExpectedSymbolsInArabicAndEnglish() {
        // DZD
        assertEquals("10,000 دج", Formatters.formatCurrency(10000.0, "DZD", AppLanguageManager.LANG_ARABIC))
        assertEquals("10,000 DZD", Formatters.formatCurrency(10000.0, "DZD", AppLanguageManager.LANG_ENGLISH))
        assertEquals("0 دج", Formatters.formatCurrency(0.0, "DZD", AppLanguageManager.LANG_ARABIC))
        assertEquals("0 DZD", Formatters.formatCurrency(0.0, "DZD", AppLanguageManager.LANG_ENGLISH))

        // EUR
        assertEquals("150 €", Formatters.formatCurrency(150.0, "EUR", AppLanguageManager.LANG_ARABIC))
        assertEquals("150 €", Formatters.formatCurrency(150.0, "EUR", AppLanguageManager.LANG_ENGLISH))
        assertEquals("0 €", Formatters.formatCurrency(0.0, "EUR", AppLanguageManager.LANG_ARABIC))
        assertEquals("0 €", Formatters.formatCurrency(0.0, "EUR", AppLanguageManager.LANG_ENGLISH))

        // USD
        assertEquals("20 $", Formatters.formatCurrency(20.0, "USD", AppLanguageManager.LANG_ARABIC))
        assertEquals("20 $", Formatters.formatCurrency(20.0, "USD", AppLanguageManager.LANG_ENGLISH))
        assertEquals("0 $", Formatters.formatCurrency(0.0, "USD", AppLanguageManager.LANG_ARABIC))
        assertEquals("0 $", Formatters.formatCurrency(0.0, "USD", AppLanguageManager.LANG_ENGLISH))

        // formatDzd backward compatibility delegation
        assertEquals("1,500 دج", Formatters.formatDzd(1500.0, AppLanguageManager.LANG_ARABIC))
        assertEquals("1,500 DZD", Formatters.formatDzd(1500.0, AppLanguageManager.LANG_ENGLISH))
    }
}
