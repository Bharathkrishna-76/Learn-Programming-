package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.auth.extractDriveTokenFromIntent
import com.example.auth.requestDriveAuthorization
import com.example.data.StudyFolder
import com.example.data.StudySubject
import com.example.ui.components.formatFileSize
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CoralSecondary
import com.example.ui.theme.SubjectVisuals
import com.example.ui.theme.subjectVisualFor
import com.example.viewmodel.UploadInputMode
import com.example.viewmodel.UploadUiState
import com.example.viewmodel.UploadViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadScreen(
    uiState: UploadUiState,
    viewModel: UploadViewModel,
    availableSubjects: List<StudySubject>,
    onDriveAuthorized: () -> Unit,
    onBack: () -> Unit,
    onCompleted: (String) -> Unit,
    modifier: Modifier = Modifier,
    availableFolders: List<StudyFolder> = emptyList(),
) {
    BackHandler(enabled = !uiState.uploading, onBack = onBack)

    val context = LocalContext.current
    var subjectMenuExpanded by remember { mutableStateOf(false) }
    var folderMenuExpanded by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val isEditing = uiState.editingDoc != null

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onFilesPicked(context, uris)
        }
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            extractDriveTokenFromIntent(context, result.data)
                .onSuccess { token ->
                    onDriveAuthorized()
                    if (isEditing) {
                        viewModel.saveMetadataEdit(token)
                    } else {
                        viewModel.uploadToDriveAndPublish(context, token)
                    }
                }
                .onFailure { e ->
                    if (isEditing) {
                        viewModel.saveMetadataEdit(null)
                    } else {
                        localError = e.localizedMessage ?: "Google Drive access was denied."
                    }
                }
        } else {
            if (isEditing) {
                viewModel.saveMetadataEdit(null)
            } else {
                localError = "Google Drive permission is needed to save your upload."
            }
        }
    }

    LaunchedEffect(uiState.completedSuccess) {
        if (uiState.completedSuccess) {
            val msg = uiState.completedSummary.ifBlank {
                if (uiState.editingDoc != null) {
                    "Updated \"${uiState.title.trim()}\""
                } else {
                    "Uploaded \"${uiState.title.trim()}\" to Google Drive"
                }
            }
            onCompleted(msg)
        }
    }

    val fontScale = LocalDensity.current.fontScale

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = !uiState.uploading,
                    modifier = Modifier.testTag("upload_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEditing) "Edit material" else "Upload material",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    if (!isEditing) {
                        Text(
                            text = "Saves directly to your Google Drive",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!isEditing) {
                    // Input mode: Any File OR Write Quick Note (NO manual PDF/Code/Notes tag!)
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val compactSegments = maxWidth < 340.dp || fontScale >= 1.35f
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = uiState.inputMode == UploadInputMode.FILE,
                                onClick = { viewModel.setInputMode(UploadInputMode.FILE) },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                enabled = !uiState.uploading,
                                icon = {},
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("mode_file_button"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                ) {
                                    if (!compactSegments) {
                                        Icon(
                                            imageVector = Icons.Rounded.AttachFile,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Text(
                                        text = "Choose File",
                                        maxLines = 1,
                                        softWrap = false,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            SegmentedButton(
                                selected = uiState.inputMode == UploadInputMode.QUICK_NOTE,
                                onClick = { viewModel.setInputMode(UploadInputMode.QUICK_NOTE) },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                enabled = !uiState.uploading,
                                icon = {},
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("mode_note_button"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                ) {
                                    if (!compactSegments) {
                                        Icon(
                                            imageVector = Icons.Rounded.EditNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Text(
                                        text = "Write Note",
                                        maxLines = 1,
                                        softWrap = false,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.inputMode == UploadInputMode.FILE) {
                        val pickedCount = uiState.selectedFiles.size
                        Surface(
                            onClick = {
                                if (!uiState.uploading) {
                                    filePickerLauncher.launch(arrayOf("*/*"))
                                }
                            },
                            shape = RoundedCornerShape(22.dp),
                            color = if (pickedCount > 0) CobaltContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = 1.5.dp,
                                color = if (pickedCount > 0) CobaltPrimary else MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_file_surface"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(CobaltPrimary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudUpload,
                                        contentDescription = null,
                                        tint = CobaltPrimary,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                                if (pickedCount == 0) {
                                    Text(
                                        text = "Tap to choose one or multiple files",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = "Up to 50 MB each · Auto-syncs to Google Drive folders",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                } else {
                                    Text(
                                        text = if (pickedCount == 1) {
                                            uiState.selectedFiles.first().originalFileName
                                        } else {
                                            "$pickedCount files selected"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (pickedCount == 1) {
                                            "${formatFileSize(uiState.selectedFiles.first().sizeBytes)} · Tap to add more"
                                        } else {
                                            val totalSize = uiState.selectedFiles.sumOf { it.sizeBytes }
                                            "${formatFileSize(totalSize)} total · Tap to add more"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CobaltPrimary,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }

                        if (uiState.selectedFiles.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                uiState.selectedFiles.forEachIndexed { index, fileItem ->
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("queued_file_card_$index"),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(CobaltContainer),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Description,
                                                        contentDescription = null,
                                                        tint = CobaltPrimary,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = fileItem.originalFileName,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = formatFileSize(fileItem.sizeBytes),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { viewModel.removeSelectedFile(fileItem.uri) },
                                                    enabled = !uiState.uploading,
                                                    modifier = Modifier.testTag("remove_queued_file_$index"),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "Remove ${fileItem.originalFileName}",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                FilterChip(
                                                    selected = fileItem.useDefaultName,
                                                    onClick = { viewModel.toggleFileUseDefaultName(fileItem.uri, true) },
                                                    enabled = !uiState.uploading,
                                                    label = {
                                                        Text(
                                                            text = "Default name",
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("file_default_name_chip_$index"),
                                                )
                                                FilterChip(
                                                    selected = !fileItem.useDefaultName,
                                                    onClick = { viewModel.toggleFileUseDefaultName(fileItem.uri, false) },
                                                    enabled = !uiState.uploading,
                                                    label = {
                                                        Text(
                                                            text = "Rename",
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("file_rename_chip_$index"),
                                                )
                                            }

                                            if (!fileItem.useDefaultName) {
                                                OutlinedTextField(
                                                    value = fileItem.customTitle,
                                                    onValueChange = { viewModel.updateFileTitle(fileItem.uri, it) },
                                                    label = { Text("Custom file name") },
                                                    placeholder = { Text(fileItem.defaultTitle) },
                                                    enabled = !uiState.uploading,
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("file_rename_input_$index"),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = uiState.quickNoteBody,
                            onValueChange = viewModel::updateQuickNoteBody,
                            label = { Text("Note content") },
                            placeholder = { Text("Write study notes, snippets, or headings…") },
                            enabled = !uiState.uploading,
                            minLines = 6,
                            maxLines = 12,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_note_input"),
                        )
                    }
                }

                // Title (shown for single file, quick note, or edit mode; multi-file uses per-file Rename cards)
                val showSingleTitleField = isEditing ||
                    uiState.inputMode == UploadInputMode.QUICK_NOTE ||
                    uiState.selectedFiles.size <= 1
                if (showSingleTitleField) {
                    OutlinedTextField(
                        value = uiState.title,
                        onValueChange = viewModel::updateTitle,
                        label = { Text("Title") },
                        placeholder = { Text("e.g., Loops & Functions Guide") },
                        enabled = !uiState.uploading,
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_title_input"),
                    )
                }

                // Description (optional)
                OutlinedTextField(
                    value = uiState.description,
                    onValueChange = viewModel::updateDescription,
                    label = { Text("Description (optional)") },
                    placeholder = { Text("Short note about what students will learn") },
                    enabled = !uiState.uploading,
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_description_input"),
                )

                // Subject Card Selector (with quick Create New Subject!)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Subject",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            onClick = {
                                if (!uiState.uploading) {
                                    viewModel.setCreatingNewSubject(!uiState.creatingNewSubject)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = CobaltContainer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_new_subject_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = CobaltPrimary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = if (uiState.creatingNewSubject) "Pick existing" else "New subject",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CobaltPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (!uiState.creatingNewSubject) {
                        ExposedDropdownMenuBox(
                            expanded = subjectMenuExpanded,
                            onExpandedChange = { if (!uiState.uploading) subjectMenuExpanded = it },
                        ) {
                            OutlinedTextField(
                                value = uiState.selectedSubject.name,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectMenuExpanded)
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(subjectVisualFor(uiState.selectedSubject.colorKey).start)
                                    )
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("subject_dropdown"),
                            )
                            ExposedDropdownMenu(
                                expanded = subjectMenuExpanded,
                                onDismissRequest = { subjectMenuExpanded = false },
                            ) {
                                availableSubjects.forEach { subject ->
                                    DropdownMenuItem(
                                        text = { Text(subject.name) },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(subjectVisualFor(subject.colorKey).start)
                                            )
                                        },
                                        onClick = {
                                            viewModel.selectSubject(subject)
                                            subjectMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = uiState.newSubjectName,
                            onValueChange = viewModel::updateNewSubjectName,
                            label = { Text("New subject name") },
                            placeholder = { Text("e.g., React, Machine Learning, C++") },
                            enabled = !uiState.uploading,
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_subject_name_input"),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SubjectVisuals.forEach { visual ->
                                val selected = visual.key == uiState.newSubjectColorKey
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !uiState.uploading) {
                                            viewModel.updateNewSubjectColor(visual.key)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(visual.start)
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
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Separate Folder Card Selector / Creator inside the chosen Subject (e.g., Python)
                val subjectFolders = remember(availableFolders, uiState.selectedSubject.id, uiState.creatingNewSubject) {
                    if (uiState.creatingNewSubject) emptyList()
                    else availableFolders.filter { it.subjectId == uiState.selectedSubject.id }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Folder Card (Optional)",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            onClick = {
                                if (!uiState.uploading) {
                                    viewModel.setCreatingNewFolder(!uiState.creatingNewFolder)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = CobaltContainer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_new_folder_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CreateNewFolder,
                                    contentDescription = null,
                                    tint = CobaltPrimary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = if (uiState.creatingNewFolder) "Pick existing" else "New folder",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CobaltPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (!uiState.creatingNewFolder) {
                        ExposedDropdownMenuBox(
                            expanded = folderMenuExpanded,
                            onExpandedChange = { if (!uiState.uploading) folderMenuExpanded = it },
                        ) {
                            val selectedFolderLabel = uiState.selectedFolder?.name ?: "Top level (No folder card)"
                            OutlinedTextField(
                                value = selectedFolderLabel,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = folderMenuExpanded)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = if (uiState.selectedFolder != null) {
                                            subjectVisualFor(uiState.selectedFolder.colorKey).start
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("folder_dropdown"),
                            )
                            ExposedDropdownMenu(
                                expanded = folderMenuExpanded,
                                onDismissRequest = { folderMenuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Top level (No folder card)") },
                                    onClick = {
                                        viewModel.selectFolder(null)
                                        folderMenuExpanded = false
                                    },
                                )
                                subjectFolders.forEach { folder ->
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
                                            viewModel.selectFolder(folder)
                                            folderMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = uiState.newFolderName,
                            onValueChange = viewModel::updateNewFolderName,
                            label = { Text("New folder card name") },
                            placeholder = { Text("e.g., Unit 1 Basics, OOP, Practice Labs") },
                            enabled = !uiState.uploading,
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_folder_name_input"),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SubjectVisuals.forEach { visual ->
                                val selected = visual.key == uiState.newFolderColorKey
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !uiState.uploading) {
                                            viewModel.updateNewFolderColor(visual.key)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(visual.start)
                                            .then(
                                                if (selected) Modifier.border(3.dp, Color.White, CircleShape)
                                                else Modifier
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected folder color",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Published / Draft toggle
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Visible to students",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = if (uiState.published) {
                                    "Published immediately in the subject card"
                                } else {
                                    "Saved as a private draft for you"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = uiState.published,
                            onCheckedChange = viewModel::setPublished,
                            enabled = !uiState.uploading,
                            modifier = Modifier.testTag("publish_visibility_switch"),
                        )
                    }
                }

                // Progress indicator during upload
                if (uiState.uploading) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = CobaltContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = uiState.progressStep.ifBlank { "Uploading…" },
                                style = MaterialTheme.typography.titleSmall,
                                color = CobaltPrimary,
                            )
                            LinearProgressIndicator(
                                progress = { uiState.progressFraction.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = CobaltPrimary,
                                trackColor = Color.White,
                            )
                        }
                    }
                }

                val displayError = localError ?: uiState.errorMessage
                if (displayError != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                val fileUploadCount = uiState.selectedFiles.size
                Button(
                    onClick = {
                        localError = null
                        viewModel.clearError()
                        val validation = viewModel.validateBeforeUpload()
                        if (validation != null) {
                            localError = validation
                        } else if (isEditing) {
                            val needsDriveSync = uiState.editingDoc?.driveFileId?.isNotBlank() == true
                            if (needsDriveSync) {
                                requestDriveAuthorization(
                                    context = context,
                                    onTokenReady = { token ->
                                        onDriveAuthorized()
                                        viewModel.saveMetadataEdit(token)
                                    },
                                    onResolutionNeeded = { intentSender ->
                                        driveAuthLauncher.launch(intentSender)
                                    },
                                    onError = {
                                        viewModel.saveMetadataEdit(null)
                                    },
                                )
                            } else {
                                viewModel.saveMetadataEdit(null)
                            }
                        } else {
                            requestDriveAuthorization(
                                context = context,
                                onTokenReady = { token ->
                                    onDriveAuthorized()
                                    viewModel.uploadToDriveAndPublish(context, token)
                                },
                                onResolutionNeeded = { intentSender ->
                                    driveAuthLauncher.launch(intentSender)
                                },
                                onError = { msg ->
                                    localError = msg
                                },
                            )
                        }
                    },
                    enabled = !uiState.uploading,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CoralSecondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("submit_upload_button"),
                ) {
                    Text(
                        text = when {
                            uiState.uploading -> "Syncing…"
                            isEditing -> "Save changes"
                            uiState.inputMode == UploadInputMode.FILE && fileUploadCount > 1 ->
                                "Upload $fileUploadCount files to Google Drive"
                            else -> "Upload to Google Drive"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
