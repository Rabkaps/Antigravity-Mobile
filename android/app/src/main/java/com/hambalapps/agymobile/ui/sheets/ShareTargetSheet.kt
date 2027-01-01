package com.hambalapps.agymobile.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hambalapps.agymobile.data.acp.SessionSummary
import com.hambalapps.agymobile.ui.chat.ActiveChatTabUi
import com.hambalapps.agymobile.ui.chat.PendingSharePayload
import com.hambalapps.agymobile.ui.desktop.AdaptiveSheetContainer
import com.hambalapps.agymobile.ui.theme.M3ExpressiveShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareTargetSheet(
    payload: PendingSharePayload,
    currentChatTitle: String?,
    activeChatTabs: List<ActiveChatTabUi>,
    recentSessions: List<SessionSummary>,
    isDesktop: Boolean = false,
    onSendToCurrentChat: () -> Unit,
    onSendToNewChat: () -> Unit,
    onSendToLiveSession: (String) -> Unit,
    onSendToSavedSession: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val openOtherTabs = activeChatTabs.filterNot { it.isCurrent }
    val openIds = activeChatTabs.map { it.sessionId }.toSet()
    val selectableRecent = recentSessions
        .filter { it.id !in openIds }
        .take(15)

    val previewText = buildString {
        if (payload.subject.isNotBlank() && !payload.text.contains(payload.subject, ignoreCase = true)) {
            append(payload.subject.trim())
            if (payload.text.isNotBlank()) append("\n")
        }
        if (payload.text.isNotBlank()) append(payload.text.trim())
    }.trim()

    AdaptiveSheetContainer(
        isDesktop = isDesktop,
        onDismiss = onDismiss,
        maxWidth = 560.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = M3ExpressiveShape.Large,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(9.dp)
                            .size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "Share to Antigravity",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Prefills composer without auto-sending",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Shared content preview
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = M3ExpressiveShape.Large,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (previewText.isNotBlank()) {
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (payload.attachments.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            payload.attachments.forEach { att ->
                                Surface(
                                    shape = M3ExpressiveShape.Full,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (att.isImage) Icons.Rounded.Image else Icons.Rounded.AttachFile,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = att.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Primary actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSendToCurrentChat,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                    shape = M3ExpressiveShape.groupLeftShape
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubbleOutline,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(18.dp)
                    )
                    Text(
                        text = currentChatTitle?.takeIf { it.isNotBlank() }?.let { "Current" } ?: "Current Chat",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = onSendToNewChat,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                    shape = M3ExpressiveShape.groupRightShape
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(18.dp)
                    )
                    Text("New Chat", maxLines = 1)
                }
            }

            if (openOtherTabs.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Open Tabs",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    openOtherTabs.forEach { tab ->
                        ShareSessionRow(
                            title = tab.title.ifBlank { "Open Chat" },
                            subtitle = if (tab.isStreaming) "Running…" else "Live tab",
                            onClick = { onSendToLiveSession(tab.sessionId) }
                        )
                    }
                }
            }

            if (selectableRecent.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Recent Chats",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(
                    modifier = Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectableRecent.forEach { session ->
                        ShareSessionRow(
                            title = session.title.ifBlank { "Saved Chat" },
                            subtitle = session.cwd.substringAfterLast('/').takeIf { it.isNotBlank() },
                            onClick = { onSendToSavedSession(session.id) }
                        )
                    }
                }
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun ShareSessionRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = M3ExpressiveShape.Medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Forum,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
