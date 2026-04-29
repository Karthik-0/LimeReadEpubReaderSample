package com.example.epubreader

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.epubreader.data.db.BookEntity
import com.example.epubreader.data.db.ReaderDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookEntitySmokeTest {

    private lateinit var db: ReaderDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ReaderDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertAndRead_roundTrip() = runBlocking {
        val entity = BookEntity(
            id = "smoke-test-id",
            title = "Pride and Prejudice",
            author = "Jane Austen",
            coverPath = null,
            filePath = "/data/data/com.example.epubreader/files/books/smoke-test-id.epub",
            lastLocatorJson = null,
            progressPercent = 0f,
            addedAt = 1_000_000L,
            lastOpenedAt = null
        )

        db.bookDao().insert(entity)

        val result = db.bookDao().getById("smoke-test-id")
        assertNotNull(result)
        assertEquals("Pride and Prejudice", result!!.title)
        assertEquals("Jane Austen", result.author)
        assertEquals(0f, result.progressPercent)
    }
}
