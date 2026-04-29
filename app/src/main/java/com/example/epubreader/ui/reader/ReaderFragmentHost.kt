@file:OptIn(ExperimentalReadiumApi::class)

package com.example.epubreader.ui.reader

import android.os.Bundle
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

@Composable
fun ReaderFragmentHost(
    publication: Publication,
    initialLocator: Locator?,
    initialPreferences: EpubPreferences,
    onNavigatorAvailable: (EpubNavigatorFragment) -> Unit,
    modifier: Modifier = Modifier
) {
    val containerId by remember { mutableIntStateOf(View.generateViewId()) }
    val navigatorFactory = remember(publication) { EpubNavigatorFactory(publication) }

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
                    configuration = EpubNavigatorFragment.Configuration()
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
