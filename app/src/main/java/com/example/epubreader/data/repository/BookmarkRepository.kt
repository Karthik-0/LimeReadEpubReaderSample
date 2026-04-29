package com.example.epubreader.data.repository

import com.example.epubreader.data.db.BookmarkDao
import com.example.epubreader.data.db.BookmarkEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookmarkRepository @Inject constructor(
    private val bookmarkDao: BookmarkDao
) {
    fun getBookmarksForBook(bookId: String): Flow<List<BookmarkEntity>> =
        bookmarkDao.getBookmarksForBook(bookId)

    suspend fun insert(bookmark: BookmarkEntity) = bookmarkDao.insert(bookmark)

    suspend fun delete(bookmark: BookmarkEntity) = bookmarkDao.delete(bookmark)

    suspend fun deleteById(id: String) = bookmarkDao.deleteById(id)
}
