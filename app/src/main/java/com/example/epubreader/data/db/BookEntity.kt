package com.example.epubreader.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String?,
    val coverPath: String?,
    val filePath: String,
    val lastLocatorJson: String?,
    val progressPercent: Float = 0f,
    val addedAt: Long,
    val lastOpenedAt: Long?
)
