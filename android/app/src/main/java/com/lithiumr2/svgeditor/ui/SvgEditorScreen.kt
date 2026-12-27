package com.lithiumr2.svgeditor.ui

import android.net.Uri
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
import com.lithiumr2.svgeditor.editor.AutocompleteItem
import com.lithiumr2.svgeditor.editor.CanvasBackground
import com.lithiumr2.svgeditor.editor.ColorPalette
import com.lithiumr2.svgeditor.editor.EditorPreferences
import com.lithiumr2.svgeditor.editor.FoldRegion
import com.lithiumr2.svgeditor.editor.HexColorSpan
import com.lithiumr2.svgeditor.editor.SvgAutocomplete
import com.lithiumr2.svgeditor.editor.SvgBlockTools
import com.lithiumr2.svgeditor.editor.SvgCodeTools
import com.lithiumr2.svgeditor.editor.SvgColorUtils
import com.lithiumr2.svgeditor.editor.SvgLayerNode
import com.lithiumr2.svgeditor.editor.SvgMetrics
import com.lithiumr2.svgeditor.editor.SvgTabDocument
import com.lithiumr2.svgeditor.editor.SvgTemplatePreset
import com.lithiumr2.svgeditor.editor.SvgTemplates
import com.lithiumr2.svgeditor.editor.SvgValidationResult
import com.lithiumr2.svgeditor.editor.SvgValidator
import com.lithiumr2.svgeditor.editor.ViewBoxBounds
import com.lithiumr2.svgeditor.editor.WorkspaceFolderNode
import com.lithiumr2.svgeditor.editor.WorkspaceSvgFile
import com.lithiumr2.svgeditor.ui.components.ColorPickerDialog
import com.lithiumr2.svgeditor.ui.components.CreateSvgDialog
import com.lithiumr2.svgeditor.ui.components.EditorIcons
import com.lithiumr2.svgeditor.ui.components.EditorTabsBar
import com.lithiumr2.svgeditor.ui.components.EditorViewMode
import com.lithiumr2.svgeditor.ui.components.FindReplaceBar
import com.lithiumr2.svgeditor.ui.components.LayersSheet
import com.lithiumr2.svgeditor.ui.components.NewTemplateDialog
import com.lithiumr2.svgeditor.ui.components.ProjectDrawerContent
import com.lithiumr2.svgeditor.ui.components.SettingsSheet
import com.lithiumr2.svgeditor.ui.components.ShortcutKeyboardBar
import com.lithiumr2.svgeditor.ui.components.SvgBlocksEditor
import com.lithiumr2.svgeditor.ui.components.SvgCodeEditor
import com.lithiumr2.svgeditor.ui.components.SvgPreviewPane
import com.lithiumr2.svgeditor.ui.components.SvgShortcut
import com.lithiumr2.svgeditor.ui.components.TopToolbar
import com.lithiumr2.svgeditor.ui.theme.GrayPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface ColorPickerTarget {
    val initialHex: String

    data class CodeRange(
        val replaceRange: TextRange,
        override val initialHex: String
    ) : ColorPickerTarget

    data class BlockAttr(
        val nodeIndex: Int,
        val attrName: String,
        override val initialHex: String
    ) : ColorPickerTarget
}

private data class CreateSvgTarget(
    val parentUri: Uri?,
    val label: String
)

@Composable
fun SvgEditorScreen(
    isInitializing: Boolean,
    hasFolder: Boolean,
    folderName: String?,
    folderPath: String?,
    rootUri: Uri?,
    folderNotice: String?,
    workspaceFolders: List<WorkspaceFolderNode>,
    workspaceFiles: List<WorkspaceSvgFile>,
    workspaceColors: List<String>,
    palettes: List<ColorPalette> = emptyList(),
    selectedPaletteId: String? = null,
    expandedFolderUris: Set<String>,
    tabs: List<SvgTabDocument>,
    activeTab: SvgTabDocument?,
    preferences: EditorPreferences,
    isSaving: Boolean,
    saveErrorNotice: String?,
    statusNotice: String?,
    onSelectFolder: () -> Unit,
    onRefreshFolder: () -> Unit,
    onToggleFolderExpanded: (String) -> Unit,
    onSetExpandedFolders: (Set<String>) -> Unit,
    onCreateFileInFolder: (String?, String, Int, Uri?) -> Unit,
    onCreateSubfolder: (String, Uri?) -> Unit,
    onRenameItem: (Uri, String, Boolean) -> Unit,
    onDuplicateFile: (WorkspaceSvgFile) -> Unit,
    onMoveItem: (Uri, Uri, Uri, String, Boolean) -> Unit,
    onDeleteItem: (Uri, Boolean) -> Unit,
    onOpenWorkspaceFile: (WorkspaceSvgFile) -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onUpdateActiveTab: (SvgTabDocument) -> Unit,
    onApplyTemplate: (SvgTemplatePreset) -> Unit,
    onSaveActiveTab: () -> Unit,
    onFlushAutosave: () -> Unit,
    onRefreshOnResume: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onUpdatePreferences: (EditorPreferences) -> Unit,
    onSelectPalette: (String?) -> Unit = {},
    onImportPalette: () -> Unit = {},
    onRemoveImportedPalette: (String) -> Unit = {},
    onSavePaletteFile: (String, List<String>) -> Unit = { _, _ -> },
    onUpdatePaletteColors: (String, List<String>) -> Unit = { _, _ -> }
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
    var hexColors by remember { mutableStateOf<List<HexColorSpan>>(emptyList()) }
    var validationError by remember { mutableStateOf<SvgValidationResult.Invalid?>(null) }

    val canvasBg = remember(preferences.canvasBgId) {
        CanvasBackground.entries.firstOrNull { it.id == preferences.canvasBgId }
            ?: CanvasBackground.DARK
    }
    val showGrid = preferences.showGrid
    val previewFraction = preferences.previewFraction.coerceIn(0.18f, 0.70f)

    var showLayersSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showNewDialog by remember { mutableStateOf(false) }
    var createSvgTarget by remember { mutableStateOf<CreateSvgTarget?>(null) }
    var pendingNewTabFocus by remember { mutableStateOf(false) }
    var colorPickerTarget by remember { mutableStateOf<ColorPickerTarget?>(null) }
    var dismissedAutocompleteCursor by remember { mutableStateOf<Int?>(null) }
    var editorMode by remember { mutableStateOf(EditorViewMode.CODE) }

    // Estado de Buscar y Reemplazar sobre la pestaña activa
    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var activeSearchIndex by remember { mutableIntStateOf(0) }

    var scrollRequestSeq by remember { mutableIntStateOf(0) }
    var scrollToLineRequest by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var codeFocusRequestSeq by remember { mutableIntStateOf(0) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val editorFocusRequester = remember { FocusRequester() }

    val latestActiveTab by rememberUpdatedState(activeTab)
    val latestOnUpdateTab by rememberUpdatedState(onUpdateActiveTab)
    val latestFlushAutosave by rememberUpdatedState(onFlushAutosave)
    val latestRefreshOnResume by rememberUpdatedState(onRefreshOnResume)
    val latestPreferences by rememberUpdatedState(preferences)

    LaunchedEffect(activeTab?.id, pendingNewTabFocus) {
        if (pendingNewTabFocus && activeTab != null) {
            delay(50L)
            runCatching { editorFocusRequester.requestFocus() }
            pendingNewTabFocus = false
        }
    }

    LaunchedEffect(editorMode, codeFocusRequestSeq) {
        if (codeFocusRequestSeq > 0 && editorMode == EditorViewMode.CODE) {
            delay(50L)
            runCatching { editorFocusRequester.requestFocus() }
        }
    }

    // Guarda cambios pendientes al pasar a segundo plano y sincroniza cambios externos al regresar.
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

    // Autoguardado respetando preferencias en tiempo real sin interrumpir el cursor del usuario.
    LaunchedEffect(
        activeTab?.id,
        activeTab?.textFieldValue?.text,
        activeTab?.fileUri,
        preferences.autosaveEnabled,
        preferences.autosaveIntervalMs
    ) {
        if (preferences.autosaveEnabled &&
            activeTab != null &&
            activeTab.fileUri != null &&
            activeTab.isDirty
        ) {
            delay(preferences.autosaveIntervalMs)
            latestFlushAutosave()
        }
    }

    // Análisis estructural y escaneo de colores hex (C++ nativo o alternativa Kotlin) con debounce configurable.
    LaunchedEffect(
        activeTab?.id,
        activeTab?.textFieldValue?.text,
        preferences.renderDebounceMs,
        preferences.useNativeCppEngine,
        editorMode
    ) {
        val currentText = activeTab?.textFieldValue?.text
        if (currentText == null) {
            metrics = SvgMetrics()
            layers = emptyList()
            folds = emptyList()
            hexColors = emptyList()
            validationError = null
            return@LaunchedEffect
        }
        if (editorMode != EditorViewMode.BLOCKS) {
            delay(preferences.renderDebounceMs)
        }
        when (val result = SvgValidator.analyze(currentText, preferences.useNativeCppEngine)) {
            is SvgValidationResult.Valid -> {
                lastValidSvg = result.svgCode
                lastValidViewBox = result.viewBox
                metrics = result.metrics
                layers = result.layers
                folds = result.folds
                hexColors = result.hexColors
                validationError = null
            }
            is SvgValidationResult.Invalid -> {
                metrics = result.metrics
                layers = result.layers
                folds = result.folds
                hexColors = result.hexColors
                validationError = result
            }
        }
    }

    // En modo Bloques sincroniza la jerarquía al instante sin esperar al debounce del modo Código.
    val immediateBlockAnalysis = remember(
        editorMode,
        activeTab?.textFieldValue?.text,
        preferences.useNativeCppEngine
    ) {
        val text = activeTab?.textFieldValue?.text
        if (editorMode != EditorViewMode.BLOCKS || text == null) {
            null
        } else {
            SvgValidator.analyze(text, preferences.useNativeCppEngine)
        }
    }
    val blockNodes = remember(immediateBlockAnalysis, layers) {
        when (immediateBlockAnalysis) {
            is SvgValidationResult.Valid -> immediateBlockAnalysis.layers
            is SvgValidationResult.Invalid -> immediateBlockAnalysis.layers
            null -> layers
        }
    }
    val blockValidationError = remember(immediateBlockAnalysis, validationError) {
        when (immediateBlockAnalysis) {
            is SvgValidationResult.Invalid -> immediateBlockAnalysis
            is SvgValidationResult.Valid -> null
            null -> validationError
        }
    }

    // Combina los colores usados en el documento abierto con los de la carpeta y la paleta seleccionada.
    val activeDocumentColors = remember(hexColors) {
        hexColors
            .map { SvgColorUtils.toCompactDisplayHex(it.normalizedRgbaHex) }
            .distinctBy { it.lowercase() }
    }
    val projectSvgsPalette = remember(activeDocumentColors, workspaceColors) {
        (activeDocumentColors + workspaceColors)
            .distinctBy { it.lowercase() }
            .take(32)
    }
    val activeSelectedPalette = remember(palettes, selectedPaletteId) {
        if (selectedPaletteId == null) null else palettes.firstOrNull { it.id == selectedPaletteId }
    }
    val projectPalette = remember(activeSelectedPalette, projectSvgsPalette) {
        val selectedColors = activeSelectedPalette?.colors.orEmpty()
        (selectedColors + projectSvgsPalette)
            .distinctBy { it.lowercase() }
            .take(32)
    }

    val activeHexAtCursor = remember(hexColors, activeTab?.textFieldValue?.selection) {
        val caret = activeTab?.textFieldValue?.selection?.start ?: return@remember null
        hexColors.firstOrNull { caret in it.startOffset..it.endOffset }
    }

    LaunchedEffect(activeTab?.id, activeTab?.textFieldValue?.selection?.start, activeTab?.textFieldValue?.text) {
        val caret = activeTab?.textFieldValue?.selection?.start
        if (dismissedAutocompleteCursor != null && dismissedAutocompleteCursor != caret) {
            dismissedAutocompleteCursor = null
        }
    }

    val autocomplete = remember(
        activeTab?.textFieldValue,
        projectPalette,
        dismissedAutocompleteCursor
    ) {
        val tfv = activeTab?.textFieldValue ?: return@remember null
        if (tfv.selection.collapsed && dismissedAutocompleteCursor != tfv.selection.start) {
            SvgAutocomplete.compute(tfv.text, tfv.selection.start, projectPalette)
        } else {
            null
        }
    }

    val searchMatches = remember(activeTab?.textFieldValue?.text, findQuery, matchCase) {
        val text = activeTab?.textFieldValue?.text ?: return@remember emptyList()
        SvgCodeTools.findAllMatches(text, findQuery, matchCase)
    }

    LaunchedEffect(searchMatches.size) {
        if (searchMatches.isEmpty()) {
            activeSearchIndex = 0
        } else if (activeSearchIndex >= searchMatches.size) {
            activeSearchIndex = 0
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

    fun insertAtCaret(snippet: String, cursorOffsetFromEnd: Int = 0) {
        val cur = latestActiveTab ?: return
        val tfv = cur.textFieldValue
        val text = tfv.text
        val start = tfv.selection.min.coerceIn(0, text.length)
        val end = tfv.selection.max.coerceIn(0, text.length)

        val lineStart = if (start == 0) {
            0
        } else {
            text.lastIndexOf('\n', start - 1).let { if (it == -1) 0 else it + 1 }
        }
        val lineIndent = text.substring(lineStart, start).takeWhile { it == ' ' || it == '\t' }
        val rawCaret = (snippet.length - cursorOffsetFromEnd).coerceIn(0, snippet.length)
        val (finalSnippet, caretInSnippet) = if (lineIndent.isNotEmpty() && snippet.contains('\n')) {
            val beforeCaret = snippet.substring(0, rawCaret).replace("\n", "\n$lineIndent")
            val afterCaret = snippet.substring(rawCaret).replace("\n", "\n$lineIndent")
            (beforeCaret + afterCaret) to beforeCaret.length
        } else {
            snippet to rawCaret
        }

        val updated = buildString {
            append(text.substring(0, start))
            append(finalSnippet)
            append(text.substring(end))
        }
        val caretPos = (start + caretInSnippet).coerceIn(0, updated.length)
        latestOnUpdateTab(
            cur.applyEdit(TextFieldValue(text = updated, selection = TextRange(caretPos)))
        )
    }

    fun insertShortcut(shortcut: SvgShortcut) {
        insertAtCaret(shortcut.snippet, shortcut.cursorOffsetFromEnd)
    }

    fun applyAutocompleteCompletion(item: AutocompleteItem) {
        val cur = latestActiveTab ?: return
        val ac = autocomplete ?: return
        if (item.opensColorPicker) {
            val existing = cur.textFieldValue.text.substring(ac.replaceStart, ac.replaceEnd)
            val initHex = if (SvgColorUtils.normalizeToRgbaHex(existing) != null) {
                existing
            } else {
                projectPalette.firstOrNull() ?: "#E0E0E0"
            }
            colorPickerTarget = ColorPickerTarget.CodeRange(
                replaceRange = TextRange(ac.replaceStart, ac.replaceEnd),
                initialHex = initHex
            )
            return
        }
        val text = cur.textFieldValue.text
        val updated = buildString {
            append(text, 0, ac.replaceStart)
            append(item.insertText)
            append(text, ac.replaceEnd, text.length)
        }
        val caret = (ac.replaceStart + item.insertText.length - item.cursorBackOffset)
            .coerceIn(0, updated.length)
        dismissedAutocompleteCursor = null
        latestOnUpdateTab(
            cur.applyEdit(TextFieldValue(text = updated, selection = TextRange(caret)))
        )
    }

    // Salta exactamente a (línea, columna) expandiendo cualquier bloque plegado que la envuelva.
    fun jumpToLineAndCol(lineNumber: Int, colNumber: Int = 1, selectionLength: Int = 0) {
        val cur = latestActiveTab ?: return
        val targetLine = lineNumber.coerceAtLeast(1)
        val enclosingFolds = folds
            .filter { targetLine > it.startLine && targetLine <= it.endLine }
            .map { it.startLine }
            .toSet()

        val text = cur.textFieldValue.text
        var currentLine = 1
        var lineStart = 0
        while (lineStart < text.length && currentLine < targetLine) {
            if (text[lineStart] == '\n') currentLine++
            lineStart++
        }
        val nextNl = text.indexOf('\n', lineStart)
        val lineEnd = if (nextNl == -1) text.length else nextNl

        val offset = if (colNumber <= 1 && selectionLength == 0) {
            var indentPos = lineStart
            while (indentPos < lineEnd && text[indentPos] == ' ') indentPos++
            indentPos
        } else {
            (lineStart + (colNumber - 1).coerceAtLeast(0)).coerceIn(lineStart, lineEnd)
        }
        val endOffset = (offset + selectionLength).coerceIn(offset, text.length)

        latestOnUpdateTab(
            cur.expandFolds(enclosingFolds).copy(
                textFieldValue = cur.textFieldValue.copy(
                    selection = TextRange(offset, endOffset),
                    composition = null
                )
            )
        )
        scrollRequestSeq++
        scrollToLineRequest = targetLine to scrollRequestSeq
        codeFocusRequestSeq++
    }

    fun jumpToOffsetRange(range: TextRange) {
        val cur = latestActiveTab ?: return
        val text = cur.textFieldValue.text
        val safeStart = range.min.coerceIn(0, text.length)
        val before = text.substring(0, safeStart)
        val lineNum = before.count { it == '\n' } + 1
        val lastNl = before.lastIndexOf('\n')
        val colNum = if (lastNl == -1) safeStart + 1 else safeStart - lastNl
        jumpToLineAndCol(lineNum, colNum, (range.max - range.min).coerceAtLeast(0))
    }

    fun openColorPickerAtCursor() {
        val cur = latestActiveTab ?: return
        val tfv = cur.textFieldValue
        val span = activeHexAtCursor
        if (span != null) {
            colorPickerTarget = ColorPickerTarget.CodeRange(
                replaceRange = TextRange(span.startOffset, span.endOffset),
                initialHex = span.raw
            )
            return
        }
        val selMin = tfv.selection.min.coerceIn(0, tfv.text.length)
        val selMax = tfv.selection.max.coerceIn(0, tfv.text.length)
        val selected = tfv.text.substring(selMin, selMax)
        val initial = if (SvgColorUtils.normalizeToRgbaHex(selected) != null) {
            selected
        } else {
            projectPalette.firstOrNull() ?: "#E0E0E0"
        }
        colorPickerTarget = ColorPickerTarget.CodeRange(
            replaceRange = TextRange(selMin, selMax),
            initialHex = initial
        )
    }

    fun applyBlockMutation(transform: (String) -> String) {
        val cur = latestActiveTab ?: return
        val updated = transform(cur.textFieldValue.text)
        if (updated != cur.textFieldValue.text) {
            latestOnUpdateTab(
                cur.applyEdit(TextFieldValue(text = updated, selection = TextRange(0)))
            )
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // Solo habilita el gesto de cierre cuando el cajón está abierto para no interferir
        // con el desplazamiento del editor ni de las pestañas.
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ProjectDrawerContent(
                folderName = folderName,
                folderPath = folderPath,
                rootUri = rootUri,
                folders = workspaceFolders,
                files = workspaceFiles,
                expandedFolderUris = expandedFolderUris,
                activeUriString = activeTab?.fileUri?.toString(),
                onToggleFolderExpanded = onToggleFolderExpanded,
                onSetExpandedFolders = onSetExpandedFolders,
                onSelectFolder = {
                    scope.launch { drawerState.close() }
                    onSelectFolder()
                },
                onRefreshFolder = onRefreshFolder,
                onRequestCreateSvg = { targetParentUri, targetLabel ->
                    createSvgTarget = CreateSvgTarget(targetParentUri, targetLabel)
                },
                onCreateSubfolder = onCreateSubfolder,
                onOpenWorkspaceFile = { file ->
                    onOpenWorkspaceFile(file)
                    scope.launch { drawerState.close() }
                },
                onRenameItem = onRenameItem,
                onDuplicateFile = onDuplicateFile,
                onMoveItem = onMoveItem,
                onDeleteItem = onDeleteItem,
                palettes = palettes,
                selectedPaletteId = selectedPaletteId,
                onSelectPalette = { pal ->
                    onSelectPalette(pal.id)
                    scope.launch { drawerState.close() }
                },
                onImportPalette = onImportPalette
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
                onOpenSettings = { showSettingsSheet = true },
                onSave = onSaveActiveTab
            )

            if (activeTab == null) {
                EditorTabsBar(
                    tabs = tabs,
                    activeTabId = null,
                    onSelectTab = onSelectTab,
                    onCloseTab = onCloseTab,
                    onAddTab = {
                        createSvgTarget = CreateSvgTarget(rootUri, folderName ?: "Raíz")
                    }
                )
                ZeroTabsEmptyPane(
                    folderName = folderName ?: "la carpeta",
                    folderPath = folderPath,
                    fileCount = workspaceFiles.size,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onCreateSvg = {
                        createSvgTarget = CreateSvgTarget(rootUri, folderName ?: "Raíz")
                    },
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
                            gridStep = preferences.gridStep,
                            gridOpacity = preferences.gridOpacity,
                            gridStrokeWidth = preferences.gridStrokeWidth,
                            showCoordsCursor = preferences.showCoordsCursor,
                            showCenterAxes = preferences.showCenterAxes,
                            showSymmetryGuides = preferences.showSymmetryGuides,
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
                            onToggleCoordsCursor = {
                                onUpdatePreferences(
                                    latestPreferences.copy(
                                        showCoordsCursor = !latestPreferences.showCoordsCursor
                                    )
                                )
                            },
                            onToggleSymmetryGuides = {
                                onUpdatePreferences(
                                    latestPreferences.copy(
                                        showSymmetryGuides = !latestPreferences.showSymmetryGuides
                                    )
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
                            onAddTab = {
                                createSvgTarget = CreateSvgTarget(rootUri, folderName ?: "Raíz")
                            },
                            editorMode = editorMode,
                            onChangeEditorMode = { nextMode -> editorMode = nextMode }
                        )

                        if (showFindReplace && editorMode == EditorViewMode.CODE) {
                            FindReplaceBar(
                                findQuery = findQuery,
                                replaceQuery = replaceQuery,
                                matchCase = matchCase,
                                matchCount = searchMatches.size,
                                activeMatchIndex = activeSearchIndex,
                                onFindQueryChange = { q ->
                                    findQuery = q
                                    activeSearchIndex = 0
                                },
                                onReplaceQueryChange = { replaceQuery = it },
                                onToggleMatchCase = {
                                    matchCase = !matchCase
                                    activeSearchIndex = 0
                                },
                                onPrevMatch = {
                                    if (searchMatches.isNotEmpty()) {
                                        val prevIdx = if (activeSearchIndex <= 0) {
                                            searchMatches.lastIndex
                                        } else {
                                            activeSearchIndex - 1
                                        }
                                        activeSearchIndex = prevIdx
                                        jumpToOffsetRange(searchMatches[prevIdx])
                                    }
                                },
                                onNextMatch = {
                                    if (searchMatches.isNotEmpty()) {
                                        val nextIdx = (activeSearchIndex + 1) % searchMatches.size
                                        activeSearchIndex = nextIdx
                                        jumpToOffsetRange(searchMatches[nextIdx])
                                    }
                                },
                                onReplaceOne = {
                                    val cur = latestActiveTab ?: return@FindReplaceBar
                                    if (searchMatches.isEmpty()) return@FindReplaceBar
                                    val idx = activeSearchIndex.coerceIn(0, searchMatches.lastIndex)
                                    val range = searchMatches[idx]
                                    val text = cur.textFieldValue.text
                                    val updated = buildString {
                                        append(text, 0, range.min)
                                        append(replaceQuery)
                                        append(text, range.max, text.length)
                                    }
                                    val caret = (range.min + replaceQuery.length).coerceIn(0, updated.length)
                                    latestOnUpdateTab(
                                        cur.applyEdit(TextFieldValue(updated, TextRange(caret)))
                                    )
                                },
                                onReplaceAll = {
                                    val cur = latestActiveTab ?: return@FindReplaceBar
                                    if (searchMatches.isEmpty() || findQuery.isEmpty()) return@FindReplaceBar
                                    val text = cur.textFieldValue.text
                                    val updated = buildString(text.length) {
                                        var last = 0
                                        for (m in searchMatches) {
                                            append(text, last, m.min)
                                            append(replaceQuery)
                                            last = m.max
                                        }
                                        append(text, last, text.length)
                                    }
                                    latestOnUpdateTab(
                                        cur.applyEdit(TextFieldValue(updated, TextRange(0)))
                                    )
                                    activeSearchIndex = 0
                                },
                                onClose = { showFindReplace = false }
                            )
                        }

                        if (editorMode == EditorViewMode.CODE) {
                            key(activeTab.id) {
                                SvgCodeEditor(
                                    value = activeTab.textFieldValue,
                                    folds = folds,
                                    foldedLines = activeTab.foldedLines,
                                    hexColors = hexColors,
                                    searchMatches = if (showFindReplace) searchMatches else emptyList(),
                                    activeSearchIndex = activeSearchIndex,
                                    fontSizeSp = preferences.fontSizeSp,
                                    tabWidth = preferences.tabWidth,
                                    wordWrap = preferences.wordWrap,
                                    showLineNumbers = preferences.showLineNumbers,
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
                                    onClickHexColor = { span ->
                                        colorPickerTarget = ColorPickerTarget.CodeRange(
                                            replaceRange = TextRange(span.startOffset, span.endOffset),
                                            initialHex = span.raw
                                        )
                                    },
                                    scrollToLineRequest = scrollToLineRequest,
                                    focusRequester = editorFocusRequester,
                                    errorLine = validationError?.line,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            }
                        } else {
                            SvgBlocksEditor(
                                tabId = activeTab.id,
                                nodes = blockNodes,
                                validationError = blockValidationError,
                                onSetAttribute = { node, attrName, value ->
                                    applyBlockMutation { xml ->
                                        SvgBlockTools.setBlockAttribute(xml, node, attrName, value)
                                    }
                                },
                                onRemoveAttribute = { node, attrName ->
                                    applyBlockMutation { xml ->
                                        SvgBlockTools.removeBlockAttribute(xml, node, attrName)
                                    }
                                },
                                onSetTextContent = { node, text ->
                                    applyBlockMutation { xml ->
                                        SvgBlockTools.setBlockTextContent(xml, node, text)
                                    }
                                },
                                onOpenColorPicker = { node, attrName, initialHex ->
                                    colorPickerTarget = ColorPickerTarget.BlockAttr(
                                        nodeIndex = node.index,
                                        attrName = attrName,
                                        initialHex = initialHex
                                    )
                                },
                                onAddChildBlock = { parentNode, childTag ->
                                    val preferMultiline = blockNodes.any { it.depth > 0 && it.multilineTag }
                                    applyBlockMutation { xml ->
                                        SvgBlockTools.insertChildBlock(
                                            xml = xml,
                                            parentNode = parentNode,
                                            childTag = childTag,
                                            preferMultilineAttrs = preferMultiline,
                                            indentWidth = latestPreferences.tabWidth
                                        )
                                    }
                                },
                                onDuplicateBlock = { node ->
                                    applyBlockMutation { xml ->
                                        SvgBlockTools.duplicateBlock(xml, node)
                                    }
                                },
                                onDeleteBlock = { node ->
                                    applyBlockMutation { xml ->
                                        SvgBlockTools.deleteBlock(xml, node)
                                    }
                                },
                                onMoveBlock = { node, dir ->
                                    applyBlockMutation { xml ->
                                        SvgBlockTools.moveBlockAmongSiblings(xml, node, blockNodes, dir)
                                    }
                                },
                                onToggleVisibility = { node ->
                                    applyBlockMutation { xml ->
                                        SvgBlockTools.setBlockAttribute(
                                            xml = xml,
                                            node = node,
                                            attrName = "display",
                                            newValue = if (node.hidden) "" else "none"
                                        )
                                    }
                                },
                                onGoToErrorInCode = { lineNum, colNum ->
                                    editorMode = EditorViewMode.CODE
                                    jumpToLineAndCol(lineNum, colNum)
                                },
                                onJumpToCode = { node ->
                                    editorMode = EditorViewMode.CODE
                                    jumpToLineAndCol(node.startLine, 1)
                                },
                                onSwitchToCode = {
                                    editorMode = EditorViewMode.CODE
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }

                // Franja inferior de diagnóstico XML (tocable para saltar al error), estado de guardado y cursor
                HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GrayPalette.BgRoot)
                        .then(
                            if (validationError != null) {
                                Modifier.clickable {
                                    val err = validationError ?: return@clickable
                                    editorMode = EditorViewMode.CODE
                                    jumpToLineAndCol(err.line, err.col)
                                }
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val statusMessage = when {
                        saveErrorNotice != null -> saveErrorNotice
                        statusNotice != null -> statusNotice
                        validationError != null ->
                            "Error (${validationError!!.line}:${validationError!!.col}): ${validationError!!.message} · Ir"
                        isSaving -> "Guardando en carpeta…"
                        activeTab.isDirty && !preferences.autosaveEnabled -> "Modificado · autoguardado desactivado"
                        activeTab.isDirty -> "Guardando en carpeta…"
                        else -> "Guardado · ${metrics.nodeCount} nodos"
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
                        text = if (editorMode == EditorViewMode.BLOCKS) {
                            "Bloques · ${blockNodes.size} nodos"
                        } else {
                            "Ln ${cursorPos.first} : Col ${cursorPos.second}"
                        },
                        color = GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                }

                if (editorMode == EditorViewMode.CODE) {
                    ShortcutKeyboardBar(
                        tabWidth = preferences.tabWidth,
                        activeHexAtCursor = activeHexAtCursor,
                        isFindOpen = showFindReplace,
                        autocomplete = autocomplete,
                        onApplyAutocomplete = ::applyAutocompleteCompletion,
                        onDismissAutocomplete = {
                            dismissedAutocompleteCursor = activeTab.textFieldValue.selection.start
                        },
                        onMoveLeft = {
                            val cur = latestActiveTab ?: return@ShortcutKeyboardBar
                            latestOnUpdateTab(
                                cur.copy(textFieldValue = SvgCodeTools.moveCursorHorizontal(cur.textFieldValue, -1))
                            )
                        },
                        onMoveRight = {
                            val cur = latestActiveTab ?: return@ShortcutKeyboardBar
                            latestOnUpdateTab(
                                cur.copy(textFieldValue = SvgCodeTools.moveCursorHorizontal(cur.textFieldValue, 1))
                            )
                        },
                        onMoveUp = {
                            val cur = latestActiveTab ?: return@ShortcutKeyboardBar
                            latestOnUpdateTab(
                                cur.copy(textFieldValue = SvgCodeTools.moveCursorVertical(cur.textFieldValue, -1))
                            )
                        },
                        onMoveDown = {
                            val cur = latestActiveTab ?: return@ShortcutKeyboardBar
                            latestOnUpdateTab(
                                cur.copy(textFieldValue = SvgCodeTools.moveCursorVertical(cur.textFieldValue, 1))
                            )
                        },
                        onSelectWord = {
                            val cur = latestActiveTab ?: return@ShortcutKeyboardBar
                            latestOnUpdateTab(
                                cur.copy(textFieldValue = SvgCodeTools.selectWordOrAttribute(cur.textFieldValue))
                            )
                        },
                        onSelectLine = {
                            val cur = latestActiveTab ?: return@ShortcutKeyboardBar
                            latestOnUpdateTab(
                                cur.copy(textFieldValue = SvgCodeTools.selectCurrentLine(cur.textFieldValue))
                            )
                        },
                        onExpandSelection = {
                            val cur = latestActiveTab ?: return@ShortcutKeyboardBar
                            latestOnUpdateTab(
                                cur.copy(textFieldValue = SvgCodeTools.expandSelection(cur.textFieldValue))
                            )
                        },
                        onDuplicateLine = {
                            val cur = latestActiveTab ?: return@ShortcutKeyboardBar
                            latestOnUpdateTab(
                                cur.applyEdit(SvgCodeTools.duplicateCurrentLine(cur.textFieldValue))
                            )
                        },
                        onPickColor = ::openColorPickerAtCursor,
                        onToggleFind = { showFindReplace = !showFindReplace },
                        onInsert = ::insertShortcut
                    )
                }
            }
        }
    }

    val activeColorTarget = colorPickerTarget
    if (activeColorTarget != null && activeTab != null) {
        ColorPickerDialog(
            initialHex = activeColorTarget.initialHex,
            projectPalette = projectSvgsPalette,
            palettes = palettes,
            selectedPaletteId = selectedPaletteId,
            onSelectPalette = onSelectPalette,
            onImportPalette = onImportPalette,
            onRemoveImportedPalette = onRemoveImportedPalette,
            onSavePaletteFile = onSavePaletteFile,
            onUpdatePaletteColors = onUpdatePaletteColors,
            onCopyHex = { hex -> onCopyText(hex, "Color $hex copiado") },
            onApply = { chosenHex ->
                when (activeColorTarget) {
                    is ColorPickerTarget.CodeRange -> {
                        val cur = latestActiveTab
                        if (cur != null) {
                            val text = cur.textFieldValue.text
                            val start = activeColorTarget.replaceRange.min.coerceIn(0, text.length)
                            val end = activeColorTarget.replaceRange.max.coerceIn(start, text.length)
                            val updated = buildString(text.length + chosenHex.length) {
                                append(text, 0, start)
                                append(chosenHex)
                                append(text, end, text.length)
                            }
                            val caret = (start + chosenHex.length).coerceIn(0, updated.length)
                            latestOnUpdateTab(
                                cur.applyEdit(TextFieldValue(text = updated, selection = TextRange(caret)))
                            )
                            codeFocusRequestSeq++
                        }
                    }
                    is ColorPickerTarget.BlockAttr -> {
                        val targetNode = blockNodes.firstOrNull { it.index == activeColorTarget.nodeIndex }
                        if (targetNode != null) {
                            applyBlockMutation { xml ->
                                SvgBlockTools.setBlockAttribute(
                                    xml = xml,
                                    node = targetNode,
                                    attrName = activeColorTarget.attrName,
                                    newValue = chosenHex
                                )
                            }
                        }
                    }
                }
                colorPickerTarget = null
            },
            onDismiss = { colorPickerTarget = null }
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            preferences = preferences,
            onUpdatePreferences = onUpdatePreferences,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showLayersSheet && activeTab != null) {
        LayersSheet(
            layers = layers,
            metrics = metrics,
            viewBoxLabel = lastValidViewBox.label,
            onFormatXml = {
                val cur = latestActiveTab ?: return@LayersSheet
                val formatted = SvgValidator.format(
                    source = cur.textFieldValue.text,
                    minify = false,
                    indentWidth = latestPreferences.tabWidth,
                    useNativeEngine = latestPreferences.useNativeCppEngine
                )
                latestOnUpdateTab(
                    cur.applyEdit(TextFieldValue(text = formatted, selection = TextRange(0)))
                )
                showLayersSheet = false
            },
            onMinifyXml = {
                val cur = latestActiveTab ?: return@LayersSheet
                val minified = SvgValidator.format(
                    source = cur.textFieldValue.text,
                    minify = true,
                    indentWidth = latestPreferences.tabWidth,
                    useNativeEngine = latestPreferences.useNativeCppEngine
                )
                latestOnUpdateTab(
                    cur.applyEdit(TextFieldValue(text = minified, selection = TextRange(0)))
                )
                showLayersSheet = false
            },
            onToggleComment = {
                val cur = latestActiveTab ?: return@LayersSheet
                latestOnUpdateTab(
                    cur.applyEdit(SvgCodeTools.toggleCommentSelection(cur.textFieldValue))
                )
                showLayersSheet = false
            },
            onCleanCopy = {
                val cur = latestActiveTab ?: return@LayersSheet
                val clean = SvgValidator.cleanCopy(
                    source = cur.textFieldValue.text,
                    indentWidth = latestPreferences.tabWidth,
                    useNativeEngine = latestPreferences.useNativeCppEngine
                )
                onCopyText(clean, "Copia limpia copiada al portapapeles")
                showLayersSheet = false
            },
            onInsertSnippet = { snippet ->
                insertAtCaret(snippet.code)
                showLayersSheet = false
            },
            onOpenTemplates = {
                showLayersSheet = false
                showNewDialog = true
            },
            onOpenFindReplace = {
                showLayersSheet = false
                showFindReplace = true
            },
            onOpenColorPicker = {
                showLayersSheet = false
                openColorPickerAtCursor()
            },
            onCopyAll = {
                val cur = latestActiveTab ?: return@LayersSheet
                onCopyText(cur.textFieldValue.text, "SVG copiado al portapapeles")
                showLayersSheet = false
            },
            onSelectLayer = { node ->
                showLayersSheet = false
                editorMode = EditorViewMode.CODE
                jumpToLineAndCol(node.startLine)
            },
            onToggleVisibility = { node ->
                val cur = latestActiveTab ?: return@LayersSheet
                val updated = SvgBlockTools.setBlockAttribute(
                    xml = cur.textFieldValue.text,
                    node = node,
                    attrName = "display",
                    newValue = if (node.hidden) "" else "none"
                )
                val caret = cur.textFieldValue.selection.start.coerceAtMost(updated.length)
                latestOnUpdateTab(cur.applyEdit(TextFieldValue(updated, TextRange(caret))))
            },
            onDuplicateLayer = { node ->
                val cur = latestActiveTab ?: return@LayersSheet
                val updated = if (node.parentIndex >= 0) {
                    SvgBlockTools.duplicateBlock(cur.textFieldValue.text, node)
                } else {
                    cur.textFieldValue.text
                }
                val caret = cur.textFieldValue.selection.start.coerceAtMost(updated.length)
                latestOnUpdateTab(cur.applyEdit(TextFieldValue(updated, TextRange(caret))))
            },
            onShiftLayer = { node, dx, dy ->
                val cur = latestActiveTab ?: return@LayersSheet
                val updated = SvgCodeTools.shiftLayerCoordinates(cur.textFieldValue.text, node, dx, dy)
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

    val activeCreateTarget = createSvgTarget
    if (activeCreateTarget != null) {
        val targetUri = activeCreateTarget.parentUri ?: rootUri
        val existingNamesLower = remember(workspaceFiles, targetUri) {
            workspaceFiles
                .filter { targetUri == null || it.parentUri == targetUri }
                .map { it.name.lowercase() }
                .toSet()
        }
        val suggestedStem = remember(existingNamesLower) {
            SvgTemplates.suggestDefaultSvgStem(existingNamesLower)
        }
        CreateSvgDialog(
            targetFolderLabel = activeCreateTarget.label,
            initialStem = suggestedStem,
            onConfirm = { fileName, initialContent, initialCursorOffset ->
                createSvgTarget = null
                pendingNewTabFocus = true
                scope.launch { drawerState.close() }
                onCreateFileInFolder(fileName, initialContent, initialCursorOffset, targetUri)
            },
            onDismiss = { createSvgTarget = null }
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
                text = "Los archivos .svg y subcarpetas se leerán y guardarán directamente dentro de esa carpeta. Las preferencias y pestañas abiertas se conservan aparte.",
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
    folderPath: String?,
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
            if (!folderPath.isNullOrBlank()) {
                Text(
                    text = folderPath,
                    color = GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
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
