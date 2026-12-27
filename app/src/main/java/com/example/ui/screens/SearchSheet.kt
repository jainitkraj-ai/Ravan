package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.SearchHit
import com.example.ui.components.ravanHorizontalScrollbar
import com.example.ui.components.ravanLazyVerticalScrollbar
import com.example.ui.theme.RavanBgNavy
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultSearchSheet(
    query: String,
    activeFilter: String,
    results: List<SearchHit>,
    onQueryChange: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onSelectHit: (SearchHit) -> Unit,
    onDismiss: () -> Unit
) {
    val filters = listOf("All", "Memory", "Chats", "Projects", "Answers", "Tasks", "Workflows")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = RavanBgNavy
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Search Encrypted Vault", style = MaterialTheme.typography.titleLarge, color = RavanTextPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close search", tint = RavanTextSecondary)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search notes, chats, projects, tasks & answers…", color = RavanTextMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = RavanCyan) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RavanBlue,
                    unfocusedBorderColor = RavanBorderSubtle,
                    focusedTextColor = RavanTextPrimary,
                    unfocusedTextColor = RavanTextPrimary,
                    focusedContainerColor = RavanSurface,
                    unfocusedContainerColor = RavanSurface
                ),
                modifier = Modifier.fillMaxWidth()
            )

            val filterScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .ravanHorizontalScrollbar(filterScroll)
                    .horizontalScroll(filterScroll),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filters.forEach { f ->
                    FilterChip(
                        selected = activeFilter == f,
                        onClick = { onFilterChange(f) },
                        label = { Text(f) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RavanBlue.copy(alpha = 0.28f),
                            selectedLabelColor = RavanCyan
                        )
                    )
                }
            }

            val resultsListState = rememberLazyListState()
            LazyColumn(
                state = resultsListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .ravanLazyVerticalScrollbar(resultsListState),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (query.isNotBlank() && results.isEmpty()) {
                    item {
                        Text(
                            text = "No matching records in your local encrypted vault under \"$activeFilter\". RAVAN won't guess.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RavanTextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                items(results, key = { it.id }) { hit ->
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectHit(hit) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "${hit.type} • ${hit.title}",
                                style = MaterialTheme.typography.labelLarge,
                                color = RavanCyan
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = hit.snippet,
                                style = MaterialTheme.typography.bodySmall,
                                color = RavanTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
