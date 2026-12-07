package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.intelligence.GlobalHistoryEvent
import com.example.intelligence.GlobalHistoryStore
import com.example.intelligence.HistoryDomain
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun GlobalHistorySection(
    events: List<GlobalHistoryEvent>,
    domainFilter: HistoryDomain?,
    historyStore: GlobalHistoryStore,
    onClearDomain: (HistoryDomain?) -> Unit,
    onExportNotice: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    val domainEvents = remember(events, domainFilter) {
        if (domainFilter == null) events else events.filter { it.domain == domainFilter }
    }
    val categories = remember(domainEvents) {
        domainEvents.map { it.category }.distinct().take(6)
    }
    val filtered = remember(domainEvents, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        domainEvents.filter { ev ->
            val catOk = selectedCategory == null || ev.category.equals(selectedCategory, ignoreCase = true)
            val qOk = q.isBlank() ||
                ev.title.lowercase().contains(q) ||
                ev.detail.lowercase().contains(q) ||
                ev.category.lowercase().contains(q) ||
                ev.targetArtifact.lowercase().contains(q)
            catOk && qOk
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.History, contentDescription = "History", tint = ArcCyan, modifier = Modifier.size(18.dp))
                Text(
                    text = "${domainFilter?.label ?: "Global"} History (${filtered.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        val md = historyStore.exportAsMarkdown(domain = domainFilter, query = searchQuery)
                        clipboard.setText(AnnotatedString(md))
                        onExportNotice("Copied ${filtered.size} history item(s) to clipboard.")
                    },
                    modifier = Modifier.testTag("history_export_btn")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Export History", tint = StarkGold, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Export", color = StarkGold, style = MaterialTheme.typography.labelSmall)
                }
                if (domainEvents.isNotEmpty()) {
                    IconButton(onClick = { onClearDomain(domainFilter) }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear History", tint = AlertCrimson, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search timestamps, targets, actions...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search history", tint = TextSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = HudSurfaceElevated,
                unfocusedContainerColor = HudSurface,
                focusedBorderColor = ArcCyan,
                unfocusedBorderColor = HudSurfaceBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_input")
        )

        if (categories.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ArcCyan.copy(alpha = 0.2f),
                        selectedLabelColor = ArcCyan
                    )
                )
                categories.take(3).forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.take(14), style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StarkGold.copy(alpha = 0.2f),
                            selectedLabelColor = StarkGold
                        )
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Surface(
                color = HudSurface,
                border = BorderStroke(1.dp, HudSurfaceBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No history entries yet for ${domainFilter?.label ?: "this view"}. Actions and checks appear here with timestamps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            filtered.take(40).forEach { ev ->
                val outcomeColor = when {
                    ev.outcome.contains("FAIL", true) || ev.outcome.contains("BLOCK", true) -> AlertCrimson
                    ev.outcome.contains("WARN", true) -> Color(0xFFF59E0B)
                    else -> EmeraldOnline
                }
                Surface(
                    color = HudSurface,
                    border = BorderStroke(1.dp, HudSurfaceBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${ev.category} • ${ev.formattedTimestamp()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Text(
                                text = ev.outcome,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = outcomeColor
                            )
                        }
                        Text(
                            text = ev.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        if (ev.detail.isNotBlank()) {
                            Text(
                                text = ev.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        if (ev.targetArtifact.isNotBlank()) {
                            Text(
                                text = "Artifact: ${ev.targetArtifact}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StarkGold
                            )
                        }
                    }
                }
            }
        }
    }
}
