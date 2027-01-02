package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.StudyDocument
import com.example.data.StudySubject
import com.example.data.UiState
import com.example.ui.components.CampusEmptyState
import com.example.ui.components.DocumentListItem
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.subjectVisualFor

@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    documentsState: UiState<List<StudyDocument>>,
    subjects: List<StudySubject>,
    isAdmin: Boolean,
    onOpenDocument: (StudyDocument) -> Unit,
    onEditDocument: (StudyDocument) -> Unit,
    onToggleVisibility: (StudyDocument) -> Unit,
    onDeleteDocument: (StudyDocument) -> Unit,
    modifier: Modifier = Modifier,
    onCopyDocument: (StudyDocument) -> Unit = {},
    onCutDocument: (StudyDocument) -> Unit = {},
    onRequestMove: (StudyDocument) -> Unit = {},
) {
    val subjectColorMap = remember(subjects) {
        subjects.associate { it.id to subjectVisualFor(it.colorKey).start }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Search materials",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_all_hint),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search all materials",
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.testTag("clear_all_search"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("all_search_input"),
                )
                Spacer(Modifier.height(4.dp))
            }
        }

        when (documentsState) {
            is UiState.Loading -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    }
                }
            }
            is UiState.Error -> {
                item {
                    CampusEmptyState(
                        title = "Couldn't load catalog",
                        subtitle = documentsState.message,
                    )
                }
            }
            is UiState.Success -> {
                val q = query.trim().lowercase()
                val matches = if (q.isEmpty()) {
                    documentsState.data
                } else {
                    documentsState.data.filter {
                        it.title.lowercase().contains(q) ||
                            it.description.lowercase().contains(q) ||
                            it.subjectName.lowercase().contains(q) ||
                            it.fileName.lowercase().contains(q)
                    }
                }

                if (matches.isEmpty()) {
                    item {
                        CampusEmptyState(
                            title = if (q.isEmpty()) "Library is empty" else "No matching materials",
                            subtitle = if (q.isEmpty()) {
                                "Uploaded study documents from every subject will appear here."
                            } else {
                                "Try searching by subject name or a different keyword."
                            },
                            action = if (q.isNotEmpty()) {
                                {
                                    Button(
                                        onClick = { onQueryChange("") },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Clear search")
                                    }
                                }
                            } else null,
                        )
                    }
                } else {
                    items(matches, key = { it.id }) { doc ->
                        DocumentListItem(
                            document = doc,
                            accentColor = subjectColorMap[doc.subjectId] ?: CobaltPrimary,
                            isAdmin = isAdmin,
                            showSubjectLabel = true,
                            onOpen = { onOpenDocument(doc) },
                            onEdit = { onEditDocument(doc) },
                            onCopy = { onCopyDocument(doc) },
                            onCut = { onCutDocument(doc) },
                            onMoveTo = { onRequestMove(doc) },
                            onToggleVisibility = { onToggleVisibility(doc) },
                            onDelete = { onDeleteDocument(doc) },
                        )
                    }
                }
            }
        }
    }
    }
}
