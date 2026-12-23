package com.lithiumr2.svgeditor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.view.WindowCompat
import com.lithiumr2.svgeditor.editor.CachedTabState
import com.lithiumr2.svgeditor.editor.ColorPalette
import com.lithiumr2.svgeditor.editor.EditorPreferences
import com.lithiumr2.svgeditor.editor.FolderSessionCache
import com.lithiumr2.svgeditor.editor.PrivateAppState
import com.lithiumr2.svgeditor.editor.PrivateSessionStore
import com.lithiumr2.svgeditor.editor.ProjectWorkspace
import com.lithiumr2.svgeditor.editor.SvgColorUtils
import com.lithiumr2.svgeditor.editor.SvgPaletteParser
import com.lithiumr2.svgeditor.editor.SvgTabDocument
import com.lithiumr2.svgeditor.editor.SvgTemplates
import com.lithiumr2.svgeditor.editor.WorkspaceFolderNode
import com.lithiumr2.svgeditor.editor.WorkspacePaletteFile
import com.lithiumr2.svgeditor.editor.WorkspaceSvgFile
import com.lithiumr2.svgeditor.editor.WorkspaceTreeSnapshot
import com.lithiumr2.svgeditor.ui.SvgEditorScreen
import com.lithiumr2.svgeditor.ui.theme.SvgEditorTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    // Ámbito dedicado a E/S (SAF + caché privada en filesDir) y mutex para serializar escrituras.
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateSaveDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val saveMutex = Mutex()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(0xFF0F0F0F.toInt()),
            navigationBarStyle = SystemBarStyle.dark(0xFF0F0F0F.toInt())
        )

        setContent {
            SvgEditorTheme {
                val workspace = remember { ProjectWorkspace(applicationContext) }
                val sessionStore = remember { PrivateSessionStore(applicationContext) }
                val clipboard = remember {
                    getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                }

                var isInitializing by remember { mutableStateOf(true) }
                var privateState by remember { mutableStateOf(PrivateAppState()) }
                var folderUri by remember { mutableStateOf<Uri?>(null) }
                var rootDocUri by remember { mutableStateOf<Uri?>(null) }
                var folderName by remember { mutableStateOf<String?>(null) }
                var folderPath by remember { mutableStateOf<String?>(null) }
                var folderNotice by remember { mutableStateOf<String?>(null) }
                var workspaceFolders by remember { mutableStateOf<List<WorkspaceFolderNode>>(emptyList()) }
                var workspaceFiles by remember { mutableStateOf<List<WorkspaceSvgFile>>(emptyList()) }
                var workspaceColors by remember { mutableStateOf<List<String>>(emptyList()) }
                var workspacePalettes by remember { mutableStateOf<List<ColorPalette>>(emptyList()) }
                var expandedFolderUris by remember { mutableStateOf<Set<String>>(emptySet()) }

                var tabs by remember { mutableStateOf<List<SvgTabDocument>>(emptyList()) }
                var activeTabId by remember { mutableStateOf<String?>(null) }
                var isSaving by remember { mutableStateOf(false) }
                var saveErrorNotice by remember { mutableStateOf<String?>(null) }
                var statusNotice by remember { mutableStateOf<String?>(null) }

                val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

                // Limpia avisos breves de estado tras unos segundos sin afectar el código abierto.
                LaunchedEffect(statusNotice) {
                    if (statusNotice != null) {
                        delay(2600L)
                        statusNotice = null
                    }
                }

                fun persistPrivateStateAsync(nextState: PrivateAppState) {
                    privateState = nextState
                    ioScope.launch(stateSaveDispatcher) {
                        sessionStore.save(nextState)
                    }
                }

                // Sincroniza en filesDir únicamente referencias URI, subcarpetas expandidas y líneas plegadas.
                // Nunca guarda contenido SVG ni el historial Undo/Redo en disco.
                fun syncFolderSessionCache(
                    targetFolder: Uri?,
                    nextTabs: List<SvgTabDocument>,
                    nextActiveId: String?,
                    nextExpandedFolders: Set<String> = expandedFolderUris
                ) {
                    val folderKey = targetFolder?.toString() ?: return
                    val activeUriStr = nextTabs.firstOrNull { it.id == nextActiveId }?.fileUri?.toString()
                        ?: nextTabs.firstOrNull()?.fileUri?.toString()
                    val cachedTabs = nextTabs.mapNotNull { tab ->
                        val uriStr = tab.fileUri?.toString() ?: return@mapNotNull null
                        CachedTabState(uriString = uriStr, foldedLines = tab.foldedLines)
                    }
                    val updatedSessions = privateState.sessionsByFolder.toMutableMap()
                    updatedSessions[folderKey] = FolderSessionCache(
                        openTabs = cachedTabs,
                        activeFileUri = activeUriStr,
                        expandedFolderUris = nextExpandedFolders
                    )
                    persistPrivateStateAsync(
                        privateState.copy(
                            activeFolderUri = folderKey,
                            sessionsByFolder = updatedSessions
                        )
                    )
                }

                // Escanea colores hexadecimales únicos de la carpeta en Dispatchers.IO para el selector rápido.
                fun collectWorkspacePalette(files: List<WorkspaceSvgFile>): List<String> {
                    val unique = LinkedHashMap<String, String>()
                    for (entry in files.take(60)) {
                        val content = workspace.readText(entry.documentUri) ?: continue
                        val spans = SvgColorUtils.scanHexColors(content)
                        for (span in spans) {
                            val compact = SvgColorUtils.toCompactDisplayHex(span.normalizedRgbaHex)
                            val key = compact.lowercase()
                            if (!unique.containsKey(key)) {
                                unique[key] = compact
                                if (unique.size >= 24) return unique.values.toList()
                            }
                        }
                    }
                    return unique.values.toList()
                }

                // Lee y analiza archivos de paleta detectados dentro de la carpeta SAF (.pallete, .gpl, .pal, .tres, .aco, .ase, etc.).
                fun collectWorkspacePalettes(paletteFiles: List<WorkspacePaletteFile>): List<ColorPalette> {
                    return paletteFiles.mapNotNull { entry ->
                        val bytes = workspace.readBytes(entry.documentUri) ?: return@mapNotNull null
                        SvgPaletteParser.parseBytes(
                            id = "ws:${entry.documentUri}",
                            fileName = entry.name,
                            bytes = bytes,
                            source = "workspace",
                            relativePath = entry.relativePath
                        )
                    }
                }

                fun refreshWorkspacePaletteAsync(files: List<WorkspaceSvgFile>) {
                    ioScope.launch {
                        val palette = collectWorkspacePalette(files)
                        withContext(Dispatchers.Main) {
                            workspaceColors = palette
                        }
                    }
                }

                fun applySnapshot(snapshot: WorkspaceTreeSnapshot) {
                    rootDocUri = snapshot.rootUri
                    workspaceFolders = snapshot.folders
                    workspaceFiles = snapshot.files
                }

                fun handleRevokedFolder(reason: String) {
                    folderUri = null
                    rootDocUri = null
                    folderName = null
                    folderPath = null
                    workspaceFolders = emptyList()
                    workspaceFiles = emptyList()
                    workspaceColors = emptyList()
                    workspacePalettes = emptyList()
                    expandedFolderUris = emptySet()
                    tabs = emptyList()
                    activeTabId = null
                    saveErrorNotice = null
                    statusNotice = null
                    folderNotice = reason
                    persistPrivateStateAsync(privateState.copy(activeFolderUri = null))
                }

                // Escanea recursivamente la carpeta SAF y restaura las pestañas cacheadas de esa carpeta.
                fun loadFolderAndRestoreSession(treeUri: Uri, cachedState: PrivateAppState) {
                    ioScope.launch {
                        if (!workspace.isFolderAccessible(treeUri)) {
                            withContext(Dispatchers.Main) {
                                isInitializing = false
                                handleRevokedFolder(
                                    "Permiso revocado o carpeta eliminada. Elige una carpeta de trabajo."
                                )
                            }
                            return@launch
                        }

                        val name = workspace.queryFolderName(treeUri)
                        val displayPath = workspace.describeTreePath(treeUri)
                        val snapshot = workspace.scanWorkspaceTree(treeUri)
                        if (snapshot == null) {
                            withContext(Dispatchers.Main) {
                                isInitializing = false
                                handleRevokedFolder("No se pudo leer la carpeta seleccionada.")
                            }
                            return@launch
                        }

                        val filesByUri = snapshot.files.associateBy { it.documentUri.toString() }
                        val session = cachedState.sessionsByFolder[treeUri.toString()]
                        val restoredTabs = ArrayList<SvgTabDocument>()

                        if (session != null) {
                            for (cached in session.openTabs) {
                                val fileEntry = filesByUri[cached.uriString] ?: continue
                                val content = workspace.readText(fileEntry.documentUri) ?: continue
                                restoredTabs.add(
                                    SvgTabDocument(
                                        title = fileEntry.name,
                                        relativePath = fileEntry.relativePath,
                                        fileUri = fileEntry.documentUri,
                                        textFieldValue = TextFieldValue(content, TextRange(0)),
                                        lastSavedText = content,
                                        lastKnownDiskModified = fileEntry.lastModified,
                                        foldedLines = cached.foldedLines
                                    )
                                )
                            }
                        }

                        val validFolderUris = snapshot.folders.map { it.documentUri.toString() }.toSet()
                        val cachedExpanded = session?.expandedFolderUris
                            ?.filterTo(LinkedHashSet()) { validFolderUris.contains(it) }
                        val restoredExpanded = when {
                            cachedExpanded != null && cachedExpanded.isNotEmpty() -> cachedExpanded
                            session == null && snapshot.folders.size <= 30 -> validFolderUris
                            else -> cachedExpanded ?: emptySet()
                        }
                        val restoredActiveId = restoredTabs.firstOrNull {
                            it.fileUri?.toString() == session?.activeFileUri
                        }?.id ?: restoredTabs.firstOrNull()?.id
                        val palette = collectWorkspacePalette(snapshot.files)
                        val loadedPalettes = collectWorkspacePalettes(snapshot.palettes)

                        withContext(Dispatchers.Main) {
                            folderUri = treeUri
                            folderName = name
                            folderPath = displayPath
                            folderNotice = null
                            applySnapshot(snapshot)
                            workspaceColors = palette
                            workspacePalettes = loadedPalettes
                            expandedFolderUris = restoredExpanded
                            tabs = restoredTabs
                            activeTabId = restoredActiveId
                            isInitializing = false
                            syncFolderSessionCache(treeUri, restoredTabs, restoredActiveId, restoredExpanded)
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    val loaded = withContext(Dispatchers.IO) { sessionStore.load() }
                    privateState = loaded
                    val savedUriStr = loaded.activeFolderUri
                    if (savedUriStr == null) {
                        isInitializing = false
                    } else {
                        loadFolderAndRestoreSession(Uri.parse(savedUriStr), loaded)
                    }
                }

                // Al volver a la app o refrescar el árbol, recarga automáticamente archivos modificados en disco
                // (comparando contra lastSavedText para no pisar ediciones locales mientras el disco no haya cambiado).
                fun refreshFolderAndSyncExternal() {
                    val tree = folderUri ?: return
                    val currentTabsSnapshot = tabs
                    ioScope.launch {
                        val snapshot = workspace.scanWorkspaceTree(tree)
                        if (snapshot == null) {
                            withContext(Dispatchers.Main) {
                                handleRevokedFolder("Se perdió el acceso a la carpeta seleccionada.")
                            }
                            return@launch
                        }
                        val filesByUri = snapshot.files.associateBy { it.documentUri.toString() }
                        val removedTabIds = HashSet<String>()
                        val reloadedFromDisk = HashMap<String, Pair<String, Long>>()
                        val baselineSynced = HashMap<String, Pair<String, Long>>()

                        for (tab in currentTabsSnapshot) {
                            val uriStr = tab.fileUri?.toString() ?: continue
                            val entry = filesByUri[uriStr]
                            if (entry == null || !workspace.isDocumentReadable(entry.documentUri)) {
                                removedTabIds.add(tab.id)
                                continue
                            }
                            val diskText = workspace.readText(entry.documentUri) ?: continue
                            if (diskText != tab.lastSavedText) {
                                if (diskText == tab.textFieldValue.text) {
                                    baselineSynced[tab.id] = diskText to entry.lastModified
                                } else {
                                    reloadedFromDisk[tab.id] = diskText to entry.lastModified
                                }
                            }
                        }

                        val palette = collectWorkspacePalette(snapshot.files)
                        val loadedPalettes = collectWorkspacePalettes(snapshot.palettes)

                        withContext(Dispatchers.Main) {
                            applySnapshot(snapshot)
                            workspaceColors = palette
                            workspacePalettes = loadedPalettes
                            if (removedTabIds.isNotEmpty() ||
                                reloadedFromDisk.isNotEmpty() ||
                                baselineSynced.isNotEmpty()
                            ) {
                                val nextTabs = tabs.mapNotNull { tab ->
                                    when {
                                        removedTabIds.contains(tab.id) -> null
                                        reloadedFromDisk.containsKey(tab.id) -> {
                                            val (diskText, mod) = reloadedFromDisk.getValue(tab.id)
                                            tab.syncExternalDiskUpdate(diskText, mod)
                                        }
                                        baselineSynced.containsKey(tab.id) -> {
                                            val (diskText, mod) = baselineSynced.getValue(tab.id)
                                            tab.markSaved(diskText, mod)
                                        }
                                        else -> tab
                                    }
                                }
                                tabs = nextTabs
                                val nextActive = if (nextTabs.any { it.id == activeTabId }) {
                                    activeTabId
                                } else {
                                    nextTabs.firstOrNull()?.id
                                }
                                activeTabId = nextActive
                                syncFolderSessionCache(tree, nextTabs, nextActive)
                                if (reloadedFromDisk.isNotEmpty()) {
                                    statusNotice = "Archivo recargado por cambio externo en disco"
                                } else if (removedTabIds.isNotEmpty()) {
                                    statusNotice = "Se cerró un archivo eliminado fuera de la app"
                                }
                            }
                        }
                    }
                }

                // Escribe en Dispatchers.IO sin reiniciar ni modificar TextFieldValue/selección del usuario.
                fun flushTabsToDisk(targetTabs: List<SvgTabDocument>) {
                    val tree = folderUri ?: return
                    val dirtySnapshots = targetTabs.mapNotNull { tab ->
                        val uri = tab.fileUri
                        if (uri != null && tab.isDirty) {
                            Triple(tab.id, uri, tab.textFieldValue.text)
                        } else {
                            null
                        }
                    }
                    if (dirtySnapshots.isEmpty()) return

                    isSaving = true
                    ioScope.launch {
                        saveMutex.withLock {
                            if (!workspace.isFolderAccessible(tree)) {
                                withContext(Dispatchers.Main) {
                                    isSaving = false
                                    handleRevokedFolder(
                                        "Permiso de carpeta revocado. Selecciona nuevamente la carpeta."
                                    )
                                }
                                return@withLock
                            }

                            val savedSnapshots = HashMap<String, Pair<String, Long>>()
                            var hadWriteError = false
                            for ((tabId, uri, textSnapshot) in dirtySnapshots) {
                                if (workspace.writeText(uri, textSnapshot)) {
                                    val mod = workspace.queryLastModified(uri)
                                    savedSnapshots[tabId] = textSnapshot to mod
                                } else {
                                    hadWriteError = true
                                }
                            }

                            val refreshed = workspace.scanWorkspaceTree(tree)
                            withContext(Dispatchers.Main) {
                                isSaving = false
                                if (refreshed == null) {
                                    handleRevokedFolder("La carpeta ya no está disponible.")
                                    return@withContext
                                }
                                applySnapshot(refreshed)
                                refreshWorkspacePaletteAsync(refreshed.files)
                                if (savedSnapshots.isNotEmpty()) {
                                    tabs = tabs.map { cur ->
                                        val saved = savedSnapshots[cur.id]
                                        if (saved != null) cur.markSaved(saved.first, saved.second) else cur
                                    }
                                }
                                saveErrorNotice = if (hadWriteError) {
                                    "Error al escribir en la carpeta"
                                } else {
                                    null
                                }
                            }
                        }
                    }
                }

                fun updateTab(updated: SvgTabDocument) {
                    val prevFolds = tabs.firstOrNull { it.id == updated.id }?.foldedLines
                    val nextTabs = tabs.map { if (it.id == updated.id) updated else it }
                    tabs = nextTabs
                    if (prevFolds != updated.foldedLines) {
                        syncFolderSessionCache(folderUri, nextTabs, activeTabId)
                    }
                }

                val folderPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { pickedUri ->
                    if (pickedUri != null) {
                        val previousTabs = tabs
                        flushTabsToDisk(previousTabs)
                        workspace.persistTreePermission(pickedUri)
                        loadFolderAndRestoreSession(pickedUri, privateState)
                    }
                }

                val importPaletteLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { pickedUri ->
                    if (pickedUri != null) {
                        ioScope.launch {
                            val displayName = workspace.queryDisplayName(pickedUri) ?: "paleta.pallete"
                            val bytes = workspace.readBytes(pickedUri)
                            val parsed = if (bytes != null) {
                                SvgPaletteParser.parseBytes(
                                    id = "imp:${displayName.lowercase()}:${System.currentTimeMillis()}",
                                    fileName = displayName,
                                    bytes = bytes,
                                    source = "imported"
                                )
                            } else {
                                null
                            }
                            withContext(Dispatchers.Main) {
                                if (parsed == null) {
                                    statusNotice = "No se reconocieron colores en $displayName"
                                } else {
                                    val nextImported = privateState.importedPalettes.filterNot {
                                        it.name.equals(parsed.name, ignoreCase = true) &&
                                            it.formatLabel == parsed.formatLabel
                                    } + parsed
                                    persistPrivateStateAsync(
                                        privateState.copy(
                                            importedPalettes = nextImported,
                                            selectedPaletteId = parsed.id
                                        )
                                    )
                                    statusNotice = "Paleta cargada: ${parsed.name} (${parsed.colors.size})"
                                }
                            }
                        }
                    }
                }

                val allPalettes = remember(workspacePalettes, privateState.importedPalettes) {
                    workspacePalettes + privateState.importedPalettes
                }

                SvgEditorScreen(
                    isInitializing = isInitializing,
                    hasFolder = folderUri != null,
                    folderName = folderName,
                    folderPath = folderPath,
                    rootUri = rootDocUri,
                    folderNotice = folderNotice,
                    workspaceFolders = workspaceFolders,
                    workspaceFiles = workspaceFiles,
                    workspaceColors = workspaceColors,
                    palettes = allPalettes,
                    selectedPaletteId = privateState.selectedPaletteId,
                    expandedFolderUris = expandedFolderUris,
                    tabs = tabs,
                    activeTab = activeTab,
                    preferences = privateState.preferences,
                    isSaving = isSaving,
                    saveErrorNotice = saveErrorNotice,
                    statusNotice = statusNotice,
                    // No fija folderUri inicial para que "Cambiar" permita navegar libremente a otra ruta (p. ej. Documents/... vs raíz)
                    onSelectFolder = { folderPickerLauncher.launch(null) },
                    onRefreshFolder = { refreshFolderAndSyncExternal() },
                    onToggleFolderExpanded = { dirUriStr ->
                        val nextExpanded = if (expandedFolderUris.contains(dirUriStr)) {
                            expandedFolderUris - dirUriStr
                        } else {
                            expandedFolderUris + dirUriStr
                        }
                        expandedFolderUris = nextExpanded
                        syncFolderSessionCache(folderUri, tabs, activeTabId, nextExpanded)
                    },
                    onSetExpandedFolders = { nextExpanded ->
                        expandedFolderUris = nextExpanded
                        syncFolderSessionCache(folderUri, tabs, activeTabId, nextExpanded)
                    },
                    onCreateFileInFolder = { preferredName, initialContent, initialCursorOffset, targetParentUri ->
                        val tree = folderUri ?: return@SvgEditorScreen
                        ioScope.launch {
                            val created = workspace.createUniqueSvgFile(
                                treeUri = tree,
                                preferredName = preferredName,
                                initialContent = initialContent,
                                targetParentUri = targetParentUri
                            )
                            val refreshed = workspace.scanWorkspaceTree(tree)
                            withContext(Dispatchers.Main) {
                                if (refreshed == null) {
                                    handleRevokedFolder("La carpeta dejó de estar disponible.")
                                    return@withContext
                                }
                                applySnapshot(refreshed)
                                if (created != null) {
                                    val nextExpanded = if (targetParentUri != null && targetParentUri != refreshed.rootUri) {
                                        expandedFolderUris + targetParentUri.toString()
                                    } else {
                                        expandedFolderUris
                                    }
                                    expandedFolderUris = nextExpanded
                                    val safeCaret = initialCursorOffset.coerceIn(0, initialContent.length)
                                    val newTab = SvgTabDocument(
                                        title = created.name,
                                        relativePath = created.relativePath,
                                        fileUri = created.documentUri,
                                        textFieldValue = TextFieldValue(
                                            initialContent,
                                            TextRange(safeCaret)
                                        ),
                                        lastSavedText = initialContent,
                                        lastKnownDiskModified = created.lastModified
                                    )
                                    val nextTabs = tabs + newTab
                                    tabs = nextTabs
                                    activeTabId = newTab.id
                                    syncFolderSessionCache(tree, nextTabs, newTab.id, nextExpanded)
                                }
                            }
                        }
                    },
                    onCreateSubfolder = { name, parentUri ->
                        val tree = folderUri ?: return@SvgEditorScreen
                        ioScope.launch {
                            val created = workspace.createSubfolder(
                                treeUri = tree,
                                preferredName = name,
                                parentDocUri = parentUri
                            )
                            val refreshed = workspace.scanWorkspaceTree(tree)
                            withContext(Dispatchers.Main) {
                                if (refreshed == null) {
                                    handleRevokedFolder("La carpeta dejó de estar disponible.")
                                    return@withContext
                                }
                                applySnapshot(refreshed)
                                if (created != null) {
                                    val nextExpanded = buildSet {
                                        addAll(expandedFolderUris)
                                        if (parentUri != null && parentUri != refreshed.rootUri) {
                                            add(parentUri.toString())
                                        }
                                        add(created.documentUri.toString())
                                    }
                                    expandedFolderUris = nextExpanded
                                    syncFolderSessionCache(tree, tabs, activeTabId, nextExpanded)
                                    statusNotice = "Subcarpeta creada: ${created.name}"
                                }
                            }
                        }
                    },
                    onRenameItem = { targetUri, newName, isDirectory ->
                        val tree = folderUri ?: return@SvgEditorScreen
                        val oldRelPathByTabId = tabs.associate { it.id to it.relativePath }
                        val oldFolderRelPath = workspaceFolders
                            .firstOrNull { it.documentUri == targetUri }?.relativePath
                        ioScope.launch {
                            val renamedUri = workspace.renameDocument(targetUri, newName, isDirectory)
                            val refreshed = workspace.scanWorkspaceTree(tree)
                            withContext(Dispatchers.Main) {
                                if (refreshed == null) {
                                    handleRevokedFolder("La carpeta dejó de estar disponible.")
                                    return@withContext
                                }
                                applySnapshot(refreshed)
                                if (renamedUri == null) {
                                    statusNotice = "No se pudo renombrar el elemento"
                                    return@withContext
                                }
                                val filesByUri = refreshed.files.associateBy { it.documentUri.toString() }
                                val filesByRelPath = refreshed.files.associateBy { it.relativePath }
                                val sanitizedFolderName = newName.trim().replace('/', '_')
                                val newFolderRelPath = if (oldFolderRelPath != null) {
                                    val prefix = oldFolderRelPath.substringBeforeLast('/', "")
                                    if (prefix.isEmpty()) sanitizedFolderName else "$prefix/$sanitizedFolderName"
                                } else {
                                    null
                                }

                                val nextTabs = tabs.map { tab ->
                                    if (!isDirectory && tab.fileUri == targetUri) {
                                        val entry = filesByUri[renamedUri.toString()]
                                        tab.copy(
                                            fileUri = renamedUri,
                                            title = entry?.name ?: tab.title,
                                            relativePath = entry?.relativePath ?: tab.relativePath
                                        )
                                    } else if (isDirectory && oldFolderRelPath != null && newFolderRelPath != null) {
                                        val oldRel = oldRelPathByTabId[tab.id] ?: tab.relativePath
                                        val remappedRel = if (oldRel.startsWith("$oldFolderRelPath/")) {
                                            newFolderRelPath + oldRel.removePrefix(oldFolderRelPath)
                                        } else {
                                            oldRel
                                        }
                                        val entry = filesByRelPath[remappedRel]
                                            ?: tab.fileUri?.toString()?.let { filesByUri[it] }
                                        if (entry != null) {
                                            tab.copy(
                                                fileUri = entry.documentUri,
                                                title = entry.name,
                                                relativePath = entry.relativePath
                                            )
                                        } else {
                                            tab
                                        }
                                    } else {
                                        tab
                                    }
                                }
                                tabs = nextTabs
                                syncFolderSessionCache(tree, nextTabs, activeTabId)
                                statusNotice = "Elemento renombrado"
                            }
                        }
                    },
                    onDuplicateFile = { sourceFile ->
                        val tree = folderUri ?: return@SvgEditorScreen
                        ioScope.launch {
                            val copied = workspace.duplicateSvgFile(tree, sourceFile)
                            val refreshed = workspace.scanWorkspaceTree(tree)
                            withContext(Dispatchers.Main) {
                                if (refreshed == null) {
                                    handleRevokedFolder("La carpeta dejó de estar disponible.")
                                    return@withContext
                                }
                                applySnapshot(refreshed)
                                if (copied != null) {
                                    statusNotice = "Duplicado como ${copied.name}"
                                }
                            }
                        }
                    },
                    onMoveItem = { sourceUri, sourceParentUri, targetParentUri, displayName, isDirectory ->
                        val tree = folderUri ?: return@SvgEditorScreen
                        val oldFolderRelPath = workspaceFolders
                            .firstOrNull { it.documentUri == sourceUri }?.relativePath
                        val targetFolderRelPath = workspaceFolders
                            .firstOrNull { it.documentUri == targetParentUri }?.relativePath ?: ""
                        ioScope.launch {
                            val movedUri = workspace.moveDocument(
                                treeUri = tree,
                                sourceUri = sourceUri,
                                sourceParentUri = sourceParentUri,
                                targetParentUri = targetParentUri,
                                displayName = displayName,
                                isDirectory = isDirectory
                            )
                            val refreshed = workspace.scanWorkspaceTree(tree)
                            withContext(Dispatchers.Main) {
                                if (refreshed == null) {
                                    handleRevokedFolder("La carpeta dejó de estar disponible.")
                                    return@withContext
                                }
                                applySnapshot(refreshed)
                                if (movedUri == null) {
                                    statusNotice = "Este almacenamiento no permite mover la carpeta"
                                    return@withContext
                                }
                                val filesByUri = refreshed.files.associateBy { it.documentUri.toString() }
                                val filesByRelPath = refreshed.files.associateBy { it.relativePath }
                                val nextExpanded = if (targetParentUri != refreshed.rootUri) {
                                    expandedFolderUris + targetParentUri.toString()
                                } else {
                                    expandedFolderUris
                                }
                                expandedFolderUris = nextExpanded

                                val nextTabs = tabs.map { tab ->
                                    if (!isDirectory && tab.fileUri == sourceUri) {
                                        val entry = filesByUri[movedUri.toString()]
                                        tab.copy(
                                            fileUri = movedUri,
                                            title = entry?.name ?: tab.title,
                                            relativePath = entry?.relativePath ?: tab.relativePath
                                        )
                                    } else if (isDirectory && oldFolderRelPath != null) {
                                        val folderBase = if (targetFolderRelPath.isEmpty()) {
                                            displayName
                                        } else {
                                            "$targetFolderRelPath/$displayName"
                                        }
                                        val remappedRel = if (tab.relativePath.startsWith("$oldFolderRelPath/")) {
                                            folderBase + tab.relativePath.removePrefix(oldFolderRelPath)
                                        } else {
                                            tab.relativePath
                                        }
                                        val entry = filesByRelPath[remappedRel]
                                            ?: tab.fileUri?.toString()?.let { filesByUri[it] }
                                        if (entry != null) {
                                            tab.copy(
                                                fileUri = entry.documentUri,
                                                title = entry.name,
                                                relativePath = entry.relativePath
                                            )
                                        } else {
                                            tab
                                        }
                                    } else {
                                        tab
                                    }
                                }
                                tabs = nextTabs
                                syncFolderSessionCache(tree, nextTabs, activeTabId, nextExpanded)
                                statusNotice = "Elemento movido"
                            }
                        }
                    },
                    onDeleteItem = { targetUri, _ ->
                        val tree = folderUri ?: return@SvgEditorScreen
                        ioScope.launch {
                            val ok = workspace.deleteDocument(targetUri)
                            val refreshed = workspace.scanWorkspaceTree(tree)
                            withContext(Dispatchers.Main) {
                                if (refreshed == null) {
                                    handleRevokedFolder("La carpeta dejó de estar disponible.")
                                    return@withContext
                                }
                                applySnapshot(refreshed)
                                val survivingUris = refreshed.files.map { it.documentUri.toString() }.toSet()
                                val remainingTabs = tabs.filter { tab ->
                                    val u = tab.fileUri?.toString()
                                    u != null && survivingUris.contains(u)
                                }
                                val nextActive = if (remainingTabs.any { it.id == activeTabId }) {
                                    activeTabId
                                } else {
                                    remainingTabs.firstOrNull()?.id
                                }
                                tabs = remainingTabs
                                activeTabId = nextActive
                                syncFolderSessionCache(tree, remainingTabs, nextActive)
                                statusNotice = if (ok) "Eliminado de la carpeta" else "No se pudo eliminar"
                            }
                        }
                    },
                    onOpenWorkspaceFile = { file ->
                        val tree = folderUri ?: return@SvgEditorScreen
                        val existing = tabs.firstOrNull { it.fileUri == file.documentUri }
                        if (existing != null) {
                            activeTabId = existing.id
                            syncFolderSessionCache(tree, tabs, existing.id)
                            return@SvgEditorScreen
                        }
                        ioScope.launch {
                            val content = workspace.readText(file.documentUri)
                            withContext(Dispatchers.Main) {
                                if (content == null) {
                                    refreshFolderAndSyncExternal()
                                    return@withContext
                                }
                                val opened = SvgTabDocument(
                                    title = file.name,
                                    relativePath = file.relativePath,
                                    fileUri = file.documentUri,
                                    textFieldValue = TextFieldValue(content, TextRange(0)),
                                    lastSavedText = content,
                                    lastKnownDiskModified = file.lastModified
                                )
                                val nextTabs = tabs + opened
                                tabs = nextTabs
                                activeTabId = opened.id
                                syncFolderSessionCache(tree, nextTabs, opened.id)
                            }
                        }
                    },
                    onSelectTab = { id ->
                        activeTabId = id
                        syncFolderSessionCache(folderUri, tabs, id)
                    },
                    onCloseTab = { id ->
                        val closing = tabs.firstOrNull { it.id == id }
                        if (closing != null && closing.isDirty) {
                            flushTabsToDisk(listOf(closing))
                        }
                        val idx = tabs.indexOfFirst { it.id == id }
                        val remaining = tabs.filterNot { it.id == id }
                        val nextActiveId = if (activeTabId == id) {
                            remaining.getOrNull(idx.coerceAtMost(remaining.lastIndex))?.id
                        } else {
                            activeTabId
                        }
                        tabs = remaining
                        activeTabId = nextActiveId
                        syncFolderSessionCache(folderUri, remaining, nextActiveId)
                    },
                    onUpdateActiveTab = ::updateTab,
                    onApplyTemplate = { preset ->
                        val cur = activeTab ?: return@SvgEditorScreen
                        updateTab(
                            cur.copy(foldedLines = emptySet())
                                .applyEdit(TextFieldValue(preset.code, TextRange(0)))
                        )
                    },
                    onSaveActiveTab = {
                        activeTab?.let { cur -> flushTabsToDisk(listOf(cur)) }
                    },
                    onFlushAutosave = {
                        flushTabsToDisk(tabs)
                    },
                    onRefreshOnResume = {
                        refreshFolderAndSyncExternal()
                    },
                    onCopyText = { text, notice ->
                        clipboard.setPrimaryClip(ClipData.newPlainText("SVG Code", text))
                        statusNotice = notice
                    },
                    onUpdatePreferences = { nextPrefs: EditorPreferences ->
                        persistPrivateStateAsync(privateState.copy(preferences = nextPrefs))
                    },
                    onSelectPalette = { palId ->
                        persistPrivateStateAsync(privateState.copy(selectedPaletteId = palId))
                        if (palId != null) {
                            allPalettes.firstOrNull { it.id == palId }?.let { pal ->
                                statusNotice = "Paleta activa: ${pal.name} (${pal.colors.size})"
                            }
                        }
                    },
                    onImportPalette = {
                        importPaletteLauncher.launch(arrayOf("*/*"))
                    },
                    onRemoveImportedPalette = { palId ->
                        val nextImported = privateState.importedPalettes.filterNot { it.id == palId }
                        val nextSelected = if (privateState.selectedPaletteId == palId) {
                            null
                        } else {
                            privateState.selectedPaletteId
                        }
                        persistPrivateStateAsync(
                            privateState.copy(
                                importedPalettes = nextImported,
                                selectedPaletteId = nextSelected
                            )
                        )
                    },
                    onSavePaletteFile = { stem, colors ->
                        val tree = folderUri ?: return@SvgEditorScreen
                        ioScope.launch {
                            val content = SvgPaletteParser.formatAsPalleteText(colors, stem)
                            val saved = workspace.createOrUpdatePaletteFile(tree, stem, content)
                            val refreshed = workspace.scanWorkspaceTree(tree)
                            val loadedPalettes = refreshed?.let { collectWorkspacePalettes(it.palettes) }
                            withContext(Dispatchers.Main) {
                                if (refreshed != null) {
                                    applySnapshot(refreshed)
                                }
                                if (loadedPalettes != null) {
                                    workspacePalettes = loadedPalettes
                                }
                                if (saved != null) {
                                    val newId = "ws:${saved.documentUri}"
                                    persistPrivateStateAsync(privateState.copy(selectedPaletteId = newId))
                                    statusNotice = "Paleta guardada: ${saved.name}"
                                } else {
                                    statusNotice = "No se pudo guardar .pallete en la carpeta"
                                }
                            }
                        }
                    },
                    onUpdatePaletteColors = { palId, rawColors ->
                        val cleanColors = rawColors.mapNotNull { hex ->
                            SvgColorUtils.normalizeToRgbaHex(hex)?.let {
                                SvgColorUtils.toCompactDisplayHex(it)
                            }
                        }.distinctBy { it.lowercase() }

                        if (palId.startsWith("ws:")) {
                            val targetPal = workspacePalettes.firstOrNull { it.id == palId } ?: return@SvgEditorScreen
                            val docUri = Uri.parse(palId.removePrefix("ws:"))
                            val tree = folderUri
                            ioScope.launch {
                                if (SvgPaletteParser.isEditableTextFormat(targetPal.formatLabel)) {
                                    val content = SvgPaletteParser.formatForPaletteFile(
                                        cleanColors,
                                        targetPal.name,
                                        targetPal.formatLabel
                                    )
                                    val ok = workspace.writeText(docUri, content)
                                    withContext(Dispatchers.Main) {
                                        if (ok) {
                                            workspacePalettes = workspacePalettes.map { p ->
                                                if (p.id == palId) p.copy(colors = cleanColors) else p
                                            }
                                            statusNotice = "Paleta actualizada (${cleanColors.size})"
                                        } else {
                                            statusNotice = "No se pudo guardar la paleta"
                                        }
                                    }
                                } else if (tree != null) {
                                    // Formatos binarios/Godot (.aco, .ase, .tres) se guardan como copia .pallete editable
                                    val content = SvgPaletteParser.formatAsPalleteText(cleanColors, targetPal.name)
                                    val saved = workspace.createOrUpdatePaletteFile(tree, targetPal.name, content)
                                    val refreshed = workspace.scanWorkspaceTree(tree)
                                    val loadedPalettes = refreshed?.let { collectWorkspacePalettes(it.palettes) }
                                    withContext(Dispatchers.Main) {
                                        if (refreshed != null) applySnapshot(refreshed)
                                        if (loadedPalettes != null) workspacePalettes = loadedPalettes
                                        if (saved != null) {
                                            val newId = "ws:${saved.documentUri}"
                                            persistPrivateStateAsync(privateState.copy(selectedPaletteId = newId))
                                            statusNotice = "Copia editable: ${saved.name}"
                                        } else {
                                            statusNotice = "No se pudo crear copia .pallete"
                                        }
                                    }
                                }
                            }
                        } else {
                            val nextImported = privateState.importedPalettes.map { p ->
                                if (p.id == palId) p.copy(colors = cleanColors) else p
                            }
                            persistPrivateStateAsync(privateState.copy(importedPalettes = nextImported))
                            statusNotice = "Paleta actualizada (${cleanColors.size})"
                        }
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        ioScope.cancel()
        super.onDestroy()
    }
}
