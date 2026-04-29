package com.example.epubreader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.example.epubreader.data.db.HighlightEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen overlay that lists all highlights for the current book.
 * Tapping a highlight jumps to that position in the reader and closes the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HighlightsScreen(
    highlights: List<HighlightEntity>,
    onHighlightSelected: (HighlightEntity) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Highlights") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (highlights.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No highlights yet.\nLong-press text and tap Highlight.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                items(highlights, key = { it.id }) { highlight ->
                    val colorInt = HighlightColors.toColorInt(highlight.color)
                    val swatchColor = HighlightColors.toComposeColor(highlight.color)
                    val dateText = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                        .format(Date(highlight.createdAt))

                    Column(
                        modifier = Modifier
                            .clickable { onHighlightSelected(highlight) }
                    ) {
                        ListItem(
                            leadingContent = {
                                // Color swatch bar on the left
                                Box(
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .drawBehind {
                                            drawRect(
                                                color = swatchColor,
                                                topLeft = Offset.Zero,
                                                size = Size(8.dp.toPx(), size.height)
                                            )
                                        }
                                        .padding(start = 12.dp)
                                )
                            },
                            headlineContent = {
                                Text(
                                    text = highlight.highlightedText.take(120),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = dateText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
