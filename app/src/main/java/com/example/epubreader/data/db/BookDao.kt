package com.example.epubreader.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(book: BookEntity)

    @Update
    suspend fun update(book: BookEntity)

    @Delete
    suspend fun delete(book: BookEntity)

    @Query("SELECT * FROM books ORDER BY addedAt DESC")
    fun getAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun getById(id: String): BookEntity?

    @Query("UPDATE books SET lastLocatorJson = :locatorJson, lastOpenedAt = :timestamp WHERE id = :id")
    suspend fun updateLocator(id: String, locatorJson: String, timestamp: Long)

    @Query("UPDATE books SET progressPercent = :progress WHERE id = :id")
    suspend fun updateProgress(id: String, progress: Float)
}
