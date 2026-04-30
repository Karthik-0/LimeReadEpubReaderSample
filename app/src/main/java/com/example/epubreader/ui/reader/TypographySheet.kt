@file:OptIn(ExperimentalReadiumApi::class)

package com.example.epubreader.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi

private data class FontSizeOption(val label: String, val size: Double)

private val fontSizeOptions = listOf(
    FontSizeOption("A", 0.85),
    FontSizeOption("A", 1.0),
    FontSizeOption("A", 1.35)
)

private data class ThemeOption(val label: String, val theme: Theme, val bg: Color, val fg: Color)

private val themeOptions = listOf(
    ThemeOption("Light", Theme.LIGHT, Color.White, Color.Black),
    ThemeOption("Sepia", Theme.SEPIA, Color(0xFFFBF0D9), Color(0xFF3A2E1F)),
    ThemeOption("Dark", Theme.DARK, Color(0xFF1C1C1E), Color.White)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TypographySheet(
    currentPreferences: EpubPreferences,
    onFontSizeSelected: (Double) -> Unit,
    onThemeSelected: (Theme) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Font size row
            Text("Font Size", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                fontSizeOptions.forEachIndexed { index, option ->
                    val isSelected = currentPreferences.fontSize == option.size ||
                        (currentPreferences.fontSize == null && index == 1)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(if (index == 0) 36.dp else if (index == 1) 44.dp else 52.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { onFontSizeSelected(option.size) }
                    ) {
                        Text(
                            text = option.label,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Theme row
            Text("Theme", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                themeOptions.forEach { option ->
                    val isSelected = currentPreferences.theme == option.theme ||
                        (currentPreferences.theme == null && option.theme == Theme.LIGHT)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                            .height(48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(option.bg)
                            .border(
                                BorderStroke(
                                    if (isSelected) 2.dp else 0.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else Color.Transparent
                                ),
                                MaterialTheme.shapes.small
                            )
                            .clickable { onThemeSelected(option.theme) }
                    ) {
                        Text(
                            text = option.label,
                            color = option.fg,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Box(modifier = Modifier.height(16.dp)) // bottom padding for sheet
        }
    }
}
