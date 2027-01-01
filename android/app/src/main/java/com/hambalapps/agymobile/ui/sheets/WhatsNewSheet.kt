package com.hambalapps.agymobile.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.hambalapps.agymobile.ui.desktop.AdaptiveSheetContainer
import com.hambalapps.agymobile.ui.theme.M3ExpressiveShape

data class WhatsNewHighlight(
    val icon: ImageVector,
    val title: String,
    val description: String
)

data class WhatsNewRelease(
    val versionName: String,
    val title: String,
    val highlights: List<WhatsNewHighlight>
)

object WhatsNewCatalog {
    val releases: List<WhatsNewRelease> = listOf(
        WhatsNewRelease(
            versionName = "2.2.0-beta.2",
            title = "Fixes & What's New",
            highlights = listOf(
                WhatsNewHighlight(
                    icon = Icons.Rounded.Share,
                    title = "Share Menu File Attachment Fix",
                    description = "Fixed an issue where shared files and images were cancelled before attaching. Now also reads ClipData and data URI shares."
                ),
                WhatsNewHighlight(
                    icon = Icons.Rounded.SystemUpdate,
                    title = "Built-In Updater JSON Fix",
                    description = "Handled null release notes and names from GitHub Releases so update checks work reliably."
                ),
                WhatsNewHighlight(
                    icon = Icons.Rounded.NewReleases,
                    title = "What's New Dialog",
                    description = "See highlights automatically after updating, or anytime from Settings and About."
                )
            )
        ),
        WhatsNewRelease(
            versionName = "2.2.0-beta.1",
            title = "Share Menu, Updater & Quick Actions",
            highlights = listOf(
                WhatsNewHighlight(
                    icon = Icons.Rounded.Share,
                    title = "Android Share Menu",
                    description = "Share text, links, images, or files directly into your current chat, a new chat, or any recent conversation without auto-sending."
                ),
                WhatsNewHighlight(
                    icon = Icons.Rounded.SystemUpdate,
                    title = "Built-In App Updater",
                    description = "Checks GitHub Releases for new APKs with a beta/pre-release toggle, in-app changelog, download progress, and one-tap install."
                ),
                WhatsNewHighlight(
                    icon = Icons.Rounded.Layers,
                    title = "ARTEMIS in Desktop View",
                    description = "Added the Phone Control button with live status dot to the Desktop top bar plus the Ctrl+Shift+A shortcut."
                ),
                WhatsNewHighlight(
                    icon = Icons.Rounded.TouchApp,
                    title = "Quick Actions & QS Tile",
                    description = "Long-press the app icon for Phone Control, New Chat, Voice Prompt, and Terminal, or toggle ARTEMIS from the Quick Settings tile."
                )
            )
        ),
        WhatsNewRelease(
            versionName = "2.1.0-beta.5",
            title = "Model & Effort Persistence",
            highlights = listOf(
                WhatsNewHighlight(
                    icon = Icons.Rounded.Memory,
                    title = "Remembered Model & Effort",
                    description = "Automatically persists and restores your last-used model and thinking effort across sessions."
                )
            )
        ),
        WhatsNewRelease(
            versionName = "2.1.0-beta.4",
            title = "Neural TTS & HUD Stability",
            highlights = listOf(
                WhatsNewHighlight(
                    icon = Icons.Rounded.RecordVoiceOver,
                    title = "Smart Neural TTS Voice Picker",
                    description = "Added a voice picker for Floating HUD voice replies with speech-rate control and preview."
                ),
                WhatsNewHighlight(
                    icon = Icons.Rounded.BugReport,
                    title = "HUD Stability Improvements",
                    description = "Removed aggressive unchanged-screen auto-stop so longer phone control tasks complete smoothly."
                )
            )
        )
    )
}

@Composable
fun WhatsNewSheet(
    currentVersion: String,
    isDesktop: Boolean = false,
    onDismiss: () -> Unit
) {
    val activeRelease = remember(currentVersion) {
        WhatsNewCatalog.releases.firstOrNull {
            it.versionName.equals(currentVersion.removePrefix("v").removePrefix("V"), ignoreCase = true)
        } ?: WhatsNewCatalog.releases.first()
    }
    val earlierReleases = remember(activeRelease) {
        WhatsNewCatalog.releases.filterNot { it.versionName == activeRelease.versionName }
    }
    var showEarlier by remember { mutableStateOf(false) }

    AdaptiveSheetContainer(
        isDesktop = isDesktop,
        onDismiss = onDismiss,
        maxWidth = 580.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Header
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = M3ExpressiveShape.ExtraLarge,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = M3ExpressiveShape.Large,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(24.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "What's New",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = M3ExpressiveShape.Full,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "v$currentVersion",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = activeRelease.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Current version highlights
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                activeRelease.highlights.forEach { item ->
                    WhatsNewHighlightCard(item)
                }
            }

            // Earlier releases collapsible section
            if (earlierReleases.isNotEmpty()) {
                HorizontalDivider()
                TextButton(
                    onClick = { showEarlier = !showEarlier },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (showEarlier) "Hide Earlier Releases" else "Earlier Releases",
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showEarlier) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null
                    )
                }

                AnimatedVisibility(visible = showEarlier) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        earlierReleases.forEach { release ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = M3ExpressiveShape.Large,
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "v${release.versionName} · ${release.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    release.highlights.forEach { item ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .size(16.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = item.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                shape = M3ExpressiveShape.Full
            ) {
                Text("Got it")
            }
        }
    }
}

@Composable
private fun WhatsNewHighlightCard(item: WhatsNewHighlight) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = M3ExpressiveShape.Large,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = M3ExpressiveShape.Medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(18.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
