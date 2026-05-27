@file:OptIn(ExperimentalReadiumApi::class)

package com.example.epubreader.ui.reader

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.epubreader.data.db.BookEntity
import com.example.epubreader.data.db.BookmarkEntity
import com.example.epubreader.data.db.HighlightEntity
import com.example.epubreader.data.repository.BookmarkRepository
import com.example.epubreader.data.repository.BookRepository
import com.example.epubreader.data.repository.HighlightRepository
import com.example.epubreader.di.ReaderPrefs
import com.example.epubreader.util.KindleCss
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.toUrl
import org.readium.r2.streamer.PublicationOpener
import java.io.File
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ReaderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext context: Context,
    private val bookRepository: BookRepository,
    private val bookmarkRepository: BookmarkRepository,
    private val highlightRepository: HighlightRepository,
    private val assetRetriever: AssetRetriever,
    private val publicationOpener: PublicationOpener,
    @ReaderPrefs private val dataStore: DataStore<Preferences>
) : ViewModel() {

    private val logTag = "ReaderViewModel"
    private val defaultPageMargins = KindleCss.pageMarginsForDevice(context)

    private val bookmarkProgressEpsilon = 0.01
    private val bookmarkResourceProgressionEpsilon = 0.005

    val bookId: String = checkNotNull(savedStateHandle["bookId"])

    sealed class ReaderState {
        object Loading : ReaderState()
        data class Ready(
            val publication: Publication,
            val initialLocator: Locator?,
            val bookTitle: String,
            val tableOfContents: List<org.readium.r2.shared.publication.Link>
        ) : ReaderState()
        data class Error(val message: String) : ReaderState()
    }

    private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private val _chromeVisible = MutableStateFlow(true)
    val chromeVisible: StateFlow<Boolean> = _chromeVisible.asStateFlow()

    companion object {
        private val FONT_SIZE_KEY = doublePreferencesKey("epub_font_size")
        private val THEME_KEY = stringPreferencesKey("epub_theme")
    }

    val preferences: StateFlow<EpubPreferences> = dataStore.data.map { prefs ->
        KindleCss.readerDefaults(
            theme = prefs[THEME_KEY]?.let { runCatching { Theme.valueOf(it) }.getOrNull() },
            fontSize = prefs[FONT_SIZE_KEY],
            pageMargins = defaultPageMargins
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        KindleCss.readerDefaults(theme = null, fontSize = null, pageMargins = defaultPageMargins)
    )

    private var saveLocatorJob: Job? = null

    init {
        viewModelScope.launch { loadPublication() }
    }

    private suspend fun loadPublication() {
        try {
            val book: BookEntity = bookRepository.getById(bookId) ?: run {
                _state.value = ReaderState.Error("Book not found")
                return
            }

            val epubFile = File(book.filePath)
            if (!epubFile.exists()) {
                _state.value = ReaderState.Error("EPUB file is missing on device")
                return
            }

            val publication = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val url = epubFile.toUri().toUrl()
                if (url == null) {
                    _state.value = ReaderState.Error("Invalid file path")
                    return@withContext null
                }

                val absoluteUrl = url as? AbsoluteUrl
                if (absoluteUrl == null) {
                    _state.value = ReaderState.Error("Cannot resolve file URL")
                    return@withContext null
                }

                val asset = assetRetriever.retrieve(absoluteUrl).getOrElse {
                    _state.value = ReaderState.Error("Cannot open file: $it")
                    return@withContext null
                }

                publicationOpener.open(asset, allowUserInteraction = false).getOrElse {
                    _state.value = ReaderState.Error("Cannot parse EPUB: $it")
                    return@withContext null
                }
            } ?: return

            val initialLocator = book.lastLocatorJson?.let {
                runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull()
            }
            _state.value = ReaderState.Ready(
                publication = publication,
                initialLocator = initialLocator,
                bookTitle = book.title,
                tableOfContents = publication.tableOfContents
            )
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
            throw cancellation
        } catch (t: Throwable) {
            Log.e(logTag, "Failed to load publication for bookId=$bookId", t)
            _state.value = ReaderState.Error(
                t.message?.takeIf { it.isNotBlank() } ?: "Unexpected error while opening EPUB"
            )
        }
    }

    fun toggleChrome() {
        _chromeVisible.value = !_chromeVisible.value
    }

    fun showChrome() {
        _chromeVisible.value = true
    }

    fun saveLocator(locator: Locator) {
        saveLocatorJob?.cancel()
        saveLocatorJob = viewModelScope.launch {
            delay(500)
            bookRepository.updateLocator(bookId, locator.toJSON().toString())
        }
    }

    fun setFontSize(size: Double) {
        viewModelScope.launch {
            dataStore.edit { it[FONT_SIZE_KEY] = size }
        }
    }

    fun setTheme(theme: Theme) {
        viewModelScope.launch {
            dataStore.edit { it[THEME_KEY] = theme.name }
        }
    }

    // ── Bookmarks ─────────────────────────────────────────────────────────────

    val bookmarks: StateFlow<List<BookmarkEntity>> =
        bookmarkRepository.getBookmarksForBook(bookId)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun toggleBookmark(locator: Locator) {
        viewModelScope.launch {
            val existing = bookmarkForLocator(locator)
            if (existing != null) {
                bookmarkRepository.deleteById(existing.id)
                return@launch
            }

            val rawSnippet = locator.text.highlight
                ?: locator.text.before
                ?: locator.text.after
                ?: ""
            val snippet = rawSnippet.trim().ifBlank { "Bookmarked location" }.take(80)

            bookmarkRepository.insert(
                BookmarkEntity(
                    id = UUID.randomUUID().toString(),
                    bookId = bookId,
                    locatorJson = locator.toJSON().toString(),
                    snippet = snippet,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun isBookmarked(locator: Locator?): Boolean {
        return locator != null && bookmarkForLocator(locator) != null
    }

    fun deleteBookmark(id: String) {
        viewModelScope.launch { bookmarkRepository.deleteById(id) }
    }

    private fun bookmarkForLocator(locator: Locator): BookmarkEntity? {
        val href = locator.href.toString()
        return bookmarks.value.firstOrNull { entity ->
            val other = runCatching {
                Locator.fromJSON(JSONObject(entity.locatorJson))
            }.getOrNull() ?: return@firstOrNull false

            val sameHref = other.href.toString() == href
            if (!sameHref) return@firstOrNull false

            isSameBookmarkLocation(locator, other)
        }
    }

    private fun isSameBookmarkLocation(current: Locator, bookmarked: Locator): Boolean {
        val currentTotalProgression = current.locations.totalProgression
        val bookmarkedTotalProgression = bookmarked.locations.totalProgression
        if (currentTotalProgression != null && bookmarkedTotalProgression != null) {
            return kotlin.math.abs(currentTotalProgression - bookmarkedTotalProgression) <= bookmarkProgressEpsilon
        }

        val currentPosition = current.locations.position
        val bookmarkedPosition = bookmarked.locations.position
        if (currentPosition != null && bookmarkedPosition != null) {
            return currentPosition == bookmarkedPosition
        }

        val currentResourceProgression = current.locations.progression
        val bookmarkedResourceProgression = bookmarked.locations.progression
        if (currentResourceProgression != null && bookmarkedResourceProgression != null) {
            return kotlin.math.abs(currentResourceProgression - bookmarkedResourceProgression) <=
                bookmarkResourceProgressionEpsilon
        }

        val currentFragment = current.locations.fragments.firstOrNull()
        val bookmarkedFragment = bookmarked.locations.fragments.firstOrNull()
        if (!currentFragment.isNullOrBlank() && !bookmarkedFragment.isNullOrBlank()) {
            return currentFragment == bookmarkedFragment
        }

        // If we don't have enough precision metadata, avoid chapter-wide false positives.
        return false
    }

    // ── Highlights ────────────────────────────────────────────────────────────

    val highlights: StateFlow<List<HighlightEntity>> =
        highlightRepository.getHighlightsForBook(bookId)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _activeHighlightId = MutableStateFlow<String?>(null)
    val activeHighlightId: StateFlow<String?> = _activeHighlightId.asStateFlow()

    fun setActiveHighlight(id: String?) {
        _activeHighlightId.value = id
    }

    fun saveHighlight(locatorJson: String, text: String, color: String) {
        viewModelScope.launch {
            highlightRepository.insert(
                HighlightEntity(
                    id = UUID.randomUUID().toString(),
                    bookId = bookId,
                    locatorJson = locatorJson,
                    highlightedText = text,
                    color = color,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteHighlight(id: String) {
        viewModelScope.launch { highlightRepository.deleteById(id) }
    }

    fun updateHighlightColor(id: String, color: String) {
        viewModelScope.launch {
            val entity = highlights.value.find { it.id == id } ?: return@launch
            highlightRepository.update(entity.copy(color = color))
        }
    }

    override fun onCleared() {
        super.onCleared()
        (state.value as? ReaderState.Ready)?.publication?.close()
    }
}
