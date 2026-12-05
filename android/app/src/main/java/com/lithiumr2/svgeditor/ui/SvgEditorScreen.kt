package com.lithiumr2.svgeditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.lithiumr2.svgeditor.editor.CanvasBackground
import com.lithiumr2.svgeditor.editor.EditorPreferences
import com.lithiumr2.svgeditor.editor.FoldRegion
import com.lithiumr2.svgeditor.editor.SvgLayerNode
import com.lithiumr2.svgeditor.editor.SvgMetrics
import com.lithiumr2.svgeditor.editor.SvgNativeBridge
import com.lithiumr2.svgeditor.editor.SvgTabDocument
import com.lithiumr2.svgeditor.editor.SvgTemplatePreset
import com.lithiumr2.svgeditor.editor.SvgTemplates
import com.lithiumr2.svgeditor.editor.SvgValidationResult
import com.lithiumr2.svgeditor.editor.SvgValidator
import com.lithiumr2.svgeditor.editor.ViewBoxBounds
import com.lithiumr2.svgeditor.editor.WorkspaceSvgFile
import com.lithiumr2.svgeditor.ui.components.EditorIcons
import com.lithiumr2.svgeditor.ui.components.EditorTabsBar
import com.lithiumr2.svgeditor.ui.components.LayersSheet
import com.lithiumr2.svgeditor.ui.components.NewTemplateDialog
import com.lithiumr2.svgeditor.ui.components.ProjectDrawerContent
import com.lithiumr2.svgeditor.ui.components.ShortcutKeyboardBar
import com.lithiumr2.svgeditor.ui.components.SvgCodeEditor
import com.lithiumr2.svgeditor.ui.components.SvgPreviewPane
import com.lithiumr2.svgeditor.ui.components.SvgShortcut
import com.lithiumr2.svgeditor.ui.components.TopToolbar
import com.lithiumr2.svgeditor.ui.theme.GrayPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SvgEditorScreen(
    isInitializing: Boolean,
    hasFolder: Boolean,
    folderName: String?,
    folderNotice: String?,
    workspaceFiles: List<WorkspaceSvgFile>,
    tabs: List<SvgTabDocument>,
    activeTab: SvgTabDocument?,
    preferences: EditorPreferences,
    isSaving: Boolean,
    saveErrorNotice: String?,
    onSelectFolder: () -> Unit,
    onRefreshFolder: () -> Unit,
    onCreateFileInFolder: (String?) -> Unit,
    onOpenWorkspaceFile: (WorkspaceSvgFile) -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onUpdateActiveTab: (SvgTabDocument) -> Unit,
    onApplyTemplate: (SvgTemplatePreset) -> Unit,
    onSaveActiveTab: () -> Unit,
    onFlushAutosave: () -> Unit,
    onRefreshOnResume: () -> Unit,
    onCopyWholeSvg: () -> Unit,
    onUpdatePreferences: (EditorPreferences) -> Unit
) {
    if (isInitializing) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GrayPalette.BgRoot)
                .systemBarsPadding()
        )
        return
    }

    if (!hasFolder) {
        FolderRequiredScreen(
            folderNotice = folderNotice,
            onSelectFolder = onSelectFolder
        )
        return
    }

    var lastValidSvg by remember { mutableStateOf(SvgTemplates.STARTER_TEMPLATE) }
    var lastValidViewBox by remember { mutableStateOf(ViewBoxBounds()) }
    var metrics by remember { mutableStateOf(SvgMetrics()) }
    var layers by remember { mutableStateOf<List<SvgLayerNode>>(emptyList()) }
    var folds by remember { mutableStateOf<List<FoldRegion>>(emptyList()) }
    var validationError by remember { mutableStateOf<SvgValidationResult.Invalid?>(null) }

    val canvasBg = remember(preferences.canvasBgId) {
        CanvasBackground.entries.firstOrNull { it.id == preferences.canvasBgId }
            ?: CanvasBackground.DARK
    }
    val showGrid = preferences.showGrid
    val previewFraction = preferences.previewFraction.coerceIn(0.18f, 0.70f)

    var showLayersSheet by remember { mutableStateOf(false) }
    var showNewDialog by remember { mutableStateOf(false) }
    var scrollRequestSeq by remember { mutableIntStateOf(0) }
    var scrollToLineRequest by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val editorFocusRequester = remember { FocusRequester() }

    val latestActiveTab by rememberUpdatedState(activeTab)
    val latestOnUpdateTab by rememberUpdatedState(onUpdateActiveTab)
    val latestFlushAutosave by rememberUpdatedState(onFlushAutosave)
    val latestRefreshOnResume by rememberUpdatedState(onRefreshOnResume)
    val latestPreferences by rememberUpdatedState(preferences)

    // Guarda cambios pendientes al pasar a segundo plano y verifica cambios externos al volver.
    val lifecycleOwner = LocalContext.current as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> latestFlushAutosave()
                Lifecycle.Event.ON_RESUME -> latestRefreshOnResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Autoguardado con debounce de 500 ms en Dispatchers.IO sin reiniciar TextFieldValue ni cursor.
    LaunchedEffect(activeTab?.id, activeTab?.textFieldValue?.text, activeTab?.fileUri) {
        if (activeTab != null && activeTab.fileUri != null && activeTab.isDirty) {
            delay(500L)
            latestFlushAutosave()
        }
    }

    // Análisis estructural C++ (JNI) con debounce de 100 ms; conserva el último render válido.
    LaunchedEffect(activeTab?.id, activeTab?.textFieldValue?.text) {
        val currentText = activeTab?.textFieldValue?.text
        if (currentText == null) {
            metrics = SvgMetrics()
            layers = emptyList()
            folds = emptyList()
            validationError = null
            return@LaunchedEffect
        }
        delay(100L)
        when (val result = SvgValidator.analyze(currentText)) {
            is SvgValidationResult.Valid -> {
                lastValidSvg = result.svgCode
                lastValidViewBox = result.viewBox
                metrics = result.metrics
                layers = result.layers
                folds = result.folds
                validationError = null
            }
            is SvgValidationResult.Invalid -> {
                metrics = result.metrics
                layers = result.layers
                folds = result.folds
                validationError = result
            }
        }
    }

    val cursorPos = remember(activeTab?.textFieldValue?.text, activeTab?.textFieldValue?.selection) {
        val tfv = activeTab?.textFieldValue ?: return@remember 1 to 1
        val text = tfv.text
        val offset = tfv.selection.start.coerceIn(0, text.length)
        val before = text.substring(0, offset)
        val line = before.count { it == '\n' } + 1
        val lastNl = before.lastIndexOf('\n')
        val col = if (lastNl == -1) offset + 1 else offset - lastNl
        line to col
    }

    fun insertShortcut(shortcut: SvgShortcut) {
        val cur = latestActiveTab ?: return
        val tfv = cur.textFieldValue
        val text = tfv.text
        val start = tfv.selection.min.coerceIn(0, text.length)
        val end = tfv.selection.max.coerceIn(0, text.length)
        val updated = buildString {
            append(text.substring(0, start))
            append(shortcut.snippet)
            append(text.substring(end))
        }
        val caretPos = (start + shortcut.snippet.length - shortcut.cursorOffsetFromEnd)
            .coerceIn(0, updated.length)
        latestOnUpdateTab(
            cur.applyEdit(TextFieldValue(text = updated, selection = TextRange(caretPos)))
        )
    }

    fun jumpToLine(lineNumber: Int) {
        val cur = latestActiveTab ?: return
        val enclosingFolds = folds
            .filter { lineNumber > it.startLine && lineNumber <= it.endLine }
            .map { it.startLine }
            .toSet()

        val text = cur.textFieldValue.text
        var currentLine = 1
        var offset = 0
        while (offset < text.length && currentLine < lineNumber) {
            if (text[offset] == '\n') currentLine++
            offset++
        }
        while (offset < text.length && text[offset] == ' ') {
            offset++
        }
        latestOnUpdateTab(
            cur.expandFolds(enclosingFolds).copy(
                textFieldValue = cur.textFieldValue.copy(
                    selection = TextRange(offset),
                    composition = null
                )
            )
        )
        scrollRequestSeq++
        scrollToLineRequest = lineNumber to scrollRequestSeq
        editorFocusRequester.requestFocus()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // Solo habilita el gesto de cierre cuando el cajón está abierto para no interferir
        // con el desplazamiento del editor ni de las pestañas.
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ProjectDrawerContent(
                folderName = folderName,
                files = workspaceFiles,
                activeUriString = activeTab?.fileUri?.toString(),
                onSelectFolder = {
                    scope.launch { drawerState.close() }
                    onSelectFolder()
                },
                onRefreshFolder = onRefreshFolder,
                onCreateFileInFolder = { name ->
                    onCreateFileInFolder(name)
                    scope.launch { drawerState.close() }
                },
                onOpenWorkspaceFile = { file ->
                    onOpenWorkspaceFile(file)
                    scope.launch { drawerState.close() }
                }
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(GrayPalette.BgRoot)
                .systemBarsPadding()
                .imePadding()
        ) {
            TopToolbar(
                title = activeTab?.title ?: (folderName ?: "Carpeta"),
                isDirty = activeTab?.isDirty == true,
                hasActiveTab = activeTab != null,
                canUndo = activeTab?.canUndo() == true,
                canRedo = activeTab?.canRedo() == true,
                onToggleDrawer = {
                    scope.launch {
                        if (drawerState.isOpen) drawerState.close() else drawerState.open()
                    }
                },
                onUndo = { latestActiveTab?.let { latestOnUpdateTab(it.undo()) } },
                onRedo = { latestActiveTab?.let { latestOnUpdateTab(it.redo()) } },
                onOpenToolsAndLayers = { showLayersSheet = true },
                onSave = onSaveActiveTab
            )

            if (activeTab == null) {
                EditorTabsBar(
                    tabs = tabs,
                    activeTabId = null,
                    onSelectTab = onSelectTab,
                    onCloseTab = onCloseTab,
                    onAddTab = { onCreateFileInFolder(null) }
                )
                ZeroTabsEmptyPane(
                    folderName = folderName ?: "la carpeta",
                    fileCount = workspaceFiles.size,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onCreateSvg = { onCreateFileInFolder(null) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val totalHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)
                    val previewHeight = maxHeight * previewFraction

                    Column(modifier = Modifier.fillMaxSize()) {
                        SvgPreviewPane(
                            validSvg = lastValidSvg,
                            viewBox = lastValidViewBox,
                            canvasBg = canvasBg,
                            showGrid = showGrid,
                            onCycleBackground = {
                                onUpdatePreferences(
                                    latestPreferences.copy(canvasBgId = canvasBg.next().id)
                                )
                            },
                            onToggleGrid = {
                                onUpdatePreferences(
                                    latestPreferences.copy(showGrid = !showGrid)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(previewHeight)
                        )

                        // Divisor horizontal arrastrable
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .background(GrayPalette.BgElevated)
                                .pointerInput(totalHeightPx) {
                                    detectVerticalDragGestures { change, dragAmount ->
                                        change.consume()
                                        val nextFrac = (latestPreferences.previewFraction + dragAmount / totalHeightPx)
                                            .coerceIn(0.18f, 0.70f)
                                        onUpdatePreferences(
                                            latestPreferences.copy(previewFraction = nextFrac)
                                        )
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.align(Alignment.TopCenter),
                                thickness = 1.dp,
                                color = GrayPalette.BorderSubtle
                            )
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(3.dp)
                                    .background(GrayPalette.TextMuted, RoundedCornerShape(2.dp))
                            )
                            HorizontalDivider(
                                modifier = Modifier.align(Alignment.BottomCenter),
                                thickness = 1.dp,
                                color = GrayPalette.BorderSubtle
                            )
                        }

                        EditorTabsBar(
                            tabs = tabs,
                            activeTabId = activeTab.id,
                            onSelectTab = onSelectTab,
                            onCloseTab = onCloseTab,
                            onAddTab = { onCreateFileInFolder(null) }
                        )

                        key(activeTab.id) {
                            SvgCodeEditor(
                                value = activeTab.textFieldValue,
                                folds = folds,
                                foldedLines = activeTab.foldedLines,
                                onValueChange = { next, nextFolded ->
                                    latestOnUpdateTab(
                                        latestActiveTab?.applyEdit(next, nextFolded) ?: return@SvgCodeEditor
                                    )
                                },
                                onToggleFold = { startLine ->
                                    latestOnUpdateTab(
                                        latestActiveTab?.toggleFold(startLine) ?: return@SvgCodeEditor
                                    )
                                },
                                scrollToLineRequest = scrollToLineRequest,
                                focusRequester = editorFocusRequester,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }

                // Franja inferior de diagnóstico XML, estado de guardado y posición del cursor
                HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GrayPalette.BgRoot)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val statusMessage = when {
                        saveErrorNotice != null -> saveErrorNotice
                        validationError != null ->
                            "Error en (${validationError!!.line}, ${validationError!!.col}): ${validationError!!.message}"
                        isSaving || activeTab.isDirty -> "Guardando en carpeta…"
                        else -> "Guardado en carpeta · ${metrics.nodeCount} nodos"
                    }
                    Text(
                        text = statusMessage,
                        color = if (validationError != null || saveErrorNotice != null) {
                            GrayPalette.TextBright
                        } else {
                            GrayPalette.TextMuted
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Ln ${cursorPos.first} : Col ${cursorPos.second}",
                        color = GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                }

                ShortcutKeyboardBar(onInsert = ::insertShortcut)
            }
        }
    }

    if (showLayersSheet && activeTab != null) {
        LayersSheet(
            layers = layers,
            metrics = metrics,
            viewBoxLabel = lastValidViewBox.label,
            onFormatXml = {
                val cur = latestActiveTab ?: return@LayersSheet
                val formatted = SvgNativeBridge.format(cur.textFieldValue.text, minify = false)
                latestOnUpdateTab(
                    cur.applyEdit(TextFieldValue(text = formatted, selection = TextRange(0)))
                )
                showLayersSheet = false
            },
            onMinifyXml = {
                val cur = latestActiveTab ?: return@LayersSheet
                val minified = SvgNativeBridge.format(cur.textFieldValue.text, minify = true)
                latestOnUpdateTab(
                    cur.applyEdit(TextFieldValue(text = minified, selection = TextRange(0)))
                )
                showLayersSheet = false
            },
            onOpenTemplates = {
                showLayersSheet = false
                showNewDialog = true
            },
            onCopyAll = {
                onCopyWholeSvg()
                showLayersSheet = false
            },
            onSelectLayer = { node ->
                showLayersSheet = false
                jumpToLine(node.startLine)
            },
            onToggleVisibility = { node ->
                val cur = latestActiveTab ?: return@LayersSheet
                val updated = SvgValidator.toggleLayerVisibility(cur.textFieldValue.text, node.startLine)
                val caret = cur.textFieldValue.selection.start.coerceAtMost(updated.length)
                latestOnUpdateTab(cur.applyEdit(TextFieldValue(updated, TextRange(caret))))
            },
            onDuplicateLayer = { node ->
                val cur = latestActiveTab ?: return@LayersSheet
                val updated = SvgValidator.duplicateLayerBlock(
                    cur.textFieldValue.text,
                    node.startLine,
                    node.endLine
                )
                val caret = cur.textFieldValue.selection.start.coerceAtMost(updated.length)
                latestOnUpdateTab(cur.applyEdit(TextFieldValue(updated, TextRange(caret))))
            },
            onDismiss = { showLayersSheet = false }
        )
    }

    if (showNewDialog && activeTab != null) {
        NewTemplateDialog(
            fileName = activeTab.title,
            isDirty = activeTab.isDirty,
            onConfirmTemplate = { preset ->
                showNewDialog = false
                onApplyTemplate(preset)
            },
            onDismiss = { showNewDialog = false }
        )
    }
}

@Composable
private fun FolderRequiredScreen(
    folderNotice: String?,
    onSelectFolder: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GrayPalette.BgRoot)
            .systemBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(4.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = EditorIcons.OpenFile,
                contentDescription = null,
                tint = GrayPalette.TextPrimary,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "Selecciona una carpeta de trabajo",
                color = GrayPalette.TextBright,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Los archivos .svg se leerán y guardarán directamente dentro de esa carpeta. Las preferencias y pestañas abiertas se conservan aparte.",
                color = GrayPalette.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center
            )
            if (folderNotice != null) {
                Text(
                    text = folderNotice,
                    color = GrayPalette.TextPrimary,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .padding(10.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .background(GrayPalette.TextPrimary, RoundedCornerShape(3.dp))
                    .clickable(onClick = onSelectFolder),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Elegir carpeta",
                    color = GrayPalette.BgRoot,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ZeroTabsEmptyPane(
    folderName: String,
    fileCount: Int,
    onOpenDrawer: () -> Unit,
    onCreateSvg: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(GrayPalette.BgSurface)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .background(GrayPalette.BgRoot, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(4.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Ningún SVG abierto",
                color = GrayPalette.TextBright,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (fileCount > 0) {
                    "Tienes $fileCount archivo(s) .svg en «$folderName». Abre uno desde el cajón o crea uno nuevo en la carpeta."
                } else {
                    "La carpeta «$folderName» no tiene archivos .svg todavía. Crea uno nuevo directamente dentro de ella."
                },
                color = GrayPalette.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .clickable(onClick = onOpenDrawer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Explorar",
                        color = GrayPalette.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .background(GrayPalette.TextPrimary, RoundedCornerShape(3.dp))
                        .clickable(onClick = onCreateSvg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Nuevo SVG",
                        color = GrayPalette.BgRoot,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
