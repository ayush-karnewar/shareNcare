package com.sharencare.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sharencare.app.data.local.ShareNCareDatabase
import com.sharencare.app.data.local.entities.SessionHistoryEntity
import com.sharencare.app.data.local.entities.TrustedContactEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {

    private lateinit var db: ShareNCareDatabase

    @Before
    fun createDb() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, ShareNCareDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDb() = db.close()

    @Test
    fun insertAndRetrieveSessionHistory() = runTest {
        val entry = SessionHistoryEntity(
            id           = "sess-001",
            peerDeviceId = "123456789",
            peerNickname = "Alice",
            role         = "host",
            startedAt    = System.currentTimeMillis(),
            endedAt      = null,
            durationSecs = null,
            endReason    = null
        )
        db.sessionHistoryDao().insert(entry)
        val history = db.sessionHistoryDao().getAllHistory().first()
        assertEquals(1, history.size)
        assertEquals("sess-001", history[0].id)
        assertEquals("Alice", history[0].peerNickname)
    }

    @Test
    fun insertAndRetrieveTrustedContact() = runTest {
        val contact = TrustedContactEntity(
            deviceId      = "987654321",
            nickname      = "Bob",
            addedAt       = System.currentTimeMillis(),
            lastConnected = null
        )
        db.trustedContactDao().insert(contact)
        val contacts = db.trustedContactDao().getAll().first()
        assertEquals(1, contacts.size)
        assertEquals("Bob", contacts[0].nickname)
    }

    @Test
    fun deleteSessionHistoryEntry() = runTest {
        db.sessionHistoryDao().insert(
            SessionHistoryEntity("s1", "dev1", null, "controller",
                System.currentTimeMillis(), null, null, null)
        )
        db.sessionHistoryDao().delete("s1")
        val history = db.sessionHistoryDao().getAllHistory().first()
        assertTrue(history.isEmpty())
    }

    @Test
    fun clearAllHistoryRemovesAllEntries() = runTest {
        repeat(5) { i ->
            db.sessionHistoryDao().insert(
                SessionHistoryEntity("s$i", "dev$i", null, "host",
                    System.currentTimeMillis(), null, null, null)
            )
        }
        db.sessionHistoryDao().clearAll()
        val history = db.sessionHistoryDao().getAllHistory().first()
        assertTrue(history.isEmpty())
    }

    @Test
    fun trustedContactUpdateLastConnected() = runTest {
        val contact = TrustedContactEntity("111222333", "Carol",
            System.currentTimeMillis(), null)
        db.trustedContactDao().insert(contact)
        val ts = System.currentTimeMillis()
        db.trustedContactDao().updateLastConnected("111222333", ts)
        val updated = db.trustedContactDao().getByDeviceId("111222333")
        assertNotNull(updated)
        assertEquals(ts, updated!!.lastConnected)
    }
}
