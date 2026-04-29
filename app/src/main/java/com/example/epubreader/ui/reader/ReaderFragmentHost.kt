@file:OptIn(ExperimentalReadiumApi::class)

package com.example.epubreader.ui.reader

import android.os.Bundle
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commitNow
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication

private const val NAVIGATOR_TAG = "epub-reader-navigator"

/** Menu item id for the "Highlight" action in the text-selection context menu. */
private const val MENU_HIGHLIGHT_ID = 1

@Composable
fun ReaderFragmentHost(
    publication: Publication,
    initialLocator: Locator?,
    initialPreferences: EpubPreferences,
    onNavigatorAvailable: (EpubNavigatorFragment) -> Unit,
    onHighlightRequested: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerId by remember { mutableIntStateOf(View.generateViewId()) }
    val navigatorFactory = remember(publication) { EpubNavigatorFactory(publication) }

    // Stable reference to the callback so the configuration captures it correctly.
    val selectionCallback = remember {
        object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                menu.add(Menu.NONE, MENU_HIGHLIGHT_ID, Menu.NONE, "Highlight")
                return true
            }
            override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false
            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                if (item.itemId == MENU_HIGHLIGHT_ID) {
                    onHighlightRequested()
                    return true
                }
                return false
            }
            override fun onDestroyActionMode(mode: ActionMode) {}
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            FragmentContainerView(ctx).apply { id = containerId }
        },
        update = { container ->
            val activity = container.context as? FragmentActivity ?: return@AndroidView
            val fm = activity.supportFragmentManager

            var fragment = fm.findFragmentByTag(NAVIGATOR_TAG) as? EpubNavigatorFragment
            if (fragment == null) {
                fm.fragmentFactory = navigatorFactory.createFragmentFactory(
                    initialLocator = initialLocator,
                    initialPreferences = initialPreferences,
                    listener = null,
                    configuration = EpubNavigatorFragment.Configuration {
                        selectionActionModeCallback = selectionCallback
                    }
                )
                fm.commitNow {
                    add(containerId, EpubNavigatorFragment::class.java, Bundle(), NAVIGATOR_TAG)
                }
                fragment = fm.findFragmentByTag(NAVIGATOR_TAG) as? EpubNavigatorFragment
            }
            fragment?.let { nav -> onNavigatorAvailable(nav) }
        }
    )

    DisposableEffect(Unit) {
        onDispose { /* fragment cleanup is handled in ReaderScreen via DisposableEffect */ }
    }
}
