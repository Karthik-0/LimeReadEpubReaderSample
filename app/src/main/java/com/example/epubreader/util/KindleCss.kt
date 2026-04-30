@file:OptIn(ExperimentalReadiumApi::class)

package com.example.epubreader.util

import android.content.Context
import android.graphics.Color
import androidx.core.graphics.toColorInt
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.RsProperties
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi

object KindleCss {

    val literataFontFamily = FontFamily("Literata")

    private const val phonePageMargins = 1.0
    private const val tabletPageMargins = 2.6

    fun pageMarginsForDevice(context: Context): Double {
        val swDp = context.resources.configuration.smallestScreenWidthDp
        return if (swDp >= 600) tabletPageMargins else phonePageMargins
    }

    fun readerDefaults(
        theme: Theme?,
        fontSize: Double?,
        pageMargins: Double
    ): EpubPreferences {
        return EpubPreferences(
            theme = theme,
            fontSize = fontSize,
            fontFamily = literataFontFamily,
            pageMargins = pageMargins,
            lineHeight = 1.55,
            paragraphIndent = 1.2,
            hyphens = true,
            textAlign = TextAlign.JUSTIFY,
            publisherStyles = false
        )
    }

    fun rsProperties(): RsProperties {
        return RsProperties(
            overrides = mapOf(
                "--RS__baseFontFamily" to "\"Literata\", Georgia, serif",
                "--RS__baseLineHeight" to "1.55",
                "--RS__paraIndent" to "1.2em"
            )
        )
    }

    fun pageBackgroundColor(theme: Theme?): Int {
        return when (theme ?: Theme.LIGHT) {
            Theme.LIGHT -> Color.WHITE
            Theme.SEPIA -> "#FBF0D9".toColorInt()
            Theme.DARK -> Color.BLACK
        }
    }

    fun useDarkStatusBarIcons(theme: Theme?): Boolean {
        return when (theme ?: Theme.LIGHT) {
            Theme.LIGHT, Theme.SEPIA -> true
            Theme.DARK -> false
        }
    }
}
