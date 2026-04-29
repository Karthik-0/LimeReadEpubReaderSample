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
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commitNow
import androidx.hilt.navigation.compose.hiltViewModel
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
    val state by viewModel.state.collectAsState()
    val chromeVisible by viewModel.chromeVisible.collectAsState()
    val preferences by viewModel.preferences.collectAsState()

    var showTypographySheet by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var navigator by remember { mutableStateOf<EpubNavigatorFragment?>(null) }

    // Cleanup fragment when leaving the screen
    val activity = LocalContext.current as? FragmentActivity
    DisposableEffect(Unit) {
        onDispose {
            activity?.supportFragmentManager?.findFragmentByTag("epub-reader-navigator")?.let { frag ->
                activity.supportFragmentManager.commitNow { remove(frag) }
            }
        }
    }

    // Wire navigator: add InputListener and observe locator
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
        nav.currentLocator.collect { locator: Locator ->
            viewModel.saveLocator(locator)
        }
    }

    // Push updated preferences to the navigator whenever they change
    LaunchedEffect(navigator, preferences) {
        navigator?.submitPreferences(preferences)
    }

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
                ReaderFragmentHost(
                    publication = s.publication,
                    initialLocator = s.initialLocator,
                    initialPreferences = preferences,
                    onNavigatorAvailable = { nav ->
                        if (navigator == null) navigator = nav
                    },
                    modifier = Modifier.fillMaxSize()
                )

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
                    BottomChrome(navigator = navigator)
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
}

@Composable
private fun BottomChrome(navigator: EpubNavigatorFragment?) {
    val currentLocator by (navigator?.currentLocator?.collectAsState()
        ?: remember { mutableStateOf(null) })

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
