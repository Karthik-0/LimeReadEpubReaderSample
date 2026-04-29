package com.example.epubreader.data.repository

import com.example.epubreader.data.db.BookDao
import com.example.epubreader.data.db.BookEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookRepository @Inject constructor(
    private val bookDao: BookDao
) {
    fun getAllBooks(): Flow<List<BookEntity>> = bookDao.getAllBooks()

    suspend fun getById(id: String): BookEntity? = bookDao.getById(id)

    suspend fun insert(book: BookEntity) = bookDao.insert(book)

    suspend fun update(book: BookEntity) = bookDao.update(book)

    suspend fun delete(book: BookEntity) = bookDao.delete(book)

    suspend fun updateLocator(id: String, locatorJson: String) =
        bookDao.updateLocator(id, locatorJson, System.currentTimeMillis())

    suspend fun updateProgress(id: String, progress: Float) =
        bookDao.updateProgress(id, progress)
}
