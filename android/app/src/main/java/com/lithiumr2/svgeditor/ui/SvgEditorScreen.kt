package com.lithiumr2.svgeditor.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.lithiumr2.svgeditor.editor.CanvasBackground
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
    folderName: String?,
    workspaceFiles: List<WorkspaceSvgFile>,
    tabs: List<SvgTabDocument>,
    activeTab: SvgTabDocument,
    onSelectFolder: () -> Unit,
    onRefreshFolder: () -> Unit,
    onCreateFileInFolder: (String) -> Unit,
    onOpenWorkspaceFile: (WorkspaceSvgFile) -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onAddTab: () -> Unit,
    onUpdateActiveTab: (SvgTabDocument) -> Unit,
    onApplyTemplate: (SvgTemplatePreset) -> Unit,
    onOpenSingleFile: () -> Unit,
    onSaveFile: () -> Unit,
    onFlushAutosave: () -> Unit,
    onCopyWholeSvg: () -> Unit
) {
    var lastValidSvg by remember { mutableStateOf(SvgTemplates.STARTER_TEMPLATE) }
    var lastValidViewBox by remember { mutableStateOf(ViewBoxBounds()) }
    var metrics by remember { mutableStateOf(SvgMetrics()) }
    var layers by remember { mutableStateOf<List<SvgLayerNode>>(emptyList()) }
    var folds by remember { mutableStateOf<List<FoldRegion>>(emptyList()) }
    var validationError by remember { mutableStateOf<SvgValidationResult.Invalid?>(null) }

    var canvasBg by rememberSaveable { mutableStateOf(CanvasBackground.DARK) }
    var showGrid by rememberSaveable { mutableStateOf(false) }
    var previewFraction by rememberSaveable { mutableFloatStateOf(0.40f) }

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

    // Guardado automático al pasar a segundo plano (ON_PAUSE).
    val lifecycleOwner = LocalContext.current as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                latestFlushAutosave()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Autoguardado con debounce de 500 ms cuando la pestaña activa pertenece a la carpeta.
    LaunchedEffect(activeTab.id, activeTab.textFieldValue.text, activeTab.fileUri) {
        if (activeTab.fileUri != null && activeTab.isDirty) {
            delay(500L)
            latestFlushAutosave()
        }
    }

    // Análisis estructural C++ (JNI) con debounce de 100 ms: conserva el último render válido.
    LaunchedEffect(activeTab.id, activeTab.textFieldValue.text) {
        delay(100L)
        when (val result = SvgValidator.analyze(activeTab.textFieldValue.text)) {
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

    val cursorPos = remember(activeTab.textFieldValue.text, activeTab.textFieldValue.selection) {
        val text = activeTab.textFieldValue.text
        val offset = activeTab.textFieldValue.selection.start.coerceIn(0, text.length)
        val before = text.substring(0, offset)
        val line = before.count { it == '\n' } + 1
        val lastNl = before.lastIndexOf('\n')
        val col = if (lastNl == -1) offset + 1 else offset - lastNl
        line to col
    }

    fun insertShortcut(shortcut: SvgShortcut) {
        val cur = latestActiveTab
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
        val cur = latestActiveTab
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
        // con el scroll horizontal del editor ni de las pestañas.
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ProjectDrawerContent(
                folderName = folderName,
                files = workspaceFiles,
                activeUriString = activeTab.fileUri?.toString(),
                onSelectFolder = onSelectFolder,
                onRefreshFolder = onRefreshFolder,
                onCreateNewFile = { name ->
                    if (name != null) {
                        onCreateFileInFolder(name)
                    } else {
                        onAddTab()
                    }
                    scope.launch { drawerState.close() }
                },
                onOpenSingleFile = {
                    onOpenSingleFile()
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
                fileName = activeTab.title,
                isDirty = activeTab.isDirty,
                canUndo = activeTab.canUndo(),
                canRedo = activeTab.canRedo(),
                onToggleDrawer = {
                    scope.launch {
                        if (drawerState.isOpen) drawerState.close() else drawerState.open()
                    }
                },
                onUndo = { latestOnUpdateTab(latestActiveTab.undo()) },
                onRedo = { latestOnUpdateTab(latestActiveTab.redo()) },
                onOpenToolsAndLayers = { showLayersSheet = true },
                onSave = onSaveFile
            )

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
                        onCycleBackground = { canvasBg = canvasBg.next() },
                        onToggleGrid = { showGrid = !showGrid },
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
                                    previewFraction = (previewFraction + dragAmount / totalHeightPx)
                                        .coerceIn(0.18f, 0.70f)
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
                        onAddTab = onAddTab
                    )

                    SvgCodeEditor(
                        value = activeTab.textFieldValue,
                        folds = folds,
                        foldedLines = activeTab.foldedLines,
                        onValueChange = { next ->
                            latestOnUpdateTab(latestActiveTab.applyEdit(next))
                        },
                        onToggleFold = { startLine ->
                            latestOnUpdateTab(latestActiveTab.toggleFold(startLine))
                        },
                        onExpandFolds = { expanded ->
                            latestOnUpdateTab(latestActiveTab.expandFolds(expanded))
                        },
                        scrollToLineRequest = scrollToLineRequest,
                        focusRequester = editorFocusRequester,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }

            // Franja inferior de estado/error XML + posición del cursor
            HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgRoot)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (validationError != null) {
                        "Error en (${validationError!!.line}, ${validationError!!.col}): ${validationError!!.message}"
                    } else if (activeTab.fileUri != null) {
                        if (activeTab.isDirty) "Guardando…" else "Guardado en carpeta"
                    } else {
                        "XML válido · ${metrics.nodeCount} nodos"
                    },
                    color = if (validationError != null) GrayPalette.TextBright else GrayPalette.TextMuted,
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

    if (showLayersSheet) {
        LayersSheet(
            layers = layers,
            metrics = metrics,
            viewBoxLabel = lastValidViewBox.label,
            onFormatXml = {
                val cur = latestActiveTab
                val formatted = SvgNativeBridge.format(cur.textFieldValue.text, minify = false)
                latestOnUpdateTab(
                    cur.applyEdit(TextFieldValue(text = formatted, selection = TextRange(0)))
                )
                showLayersSheet = false
            },
            onMinifyXml = {
                val cur = latestActiveTab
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
                val cur = latestActiveTab
                val updated = SvgValidator.toggleLayerVisibility(cur.textFieldValue.text, node.startLine)
                val caret = cur.textFieldValue.selection.start.coerceAtMost(updated.length)
                latestOnUpdateTab(cur.applyEdit(TextFieldValue(updated, TextRange(caret))))
            },
            onDuplicateLayer = { node ->
                val cur = latestActiveTab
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

    if (showNewDialog) {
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
