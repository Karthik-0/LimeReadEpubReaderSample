package com.example.epubreader.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.epubreader.data.db.BookEntity
import com.example.epubreader.data.readium.BookImporter
import com.example.epubreader.data.repository.BookRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val bookRepository: BookRepository,
    private val bookImporter: BookImporter
) : ViewModel() {

    val books: StateFlow<List<BookEntity>> = bookRepository.getAllBooks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _importError = MutableStateFlow<String?>(null)
    val importError: StateFlow<String?> = _importError.asStateFlow()

    fun importEpub(uri: Uri) {
        viewModelScope.launch {
            _isImporting.value = true
            bookImporter.import(uri)
                .onFailure { _importError.value = it.message ?: "Import failed" }
            _isImporting.value = false
        }
    }

    fun deleteBook(book: BookEntity) {
        viewModelScope.launch {
            book.coverPath?.let { File(it).delete() }
            File(book.filePath).delete()
            bookRepository.delete(book)
        }
    }

    fun clearError() {
        _importError.value = null
    }
}
