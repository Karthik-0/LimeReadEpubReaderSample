package com.example.epubreader.ui.reader

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/**
 * Dialog shown after the user taps "Highlight" in the text-selection menu.
 * Displays 4 color swatches and a Cancel button.
 */
@Composable
fun HighlightColorPicker(
    onColorSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Highlight color", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                HighlightColors.all.forEach { (name, composeColor) ->
                    ColorCircle(
                        color = composeColor,
                        onClick = { onColorSelected(name) }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun ColorCircle(color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape)
            .clickable(onClick = onClick)
    )
}

/**
 * Maps highlight color names to Compose colors and Android @ColorInt values used
 * by the Readium [Decoration] API.
 */
object HighlightColors {
    const val YELLOW = "yellow"
    const val BLUE = "blue"
    const val PINK = "pink"
    const val ORANGE = "orange"

    val all: List<Pair<String, Color>> = listOf(
        YELLOW to Color(0xFFFFEB3B),
        BLUE   to Color(0xFF90CAF9),
        PINK   to Color(0xFFF8BBD0),
        ORANGE to Color(0xFFFFCC80)
    )

    /** Returns an Android @ColorInt for use in Readium Decoration styling. */
    fun toColorInt(name: String): Int = when (name) {
        YELLOW -> AndroidColor.rgb(255, 235, 59)
        BLUE   -> AndroidColor.rgb(144, 202, 249)
        PINK   -> AndroidColor.rgb(248, 187, 208)
        ORANGE -> AndroidColor.rgb(255, 204, 128)
        else   -> AndroidColor.rgb(255, 235, 59)
    }

    fun toComposeColor(name: String): Color =
        all.firstOrNull { it.first == name }?.second ?: Color(0xFFFFEB3B)
}
