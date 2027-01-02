package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppConfig
import com.example.data.StudyDocument
import com.example.data.StudySubject
import com.example.data.UiState
import com.example.ui.components.CampusEmptyState
import com.example.ui.components.DocumentListItem
import com.example.ui.components.MultiSelectActionBar
import com.example.ui.theme.CobaltContainer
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
    onCopyDocuments: ((List<StudyDocument>) -> Unit)? = null,
    onCutDocuments: ((List<StudyDocument>) -> Unit)? = null,
    onRequestMoveBulk: ((List<StudyDocument>) -> Unit)? = null,
    onSetVisibilityBulk: ((List<StudyDocument>, Boolean) -> Unit)? = null,
    onDeleteDocuments: ((List<StudyDocument>) -> Unit)? = null,
) {
    val subjectColorMap = remember(subjects) {
        subjects.associate { it.id to subjectVisualFor(it.colorKey).start }
    }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedDocIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedDocIds = emptySet()
    }

    val allMatches = remember(documentsState, query) {
        val docs = (documentsState as? UiState.Success)?.data.orEmpty()
        val q = query.trim().lowercase()
        if (q.isEmpty()) docs
        else docs.filter {
            it.title.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.subjectName.lowercase().contains(q) ||
                it.fileName.lowercase().contains(q)
        }
    }
    val selectedDocs = remember(allMatches, selectedDocIds) {
        allMatches.filter { it.id in selectedDocIds }
    }
    val anySelectedPublished = remember(selectedDocs) {
        selectedDocs.any { it.visibility == AppConfig.VISIBILITY_PUBLISHED }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = if (selectionMode) 156.dp else 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Search materials",
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        if (isAdmin && allMatches.isNotEmpty()) {
                            Surface(
                                onClick = {
                                    if (selectionMode) {
                                        selectionMode = false
                                        selectedDocIds = emptySet()
                                    } else {
                                        selectionMode = true
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                color = if (selectionMode) CobaltPrimary else CobaltContainer,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("search_toggle_multi_select_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = if (selectionMode) Icons.Rounded.Close else Icons.Rounded.Checklist,
                                        contentDescription = null,
                                        tint = if (selectionMode) Color.White else CobaltPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (selectionMode) "Done" else "Select",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selectionMode) Color.White else CobaltPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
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
                    if (allMatches.isEmpty()) {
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
                        items(allMatches, key = { it.id }) { doc ->
                            val isSelected = doc.id in selectedDocIds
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
                                selectionMode = selectionMode,
                                isSelected = isSelected,
                                onToggleSelect = {
                                    selectedDocIds = if (isSelected) selectedDocIds - doc.id else selectedDocIds + doc.id
                                },
                                onLongPress = {
                                    selectionMode = true
                                    selectedDocIds = selectedDocIds + doc.id
                                },
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isAdmin && selectionMode,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn() + scaleIn(initialScale = 0.92f),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            MultiSelectActionBar(
                selectedCount = selectedDocs.size,
                allSelected = allMatches.isNotEmpty() && selectedDocs.size == allMatches.size,
                anyPublished = anySelectedPublished,
                onSelectAllToggle = {
                    selectedDocIds = if (selectedDocs.size == allMatches.size) {
                        emptySet()
                    } else {
                        allMatches.map { it.id }.toSet()
                    }
                },
                onCopy = {
                    if (selectedDocs.isNotEmpty()) {
                        if (onCopyDocuments != null) onCopyDocuments(selectedDocs)
                        else onCopyDocument(selectedDocs.first())
                        selectionMode = false
                        selectedDocIds = emptySet()
                    }
                },
                onCut = {
                    if (selectedDocs.isNotEmpty()) {
                        if (onCutDocuments != null) onCutDocuments(selectedDocs)
                        else onCutDocument(selectedDocs.first())
                        selectionMode = false
                        selectedDocIds = emptySet()
                    }
                },
                onMove = {
                    if (selectedDocs.isNotEmpty()) {
                        if (onRequestMoveBulk != null) onRequestMoveBulk(selectedDocs)
                        else onRequestMove(selectedDocs.first())
                        selectionMode = false
                        selectedDocIds = emptySet()
                    }
                },
                onToggleVisibility = {
                    if (selectedDocs.isNotEmpty()) {
                        val publishTarget = !anySelectedPublished
                        if (onSetVisibilityBulk != null) {
                            onSetVisibilityBulk(selectedDocs, publishTarget)
                        } else {
                            selectedDocs.forEach { onToggleVisibility(it) }
                        }
                        selectionMode = false
                        selectedDocIds = emptySet()
                    }
                },
                onDelete = {
                    if (selectedDocs.isNotEmpty()) {
                        if (onDeleteDocuments != null) onDeleteDocuments(selectedDocs)
                        else selectedDocs.forEach { onDeleteDocument(it) }
                        selectionMode = false
                        selectedDocIds = emptySet()
                    }
                },
                onClose = {
                    selectionMode = false
                    selectedDocIds = emptySet()
                },
            )
        }
    }
}
