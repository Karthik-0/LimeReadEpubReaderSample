package com.example.epubreader.data.repository

import com.example.epubreader.data.db.HighlightDao
import com.example.epubreader.data.db.HighlightEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HighlightRepository @Inject constructor(
    private val highlightDao: HighlightDao
) {
    fun getHighlightsForBook(bookId: String): Flow<List<HighlightEntity>> =
        highlightDao.getHighlightsForBook(bookId)

    suspend fun insert(highlight: HighlightEntity) = highlightDao.insert(highlight)

    suspend fun update(highlight: HighlightEntity) = highlightDao.update(highlight)

    suspend fun deleteById(id: String) = highlightDao.deleteById(id)
}
