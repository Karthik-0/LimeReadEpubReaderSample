@file:OptIn(ExperimentalReadiumApi::class)

package com.example.epubreader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commitNow
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.epubreader.data.db.BookmarkEntity
import com.example.epubreader.data.db.HighlightEntity
import com.example.epubreader.util.KindleCss
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.SelectableNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    bookId: String,
    onBack: () -> Unit,
    viewModel: ReaderViewModel = hiltViewModel()
) {
    val logTag = "ReaderScreen"
    val state by viewModel.state.collectAsState()
    val chromeVisible by viewModel.chromeVisible.collectAsState()
    val preferences by viewModel.preferences.collectAsState()
    val highlights by viewModel.highlights.collectAsState()
    val activeHighlightId by viewModel.activeHighlightId.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()

    var showTypographySheet by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showHighlights by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var navigator by remember { mutableStateOf<EpubNavigatorFragment?>(null) }
    var hostRestartToken by remember { mutableIntStateOf(0) }
    var hostRestartAttempts by remember { mutableIntStateOf(0) }
    var hostInitFailed by remember { mutableStateOf(false) }

    // Tracks the pending selection for which the user needs to pick a color.
    var pendingSelection by remember { mutableStateOf<org.readium.r2.navigator.Selection?>(null) }
    // Counter incremented when the user taps "Highlight" in the selection ActionMode.
    var selectionRequestCounter by remember { mutableIntStateOf(0) }

    // Cleanup fragment when leaving the screen
    val activity = LocalContext.current as? FragmentActivity
    DisposableEffect(Unit) {
        onDispose {
            val fm = activity?.supportFragmentManager ?: return@onDispose
            if (!fm.isStateSaved) {
                fm.findFragmentByTag("epub-reader-navigator")?.let { frag ->
                    fm.commitNow(allowStateLoss = true) { remove(frag) }
                }
            }
        }
    }

    // Fallback path: if host callback is missed, retrieve navigator directly.
    LaunchedEffect(state, activity, navigator, hostRestartToken) {
        if (navigator != null) return@LaunchedEffect
        (state as? ReaderViewModel.ReaderState.Ready) ?: return@LaunchedEffect
        val hostActivity = activity ?: return@LaunchedEffect

        repeat(40) {
            val byTag = hostActivity.supportFragmentManager
                .findFragmentByTag("epub-reader-navigator") as? EpubNavigatorFragment
            val byType = hostActivity.supportFragmentManager.fragments
                .firstOrNull { it is EpubNavigatorFragment } as? EpubNavigatorFragment
            val found = byTag ?: byType
            if (found != null) {
                Log.d(logTag, "fallback navigator acquired attempt=$it fragmentId=${found.id}")
                navigator = found
                return@LaunchedEffect
            }
            Log.d(
                logTag,
                "fallback attempt=$it navigator still null, fragments=${hostActivity.supportFragmentManager.fragments.map { f -> f::class.java.simpleName + "#" + f.id }}"
            )
            delay(100)
        }
        Log.e(logTag, "navigator not found after fallback retries; restartAttempts=$hostRestartAttempts")
        if (hostRestartAttempts < 2) {
            hostRestartAttempts += 1
            hostRestartToken += 1
        } else {
            hostInitFailed = true
        }
    }

    // Wire navigator: add InputListener, decoration listener, and observe locator
    LaunchedEffect(navigator) {
        val nav = navigator ?: return@LaunchedEffect

        val tapListener = object : InputListener {
            override fun onTap(event: TapEvent): Boolean {
                val width = nav.view?.width?.toFloat() ?: return false
                return when {
                    event.point.x < width / 3f -> { nav.goBackward(); true }
                    event.point.x > width * 2f / 3f -> { nav.goForward(); true }
                    else -> { viewModel.toggleChrome(); true }
                }
            }
        }
        nav.addInputListener(tapListener)

        val decoListener = object : DecorableNavigator.Listener {
            override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean {
                val highlightId = event.decoration.id.removePrefix("highlight-")
                viewModel.setActiveHighlight(highlightId)
                return true
            }
        }
        nav.addDecorationListener("highlights", decoListener)

        nav.currentLocator.collect { locator: Locator ->
            viewModel.saveLocator(locator)
        }
    }

    // Apply decorations whenever highlights or active selection changes
    LaunchedEffect(navigator, highlights, activeHighlightId) {
        val nav = navigator ?: return@LaunchedEffect
        val decorations = highlights.mapNotNull { h ->
            val locator = runCatching {
                Locator.fromJSON(JSONObject(h.locatorJson))
            }.getOrNull() ?: return@mapNotNull null
            Decoration(
                id = "highlight-${h.id}",
                locator = locator,
                style = Decoration.Style.Highlight(
                    tint = HighlightColors.toColorInt(h.color),
                    isActive = h.id == activeHighlightId
                )
            )
        }
        nav.applyDecorations(decorations, "highlights")
    }

    // Push updated preferences to the navigator whenever they change
    LaunchedEffect(navigator, preferences) {
        navigator?.submitPreferences(preferences)
    }

    val chromeSurfaceColor = MaterialTheme.colorScheme.surface.toArgb()

    // Keep system bars visually aligned with the active reading surface.
    LaunchedEffect(activity, preferences.theme, chromeVisible, chromeSurfaceColor) {
        val hostActivity = activity ?: return@LaunchedEffect
        val window = hostActivity.window
        val statusBarColor = if (chromeVisible) {
            chromeSurfaceColor
        } else {
            KindleCss.pageBackgroundColor(preferences.theme)
        }
        window.statusBarColor = statusBarColor
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars =
            if (chromeVisible) {
                ColorUtils.calculateLuminance(statusBarColor) > 0.5
            } else {
                KindleCss.useDarkStatusBarIcons(preferences.theme)
            }
    }

    // Fetch the current selection when the user triggers "Highlight" from the ActionMode
    LaunchedEffect(selectionRequestCounter) {
        if (selectionRequestCounter == 0) return@LaunchedEffect
        val nav = navigator ?: return@LaunchedEffect
        val sel = (nav as? SelectableNavigator)?.currentSelection()
        if (sel != null && !sel.locator.text.highlight.isNullOrBlank()) {
            pendingSelection = sel
        }
    }

    // Derive the active highlight entity for the action sheet
    val activeHighlight: HighlightEntity? = remember(activeHighlightId, highlights) {
        activeHighlightId?.let { id -> highlights.find { it.id == id } }
    }

    val currentLocator by (navigator?.currentLocator?.collectAsState()
        ?: remember { mutableStateOf<Locator?>(null) })
    val currentPageBookmarked = viewModel.isBookmarked(currentLocator)

    Box(modifier = Modifier.fillMaxSize()) {
        when (val s = state) {
            is ReaderViewModel.ReaderState.Loading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }

            is ReaderViewModel.ReaderState.Error -> {
                Text(
                    text = s.message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                )
            }

            is ReaderViewModel.ReaderState.Ready -> {
                // The EPUB navigator fragment fills the whole screen
                key(hostRestartToken) {
                    ReaderFragmentHost(
                        publication = s.publication,
                        initialLocator = s.initialLocator,
                        initialPreferences = preferences,
                        onNavigatorAvailable = { nav ->
                            hostInitFailed = false
                            navigator = nav
                        },
                        onHighlightRequested = {
                            selectionRequestCounter++
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (navigator == null) {
                    Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Text(
                            text = "Loading reader...",
                            modifier = Modifier.padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (hostRestartAttempts > 0 && !hostInitFailed) {
                            Text(
                                text = "Retrying reader initialization...",
                                modifier = Modifier.padding(top = 4.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (hostInitFailed) {
                            Text(
                                text = "Could not initialize reader view. Please go back and reopen the book.",
                                modifier = Modifier.padding(top = 8.dp, start = 24.dp, end = 24.dp),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                // Top chrome
                AnimatedVisibility(
                    visible = chromeVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    TopAppBar(
                        title = {
                            Text(
                                text = s.bookTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    currentLocator?.let { viewModel.toggleBookmark(it) }
                                }
                            ) {
                                Icon(
                                    imageVector = if (currentPageBookmarked) {
                                        Icons.Default.Bookmark
                                    } else {
                                        Icons.Default.BookmarkBorder
                                    },
                                    contentDescription = if (currentPageBookmarked) {
                                        "Remove bookmark"
                                    } else {
                                        "Add bookmark"
                                    }
                                )
                            }
                            IconButton(onClick = { showBookmarks = true }) {
                                Icon(Icons.Default.Bookmarks, contentDescription = "Bookmarks")
                            }
                            IconButton(onClick = { showHighlights = true }) {
                                Icon(Icons.Default.Create, contentDescription = "Highlights")
                            }
                            IconButton(onClick = { showTypographySheet = true }) {
                                Icon(Icons.Default.FormatSize, contentDescription = "Typography")
                            }
                            IconButton(onClick = { showToc = true }) {
                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Table of Contents")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                        )
                    )
                }

                // Bottom chrome: progress indicator
                AnimatedVisibility(
                    visible = chromeVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    BottomChrome(currentLocator = currentLocator)
                }

                if (currentPageBookmarked) {
                    BookmarkRibbon(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 64.dp, end = 12.dp)
                    )
                }

                // TOC slide-in
                if (showToc) {
                    TocScreen(
                        tableOfContents = s.tableOfContents,
                        onEntrySelected = { link: Link ->
                            showToc = false
                            val nav = navigator ?: return@TocScreen
                            val locator = s.publication.locatorFromLink(link) ?: return@TocScreen
                            nav.go(locator)
                            viewModel.showChrome()
                        },
                        onBack = { showToc = false }
                    )
                }

                // Highlights list overlay
                if (showHighlights) {
                    HighlightsScreen(
                        highlights = highlights,
                        onHighlightSelected = { highlight ->
                            showHighlights = false
                            val nav = navigator ?: return@HighlightsScreen
                            val locator = runCatching {
                                Locator.fromJSON(JSONObject(highlight.locatorJson))
                            }.getOrNull() ?: return@HighlightsScreen
                            nav.go(locator)
                            viewModel.showChrome()
                        },
                        onBack = { showHighlights = false }
                    )
                }

                if (showBookmarks) {
                    BookmarksScreen(
                        bookmarks = bookmarks,
                        onBookmarkSelected = { bookmark: BookmarkEntity ->
                            showBookmarks = false
                            val nav = navigator ?: return@BookmarksScreen
                            val locator = runCatching {
                                Locator.fromJSON(JSONObject(bookmark.locatorJson))
                            }.getOrNull() ?: return@BookmarksScreen
                            nav.go(locator)
                            viewModel.showChrome()
                        },
                        onDeleteBookmark = { bookmark ->
                            viewModel.deleteBookmark(bookmark.id)
                        },
                        onBack = { showBookmarks = false }
                    )
                }

                // Typography bottom sheet
                if (showTypographySheet) {
                    TypographySheet(
                        currentPreferences = preferences,
                        onFontSizeSelected = { viewModel.setFontSize(it) },
                        onThemeSelected = { viewModel.setTheme(it) },
                        onDismiss = { showTypographySheet = false }
                    )
                }
            }
        }
    }

    // Color picker shown after user taps "Highlight" in selection ActionMode
    if (pendingSelection != null) {
        HighlightColorPicker(
            onColorSelected = { color ->
                val sel = pendingSelection!!
                viewModel.saveHighlight(
                    locatorJson = sel.locator.toJSON().toString(),
                    text = sel.locator.text.highlight ?: "",
                    color = color
                )
                navigator?.clearSelection()
                pendingSelection = null
            },
            onDismiss = {
                navigator?.clearSelection()
                pendingSelection = null
            }
        )
    }

    // Action sheet shown when the user taps an existing highlight decoration
    if (activeHighlight != null) {
        HighlightActionSheet(
            highlight = activeHighlight,
            onColorChanged = { color ->
                viewModel.updateHighlightColor(activeHighlight.id, color)
                viewModel.setActiveHighlight(null)
            },
            onDelete = {
                viewModel.deleteHighlight(activeHighlight.id)
                viewModel.setActiveHighlight(null)
            },
            onDismiss = { viewModel.setActiveHighlight(null) }
        )
    }
}

@Composable
private fun BottomChrome(currentLocator: Locator?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        val progress = currentLocator?.locations?.totalProgression?.toFloat() ?: 0f
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth()
        )
        val progressText = if (progress > 0f) "${(progress * 100).toInt()}%" else ""
        if (progressText.isNotEmpty()) {
            Text(
                text = progressText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun BookmarkRibbon(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.primary,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Default.Bookmark,
            contentDescription = "Bookmarked page",
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}
