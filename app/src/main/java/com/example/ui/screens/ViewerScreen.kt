package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.StudyDocument
import com.example.ui.components.formatFileSize
import com.example.ui.components.formatShortDate
import com.example.ui.components.highlightCodeLine
import com.example.ui.components.parseInlineMarkdown
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CodeDarkBg
import com.example.ui.theme.CodeDarkLineNum
import com.example.ui.theme.CodeDarkSurface
import com.example.ui.theme.CodeLightBg
import com.example.ui.theme.CodeLightLineNum
import com.example.ui.theme.CodeLightSurface
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnCobaltContainer
import com.example.viewmodel.ViewerContentState
import com.example.viewmodel.ViewerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ViewerScreen(
    document: StudyDocument,
    viewerState: ViewerContentState,
    viewModel: ViewerViewModel,
    onBack: () -> Unit,
    isAdmin: Boolean = false,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var showInfoSheet by remember { mutableStateOf(false) }

    LaunchedEffect(document.id, document.driveFileId) {
        viewModel.loadDocument(context, document, forceRefresh = false)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Viewer Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("viewer_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = document.subjectName.ifBlank { document.fileName },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = { viewModel.loadDocument(context, document, forceRefresh = true) },
                    modifier = Modifier.testTag("viewer_refresh_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reload document",
                    )
                }

                IconButton(
                    onClick = { showInfoSheet = true },
                    modifier = Modifier.testTag("viewer_info_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "Document details",
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
        ) {
            when (viewerState) {
                is ViewerContentState.Loading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(36.dp))
                        Text(
                            text = "Opening document…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is ViewerContentState.PdfReady -> {
                    PdfViewerContent(file = viewerState.file)
                }
                is ViewerContentState.CodeReady -> {
                    CodeViewerContent(
                        content = viewerState.content,
                        language = viewerState.language,
                        fileName = document.fileName,
                        allowCopy = isAdmin,
                    )
                }
                is ViewerContentState.NotesReady -> {
                    NotesViewerContent(
                        content = viewerState.content,
                        allowCopy = isAdmin,
                    )
                }
                is ViewerContentState.ExternalReady -> {
                    ExternalFallbackContent(
                        document = document,
                        cachedFile = viewerState.file,
                        reason = viewerState.reason,
                        isAdmin = isAdmin,
                    )
                }
                is ViewerContentState.Error -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .verticalScroll(rememberScrollState())
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Couldn't open inline",
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = viewerState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { viewModel.loadDocument(context, document, forceRefresh = true) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("viewer_retry_button"),
                            ) {
                                Text(stringResource(R.string.retry))
                            }
                            if (isAdmin) {
                                Button(
                                    onClick = { openInExternalBrowser(context, document.driveWebViewLink) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.open_in_drive))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInfoSheet) {
        ModalBottomSheet(onDismissRequest = { showInfoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.headlineMedium,
                )
                if (document.description.isNotBlank()) {
                    Text(
                        text = document.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DetailRow("Subject", document.subjectName)
                DetailRow("File name", document.fileName)
                if (document.sizeBytes > 0L) DetailRow("Size", formatFileSize(document.sizeBytes))
                if (document.uploaderName.isNotBlank()) DetailRow("Uploaded by", document.uploaderName)
                if (document.createdAt != null) DetailRow("Added", formatShortDate(document.createdAt.toDate()))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CobaltContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = CobaltPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Protected Reader · Screenshots & downloads disabled",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = OnCobaltContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (isAdmin) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { shareDriveLink(context, document) },
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(min = 128.dp)
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.share_file),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = { openInExternalBrowser(context, document.driveWebViewLink) },
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(min = 128.dp)
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Drive",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PdfViewerContent(file: File) {
    val rendererHolder = remember(file) {
        try {
            val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(fd)
            fd to renderer
        } catch (_: Exception) {
            null
        }
    }

    DisposableEffect(rendererHolder) {
        onDispose {
            try {
                rendererHolder?.second?.close()
                rendererHolder?.first?.close()
            } catch (_: Exception) {
            }
        }
    }

    if (rendererHolder == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Could not render this PDF file.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return
    }

    val renderer = rendererHolder.second
    val pageCount = renderer.pageCount
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var containerWidthPx by remember { mutableFloatStateOf(0f) }
    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    val currentPage by remember {
        derivedStateOf { (listState.firstVisibleItemIndex + 1).coerceIn(1, pageCount.coerceAtLeast(1)) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFE5E9F2))
            .onSizeChanged { size ->
                containerWidthPx = size.width.toFloat()
                containerHeightPx = size.height.toFloat()
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 3f)
                    scale = newScale
                    if (newScale <= 1.01f) {
                        scale = 1f
                        offsetX = 0f
                        offsetY = 0f
                    } else {
                        val maxX = ((newScale - 1f) * containerWidthPx / 2f).coerceAtLeast(0f)
                        val maxY = ((newScale - 1f) * containerHeightPx / 2f).coerceAtLeast(0f)
                        offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                        offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
                    }
                }
            },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offsetX,
                    translationY = offsetY,
                ),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(pageCount) { index ->
                PdfPageCard(renderer = renderer, pageIndex = index)
            }
        }

        if (scale > 1.05f) {
            Surface(
                onClick = {
                    scale = 1f
                    offsetX = 0f
                    offsetY = 0f
                },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .heightIn(min = 48.dp)
                    .testTag("pdf_reset_zoom_button"),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${(scale * 100).roundToInt()}% · Reset",
                        style = MaterialTheme.typography.labelMedium,
                        color = CobaltPrimary,
                    )
                }
            }
        }

        if (pageCount > 0) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 360.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "$currentPage / $pageCount",
                        style = MaterialTheme.typography.labelLarge,
                        color = CobaltPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    if (pageCount > 1) {
                        Slider(
                            value = currentPage.toFloat(),
                            onValueChange = { value ->
                                val target = (value.roundToInt() - 1).coerceIn(0, pageCount - 1)
                                scope.launch { listState.scrollToItem(target) }
                            },
                            valueRange = 1f..pageCount.toFloat(),
                            modifier = Modifier
                                .widthIn(min = 90.dp, max = 160.dp)
                                .weight(1f, fill = false),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(
    renderer: PdfRenderer,
    pageIndex: Int,
) {
    var bitmap by remember(renderer, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var aspect by remember(renderer, pageIndex) { mutableFloatStateOf(0.75f) }

    LaunchedEffect(renderer, pageIndex) {
        withContext(Dispatchers.IO) {
            try {
                synchronized(renderer) {
                    val page = renderer.openPage(pageIndex)
                    val targetWidth = 1080
                    val targetHeight = (page.height.toFloat() / page.width.toFloat() * targetWidth).toInt().coerceAtLeast(1)
                    aspect = page.width.toFloat() / page.height.toFloat()
                    val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    bitmap = bmp
                }
            } catch (_: Exception) {
                // Ignore if renderer was closed during navigation/recomposition
            }
        }
    }

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect),
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = "PDF page ${pageIndex + 1}",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun CodeViewerContent(
    content: String,
    language: String,
    fileName: String,
    allowCopy: Boolean,
) {
    val context = LocalContext.current
    var darkMode by remember { mutableStateOf(true) }
    var softWrap by remember { mutableStateOf(false) }

    val lines = remember(content) { content.replace("\r\n", "\n").split('\n') }
    val bgColor = if (darkMode) CodeDarkBg else CodeLightBg
    val barColor = if (darkMode) CodeDarkSurface else CodeLightSurface
    val lineNumColor = if (darkMode) CodeDarkLineNum else CodeLightLineNum
    val iconTint = if (darkMode) Color(0xFFE2E8F0) else Color(0xFF0F172A)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(barColor)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${lines.size} lines",
                style = MaterialTheme.typography.labelMedium,
                color = iconTint.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { softWrap = !softWrap },
                    modifier = Modifier.testTag("code_wrap_toggle"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.WrapText,
                        contentDescription = "Toggle word wrap",
                        tint = if (softWrap) CobaltPrimary else iconTint,
                    )
                }
                IconButton(
                    onClick = { darkMode = !darkMode },
                    modifier = Modifier.testTag("code_theme_toggle"),
                ) {
                    Icon(
                        imageVector = if (darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = "Toggle reader theme",
                        tint = iconTint,
                    )
                }
                if (allowCopy) {
                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText(fileName, content))
                            Toast.makeText(context, R.string.copied_code, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("code_copy_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.copy_code),
                            tint = iconTint,
                        )
                    }
                }
            }
        }

        val horizontalScroll = rememberScrollState()
        val listContent: @Composable () -> Unit = {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 12.dp, horizontal = 10.dp),
            ) {
                itemsIndexed(lines) { idx, rawLine ->
                    val highlighted = remember(rawLine, language, darkMode) {
                        highlightCodeLine(rawLine, language, darkMode)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!softWrap) Modifier.horizontalScroll(horizontalScroll) else Modifier)
                            .padding(vertical = 1.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = (idx + 1).toString().padStart(3, ' '),
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            color = lineNumColor,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                        Text(
                            text = highlighted,
                            fontFamily = MonoFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            softWrap = softWrap,
                        )
                    }
                }
            }
        }
        if (allowCopy) {
            SelectionContainer(modifier = Modifier.fillMaxSize()) {
                listContent()
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                listContent()
            }
        }
    }
}

@Composable
private fun NotesViewerContent(
    content: String,
    allowCopy: Boolean,
) {
    var fontSizeSp by remember { mutableIntStateOf(16) }
    val lines = remember(content) { content.replace("\r\n", "\n").split('\n') }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Reading view",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row {
                IconButton(onClick = { fontSizeSp = (fontSizeSp - 2).coerceAtLeast(12) }) {
                    Icon(Icons.Rounded.TextDecrease, contentDescription = "Decrease font size")
                }
                IconButton(onClick = { fontSizeSp = (fontSizeSp + 2).coerceAtMost(26) }) {
                    Icon(Icons.Rounded.TextIncrease, contentDescription = "Increase font size")
                }
            }
        }

        val notesBody: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                var inCodeFence = false
                val codeBuffer = StringBuilder()

                lines.forEach { line ->
                    if (line.trim().startsWith("```")) {
                        if (inCodeFence) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CodeDarkBg,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = codeBuffer.toString().trimEnd('\n'),
                                    fontFamily = MonoFontFamily,
                                    fontSize = (fontSizeSp - 2).coerceAtLeast(11).sp,
                                    color = Color(0xFFE2E8F0),
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(14.dp),
                                )
                            }
                            codeBuffer.clear()
                            inCodeFence = false
                        } else {
                            inCodeFence = true
                        }
                        return@forEach
                    }

                    if (inCodeFence) {
                        codeBuffer.append(line).append('\n')
                        return@forEach
                    }

                    when {
                        line.startsWith("# ") -> Text(
                            text = line.removePrefix("# ").trim(),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        line.startsWith("## ") -> Text(
                            text = line.removePrefix("## ").trim(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = CobaltPrimary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        line.startsWith("### ") -> Text(
                            text = line.removePrefix("### ").trim(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> {
                            val item = line.trimStart().drop(2)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "•",
                                    fontSize = fontSizeSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CobaltPrimary,
                                )
                                Text(
                                    text = parseInlineMarkdown(item, CobaltContainer, CobaltPrimary),
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.5f).sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        line.isBlank() -> Spacer(Modifier.height(4.dp))
                        else -> Text(
                            text = parseInlineMarkdown(line, CobaltContainer, CobaltPrimary),
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.55f).sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (inCodeFence && codeBuffer.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CodeDarkBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = codeBuffer.toString().trimEnd('\n'),
                            fontFamily = MonoFontFamily,
                            fontSize = (fontSizeSp - 2).coerceAtLeast(11).sp,
                            color = Color(0xFFE2E8F0),
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(14.dp),
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        if (allowCopy) {
            SelectionContainer(modifier = Modifier.fillMaxSize()) {
                notesBody()
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                notesBody()
            }
        }
    }
}

@Composable
private fun ExternalFallbackContent(
    document: StudyDocument,
    cachedFile: File?,
    reason: String,
    isAdmin: Boolean,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(CobaltContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isAdmin) Icons.Rounded.Description else Icons.Rounded.Lock,
                contentDescription = null,
                tint = CobaltPrimary,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = document.fileName,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (isAdmin) {
                reason
            } else {
                "External downloads and Google Drive links are disabled in strict in-app study mode."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (isAdmin) {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    if (cachedFile != null && cachedFile.exists()) {
                        openLocalCachedFile(context, cachedFile, document.mimeType)
                    } else {
                        openInExternalBrowser(context, document.driveWebViewLink)
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.open_in_drive))
            }
        }
    }
}

private fun openInExternalBrowser(context: Context, url: String) {
    if (url.isBlank()) return
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "No app available to open this link.", Toast.LENGTH_SHORT).show()
    }
}

private fun openLocalCachedFile(context: Context, file: File, mimeType: String) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "No viewer app found for this file.", Toast.LENGTH_SHORT).show()
    }
}

private fun shareDriveLink(context: Context, doc: StudyDocument) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, doc.title)
        putExtra(Intent.EXTRA_TEXT, "${doc.title}\n${doc.driveWebViewLink}")
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share study material"))
}
