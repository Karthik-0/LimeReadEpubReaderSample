package com.example.epubreader.di

import android.content.Context
import androidx.room.Room
import com.example.epubreader.data.db.BookDao
import com.example.epubreader.data.db.BookmarkDao
import com.example.epubreader.data.db.HighlightDao
import com.example.epubreader.data.db.ReaderDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ReaderDatabase =
        Room.databaseBuilder(context, ReaderDatabase::class.java, "reader.db").build()

    @Provides
    fun provideBookDao(db: ReaderDatabase): BookDao = db.bookDao()

    @Provides
    fun provideHighlightDao(db: ReaderDatabase): HighlightDao = db.highlightDao()

    @Provides
    fun provideBookmarkDao(db: ReaderDatabase): BookmarkDao = db.bookmarkDao()
}
