@file:OptIn(ExperimentalReadiumApi::class)

package com.example.epubreader.ui.reader

import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.util.Log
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
import com.example.epubreader.util.KindleCss
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication

private const val NAVIGATOR_TAG = "epub-reader-navigator"
private const val READER_HOST_TAG = "ReaderFragmentHost"

/** Menu item id for the "Highlight" action in the text-selection context menu. */
private const val MENU_HIGHLIGHT_YELLOW_ID = 1
private const val MENU_HIGHLIGHT_BLUE_ID = 2
private const val MENU_HIGHLIGHT_PINK_ID = 3
private const val MENU_HIGHLIGHT_ORANGE_ID = 4

@Composable
fun ReaderFragmentHost(
    publication: Publication,
    initialLocator: Locator?,
    initialPreferences: EpubPreferences,
    onNavigatorAvailable: (EpubNavigatorFragment) -> Unit,
    onHighlightColorRequested: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val containerId by remember { mutableIntStateOf(View.generateViewId()) }
    val navigatorFactory = remember(publication) { EpubNavigatorFactory(publication) }

    // Stable reference to the callback so the configuration captures it correctly.
    val selectionCallback = remember {
        object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                val yellow = menu.add(
                    Menu.NONE,
                    MENU_HIGHLIGHT_YELLOW_ID,
                    Menu.NONE,
                    colorSwatchTitle(HighlightColors.YELLOW)
                )
                val blue = menu.add(
                    Menu.NONE,
                    MENU_HIGHLIGHT_BLUE_ID,
                    Menu.NONE,
                    colorSwatchTitle(HighlightColors.BLUE)
                )
                val pink = menu.add(
                    Menu.NONE,
                    MENU_HIGHLIGHT_PINK_ID,
                    Menu.NONE,
                    colorSwatchTitle(HighlightColors.PINK)
                )
                val orange = menu.add(
                    Menu.NONE,
                    MENU_HIGHLIGHT_ORANGE_ID,
                    Menu.NONE,
                    colorSwatchTitle(HighlightColors.ORANGE)
                )

                configureSwatchMenuItem(yellow, "Yellow highlight")
                configureSwatchMenuItem(blue, "Blue highlight")
                configureSwatchMenuItem(pink, "Pink highlight")
                configureSwatchMenuItem(orange, "Orange highlight")
                return true
            }
            override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false
            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                when (item.itemId) {
                    MENU_HIGHLIGHT_YELLOW_ID -> onHighlightColorRequested(HighlightColors.YELLOW)
                    MENU_HIGHLIGHT_BLUE_ID -> onHighlightColorRequested(HighlightColors.BLUE)
                    MENU_HIGHLIGHT_PINK_ID -> onHighlightColorRequested(HighlightColors.PINK)
                    MENU_HIGHLIGHT_ORANGE_ID -> onHighlightColorRequested(HighlightColors.ORANGE)
                    else -> return false
                }
                mode.finish()
                return true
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
            val activity = container.context.findFragmentActivity() ?: return@AndroidView
            val fm = activity.supportFragmentManager

            var fragment = (fm.findFragmentById(containerId) as? EpubNavigatorFragment)
                ?: (fm.findFragmentByTag(NAVIGATOR_TAG) as? EpubNavigatorFragment)
            Log.d(
                READER_HOST_TAG,
                "update containerId=$containerId fragmentById=${fm.findFragmentById(containerId)} fragmentByTag=${fm.findFragmentByTag(NAVIGATOR_TAG)}"
            )
            // A tagged fragment can outlive the AndroidView container across lifecycle changes.
            // Recreate it if it's missing or attached to a different container id.
            if (fragment == null || fragment.id != containerId) {
                fragment?.let { stale ->
                    fm.commitNow(allowStateLoss = true) { remove(stale) }
                }
                fm.fragmentFactory = navigatorFactory.createFragmentFactory(
                    initialLocator = initialLocator,
                    initialPreferences = initialPreferences,
                    listener = null,
                    configuration = EpubNavigatorFragment.Configuration {
                        selectionActionModeCallback = selectionCallback
                        readiumCssRsProperties = KindleCss.rsProperties()
                        servedAssets += "fonts/.*"
                        addFontFamilyDeclaration(KindleCss.literataFontFamily) {
                            addFontFace {
                                addSource("fonts/Literata-Variable.ttf", preload = true)
                                setFontWeight(200..900)
                            }
                        }
                    }
                )
                fm.commitNow(allowStateLoss = true) {
                    replace(containerId, EpubNavigatorFragment::class.java, Bundle(), NAVIGATOR_TAG)
                }
                fragment = (fm.findFragmentById(containerId) as? EpubNavigatorFragment)
                    ?: (fm.findFragmentByTag(NAVIGATOR_TAG) as? EpubNavigatorFragment)
                Log.d(
                    READER_HOST_TAG,
                    "after replace containerId=$containerId fragment=$fragment"
                )
            }
            fragment?.let { nav ->
                Log.d(READER_HOST_TAG, "onNavigatorAvailable fragmentId=${nav.id}")
                onNavigatorAvailable(nav)
            }
        }
    )

    DisposableEffect(Unit) {
        onDispose { /* fragment cleanup is handled in ReaderScreen via DisposableEffect */ }
    }
}

private fun configureSwatchMenuItem(item: MenuItem, contentDescription: String) {
    item.contentDescription = contentDescription
    item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
}

private fun colorSwatchTitle(colorName: String): CharSequence {
    val swatch = SpannableString("⬤")
    swatch.setSpan(
        ForegroundColorSpan(HighlightColors.toColorInt(colorName)),
        0,
        swatch.length,
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    swatch.setSpan(
        AbsoluteSizeSpan(24, true),
        0,
        swatch.length,
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    return swatch
}

private fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return null
}
