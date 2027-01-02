package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileClipboardAction
import com.example.data.FileClipboardItem
import com.example.data.StudyDocument
import com.example.data.StudyFolder
import com.example.data.StudySubject
import com.example.ui.components.CampusEmptyState
import com.example.ui.components.DocumentListItem
import com.example.ui.components.FolderCard
import com.example.ui.components.subjectIconFor
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CoralSecondary
import com.example.ui.theme.SubjectVisuals
import com.example.ui.theme.subjectVisualFor

@Composable
fun SubjectDocumentsScreen(
    subject: StudySubject,
    documents: List<StudyDocument>,
    isAdmin: Boolean,
    onBack: () -> Unit,
    onOpenDocument: (StudyDocument) -> Unit,
    onUploadToSubject: (StudySubject, StudyFolder?) -> Unit,
    onEditDocument: (StudyDocument) -> Unit,
    onToggleVisibility: (StudyDocument) -> Unit,
    onDeleteDocument: (StudyDocument) -> Unit,
    modifier: Modifier = Modifier,
    folders: List<StudyFolder> = emptyList(),
    onCreateFolder: (subjectId: String, name: String, colorKey: String) -> Unit = { _, _, _ -> },
    clipboardItem: FileClipboardItem? = null,
    organizingLabel: String? = null,
    allSubjects: List<StudySubject> = emptyList(),
    allFolders: List<StudyFolder> = emptyList(),
    onCopyDocument: (StudyDocument) -> Unit = {},
    onCutDocument: (StudyDocument) -> Unit = {},
    onPasteClipboard: (StudySubject, StudyFolder?) -> Unit = { _, _ -> },
    onClearClipboard: () -> Unit = {},
    onMoveDocument: (StudyDocument, StudySubject, StudyFolder?) -> Unit = { _, _, _ -> },
) {
    var selectedFolder by remember(subject.id) { mutableStateOf<StudyFolder?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderColor by remember(subject.id) { mutableStateOf(subject.colorKey) }
    var docPendingMove by remember { mutableStateOf<StudyDocument?>(null) }

    val handleBack = {
        if (selectedFolder != null) {
            selectedFolder = null
        } else {
            onBack()
        }
    }
    BackHandler(onBack = handleBack)

    val activeFolder = selectedFolder
    val activeColorKey = activeFolder?.colorKey ?: subject.colorKey
    val visual = subjectVisualFor(activeColorKey)
    val subjectIcon = remember(subject.id, subject.name) { subjectIconFor(subject) }

    val subjectFolders = remember(folders, subject.id) {
        folders.filter { it.subjectId == subject.id }
    }
    val docCountsByFolder = remember(documents) {
        documents.filter { it.folderId.isNotBlank() }.groupingBy { it.folderId }.eachCount()
    }

    val q = searchQuery.trim().lowercase()
    val visibleFolders = remember(subjectFolders, activeFolder, q) {
        if (activeFolder != null) emptyList()
        else if (q.isEmpty()) subjectFolders
        else subjectFolders.filter { it.name.lowercase().contains(q) }
    }

    val visibleDocs = remember(documents, activeFolder, q) {
        val scoped = if (activeFolder != null) {
            documents.filter { it.folderId == activeFolder.id }
        } else if (q.isNotEmpty()) {
            documents
        } else {
            documents.filter { it.folderId.isBlank() }
        }

        if (q.isEmpty()) scoped
        else scoped.filter {
            it.title.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.fileName.lowercase().contains(q) ||
                it.folderName.lowercase().contains(q)
        }
    }

    val headerCount = if (activeFolder != null) {
        docCountsByFolder[activeFolder.id] ?: 0
    } else {
        documents.size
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
                            onClick = handleBack,
                            modifier = Modifier.testTag("subject_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (activeFolder != null) "Back to ${subject.name}" else "Back to subjects",
                                tint = Color.White,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.22f),
                        ) {
                            Text(
                                text = if (headerCount == 1) "1 material" else "$headerCount materials",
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
                                imageVector = if (activeFolder != null) Icons.Rounded.Folder else subjectIcon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(if (compactHeight) 24.dp else 30.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeFolder?.name ?: subject.name,
                                style = if (compactHeight) {
                                    MaterialTheme.typography.headlineMedium
                                } else {
                                    MaterialTheme.typography.headlineLarge
                                },
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subtitle = if (activeFolder != null) {
                                "Folder inside ${subject.name}"
                            } else {
                                subject.description
                            }
                            if (subtitle.isNotBlank() && !compactHeight) {
                                Text(
                                    text = subtitle,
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

            if (isAdmin && !organizingLabel.isNullOrBlank()) {
                Surface(
                    color = CobaltContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drive_sync_banner"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = CobaltPrimary,
                        )
                        Text(
                            text = organizingLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = CobaltPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (isAdmin && clipboardItem != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clipboard_bar"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (clipboardItem.action == FileClipboardAction.COPY) {
                                Icons.Rounded.ContentCopy
                            } else {
                                Icons.Rounded.ContentCut
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (clipboardItem.action == FileClipboardAction.COPY) "Ready to copy" else "Ready to move",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                            )
                            Text(
                                text = clipboardItem.document.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = { onPasteClipboard(subject, activeFolder) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            enabled = organizingLabel.isNullOrBlank(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("clipboard_paste_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.size(4.dp))
                            Text("Paste", maxLines = 1, softWrap = false)
                        }
                        IconButton(
                            onClick = onClearClipboard,
                            modifier = Modifier.testTag("clipboard_cancel_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel clipboard",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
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
                                text = "Search in ${activeFolder?.name ?: subject.name}…",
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

                if (activeFolder == null && (visibleFolders.isNotEmpty() || (isAdmin && q.isEmpty()))) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Folders",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            if (isAdmin) {
                                Surface(
                                    onClick = {
                                        newFolderName = ""
                                        newFolderColor = subject.colorKey
                                        showCreateFolderDialog = true
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = CobaltContainer,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("create_folder_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CreateNewFolder,
                                            contentDescription = null,
                                            tint = CobaltPrimary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "New folder",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CobaltPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(visibleFolders, key = { "folder_${it.id}" }) { folder ->
                        FolderCard(
                            folder = folder,
                            documentCount = docCountsByFolder[folder.id] ?: 0,
                            onClick = { selectedFolder = folder },
                        )
                    }
                }

                if (visibleDocs.isNotEmpty() && visibleFolders.isNotEmpty() && activeFolder == null) {
                    item {
                        Text(
                            text = "Files in ${subject.name}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }

                if (visibleDocs.isEmpty() && visibleFolders.isEmpty()) {
                    item {
                        CampusEmptyState(
                            title = if (q.isEmpty()) "No materials yet" else "No matches found",
                            subtitle = if (q.isEmpty()) {
                                if (isAdmin) {
                                    "Tap Upload below to add study files for ${activeFolder?.name ?: subject.name} to your Google Drive."
                                } else {
                                    "Your instructor hasn't uploaded materials for ${activeFolder?.name ?: subject.name} yet."
                                }
                            } else {
                                "Try a different keyword to find your document."
                            },
                            action = if (isAdmin && q.isEmpty()) {
                                {
                                    Button(
                                        onClick = { onUploadToSubject(subject, activeFolder) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("empty_subject_upload_button"),
                                    ) {
                                        Text(
                                            text = "Upload to ${activeFolder?.name ?: subject.name}",
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else if (q.isNotEmpty()) {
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
                    items(visibleDocs, key = { it.id }) { doc ->
                        DocumentListItem(
                            document = doc,
                            accentColor = visual.start,
                            isAdmin = isAdmin,
                            onOpen = { onOpenDocument(doc) },
                            onEdit = { onEditDocument(doc) },
                            onCopy = { onCopyDocument(doc) },
                            onCut = { onCutDocument(doc) },
                            onMoveTo = { docPendingMove = doc },
                            onToggleVisibility = { onToggleVisibility(doc) },
                            onDelete = { onDeleteDocument(doc) },
                        )
                    }
                }
            }
        }

        if (isAdmin) {
            ExtendedFloatingActionButton(
                onClick = { onUploadToSubject(subject, activeFolder) },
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

    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CreateNewFolder,
                    contentDescription = null,
                    tint = CobaltPrimary,
                )
            },
            title = { Text("New folder card") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Create a separate folder card inside ${subject.name} to organize notes or units.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it.take(60) },
                        label = { Text("Folder name") },
                        placeholder = { Text("e.g., Unit 1, OOP, Practice Sets") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_folder_name_input"),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SubjectVisuals.forEach { swatch ->
                            val selected = swatch.key == newFolderColor
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { newFolderColor = swatch.key },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(swatch.start)
                                        .then(
                                            if (selected) Modifier.border(3.dp, Color.White, CircleShape)
                                            else Modifier
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected color",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newFolderName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateFolder(subject.id, trimmed, newFolderColor)
                            showCreateFolderDialog = false
                        }
                    },
                    enabled = newFolderName.trim().isNotEmpty(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dialog_create_folder_confirm"),
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCreateFolderDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
    val movingDoc = docPendingMove
    if (movingDoc != null) {
        MoveDocumentDialog(
            document = movingDoc,
            subjects = allSubjects.ifEmpty { listOf(subject) },
            folders = allFolders.ifEmpty { folders },
            onDismiss = { docPendingMove = null },
            onConfirmMove = { destSubject, destFolder ->
                docPendingMove = null
                onMoveDocument(movingDoc, destSubject, destFolder)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveDocumentDialog(
    document: StudyDocument,
    subjects: List<StudySubject>,
    folders: List<StudyFolder>,
    onDismiss: () -> Unit,
    onConfirmMove: (StudySubject, StudyFolder?) -> Unit,
) {
    val initialSubject = remember(document.subjectId, subjects) {
        subjects.firstOrNull { it.id == document.subjectId } ?: subjects.firstOrNull()
    }
    var selectedSubject by remember(document.id) { mutableStateOf(initialSubject) }
    var selectedFolder by remember(document.id) {
        mutableStateOf(
            if (document.folderId.isNotBlank()) folders.firstOrNull { it.id == document.folderId } else null
        )
    }
    var subjectMenuExpanded by remember { mutableStateOf(false) }
    var folderMenuExpanded by remember { mutableStateOf(false) }

    val availableFolders = remember(folders, selectedSubject?.id) {
        val sid = selectedSubject?.id.orEmpty()
        folders.filter { it.subjectId == sid }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DriveFileMove,
                contentDescription = null,
                tint = CobaltPrimary,
            )
        },
        title = { Text("Move document") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Move \"${document.title}\" to any subject or folder card. Google Drive stays synced automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                ExposedDropdownMenuBox(
                    expanded = subjectMenuExpanded,
                    onExpandedChange = { subjectMenuExpanded = it },
                ) {
                    OutlinedTextField(
                        value = selectedSubject?.name.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Destination subject") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectMenuExpanded)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .testTag("move_subject_dropdown"),
                    )
                    ExposedDropdownMenu(
                        expanded = subjectMenuExpanded,
                        onDismissRequest = { subjectMenuExpanded = false },
                    ) {
                        subjects.forEach { subj ->
                            DropdownMenuItem(
                                text = { Text(subj.name) },
                                onClick = {
                                    selectedSubject = subj
                                    if (selectedFolder?.subjectId != subj.id) {
                                        selectedFolder = null
                                    }
                                    subjectMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = folderMenuExpanded,
                    onExpandedChange = { folderMenuExpanded = it },
                ) {
                    OutlinedTextField(
                        value = selectedFolder?.name ?: "Top level (No folder card)",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Destination folder") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = folderMenuExpanded)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .testTag("move_folder_dropdown"),
                    )
                    ExposedDropdownMenu(
                        expanded = folderMenuExpanded,
                        onDismissRequest = { folderMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Top level (No folder card)") },
                            onClick = {
                                selectedFolder = null
                                folderMenuExpanded = false
                            },
                        )
                        availableFolders.forEach { folder ->
                            DropdownMenuItem(
                                text = { Text(folder.name) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(subjectVisualFor(folder.colorKey).start)
                                    )
                                },
                                onClick = {
                                    selectedFolder = folder
                                    folderMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dest = selectedSubject ?: return@Button
                    onConfirmMove(dest, selectedFolder)
                },
                enabled = selectedSubject != null,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_move_document_button"),
            ) {
                Text("Move here")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}
