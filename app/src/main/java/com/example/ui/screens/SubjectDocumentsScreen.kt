package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudyDocument
import com.example.data.StudySubject
import com.example.ui.components.CampusEmptyState
import com.example.ui.components.DocumentListItem
import com.example.ui.components.subjectIconFor
import com.example.ui.theme.CoralSecondary
import com.example.ui.theme.subjectVisualFor

@Composable
fun SubjectDocumentsScreen(
    subject: StudySubject,
    documents: List<StudyDocument>,
    isAdmin: Boolean,
    onBack: () -> Unit,
    onOpenDocument: (StudyDocument) -> Unit,
    onUploadToSubject: (StudySubject) -> Unit,
    onEditDocument: (StudyDocument) -> Unit,
    onToggleVisibility: (StudyDocument) -> Unit,
    onDeleteDocument: (StudyDocument) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    var searchQuery by remember { mutableStateOf("") }
    val visual = subjectVisualFor(subject.colorKey)
    val icon = remember(subject.id, subject.name) { subjectIconFor(subject) }

    val filtered = remember(documents, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) documents
        else documents.filter {
            it.title.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.fileName.lowercase().contains(q)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        val compactHeight = maxHeight < 480.dp

        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
        ) {
            // Vibrant Subject Header Banner (only Top + Horizontal insets so bottom bar space isn't added to header)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(visual.start, visual.end),
                            start = Offset(0f, 0f),
                            end = Offset(900f, 400f),
                        )
                    )
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .padding(bottom = if (compactHeight) 10.dp else 18.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 40.dp, y = (-30).dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compactHeight) 6.dp else 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("subject_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to subjects",
                                tint = Color.White,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.22f),
                        ) {
                            Text(
                                text = if (documents.size == 1) "1 material" else "${documents.size} materials",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (compactHeight) 42.dp else 54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(if (compactHeight) 24.dp else 30.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = subject.name,
                                style = if (compactHeight) {
                                    MaterialTheme.typography.headlineMedium
                                } else {
                                    MaterialTheme.typography.headlineLarge
                                },
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subject.description.isNotBlank() && !compactHeight) {
                                Text(
                                    text = subject.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .imePadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = if (isAdmin) 104.dp else 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Search in ${subject.name}…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search documents",
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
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
                            focusedBorderColor = visual.start,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subject_search_input"),
                    )
                    Spacer(Modifier.height(6.dp))
                }

                if (filtered.isEmpty()) {
                    item {
                        CampusEmptyState(
                            title = if (searchQuery.isBlank()) "No materials yet" else "No matches found",
                            subtitle = if (searchQuery.isBlank()) {
                                if (isAdmin) {
                                    "Tap Upload below to add study files for ${subject.name} to your Google Drive."
                                } else {
                                    "Your instructor hasn't uploaded materials for ${subject.name} yet."
                                }
                            } else {
                                "Try a different keyword to find your document."
                            },
                            action = if (isAdmin && searchQuery.isBlank()) {
                                {
                                    Button(
                                        onClick = { onUploadToSubject(subject) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("empty_subject_upload_button"),
                                    ) {
                                        Text(
                                            text = "Upload to ${subject.name}",
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else if (searchQuery.isNotBlank()) {
                                {
                                    Button(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Clear search")
                                    }
                                }
                            } else null,
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { doc ->
                        DocumentListItem(
                            document = doc,
                            accentColor = visual.start,
                            isAdmin = isAdmin,
                            onOpen = { onOpenDocument(doc) },
                            onEdit = { onEditDocument(doc) },
                            onToggleVisibility = { onToggleVisibility(doc) },
                            onDelete = { onDeleteDocument(doc) },
                        )
                    }
                }
            }
        }

        if (isAdmin) {
            ExtendedFloatingActionButton(
                onClick = { onUploadToSubject(subject) },
                containerColor = CoralSecondary,
                contentColor = Color.White,
                shape = RoundedCornerShape(18.dp),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Upload to subject",
                    )
                },
                text = { Text("Upload", maxLines = 1) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .testTag("subject_upload_fab"),
            )
        }
    }
}
