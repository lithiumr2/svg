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
import com.lithiumr2.svgeditor.editor.EditorPreferences
import com.lithiumr2.svgeditor.editor.FolderSessionCache
import com.lithiumr2.svgeditor.editor.PrivateAppState
import com.lithiumr2.svgeditor.editor.PrivateSessionStore
import com.lithiumr2.svgeditor.editor.ProjectWorkspace
import com.lithiumr2.svgeditor.editor.SvgTabDocument
import com.lithiumr2.svgeditor.editor.SvgTemplates
import com.lithiumr2.svgeditor.editor.WorkspaceSvgFile
import com.lithiumr2.svgeditor.ui.SvgEditorScreen
import com.lithiumr2.svgeditor.ui.theme.SvgEditorTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    // Ámbito dedicado a E/S (SAF + caché privada en filesDir) y mutex para serializar escrituras.
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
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
                var folderName by remember { mutableStateOf<String?>(null) }
                var folderNotice by remember { mutableStateOf<String?>(null) }
                var workspaceFiles by remember { mutableStateOf<List<WorkspaceSvgFile>>(emptyList()) }

                var tabs by remember { mutableStateOf<List<SvgTabDocument>>(emptyList()) }
                var activeTabId by remember { mutableStateOf<String?>(null) }
                var isSaving by remember { mutableStateOf(false) }
                var saveErrorNotice by remember { mutableStateOf<String?>(null) }

                val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

                fun persistPrivateStateAsync(nextState: PrivateAppState) {
                    privateState = nextState
                    ioScope.launch {
                        sessionStore.save(nextState)
                    }
                }

                // Sincroniza en filesDir únicamente referencias URI y líneas plegadas de la carpeta actual
                // (sin contenido SVG ni historial Undo/Redo).
                fun syncFolderSessionCache(
                    targetFolder: Uri?,
                    nextTabs: List<SvgTabDocument>,
                    nextActiveId: String?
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
                        activeFileUri = activeUriStr
                    )
                    persistPrivateStateAsync(
                        privateState.copy(
                            activeFolderUri = folderKey,
                            sessionsByFolder = updatedSessions
                        )
                    )
                }

                fun handleRevokedFolder(reason: String) {
                    folderUri = null
                    folderName = null
                    workspaceFiles = emptyList()
                    tabs = emptyList()
                    activeTabId = null
                    saveErrorNotice = null
                    folderNotice = reason
                    persistPrivateStateAsync(privateState.copy(activeFolderUri = null))
                }

                // Carga la lista real de .svg desde SAF y restaura las pestañas cacheadas de esa carpeta.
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
                        val files = workspace.listSvgFiles(treeUri)
                        if (files == null) {
                            withContext(Dispatchers.Main) {
                                isInitializing = false
                                handleRevokedFolder("No se pudo leer la carpeta seleccionada.")
                            }
                            return@launch
                        }

                        val filesByUri = files.associateBy { it.documentUri.toString() }
                        val session = cachedState.sessionsByFolder[treeUri.toString()]
                        val restoredTabs = ArrayList<SvgTabDocument>()

                        if (session != null) {
                            for (cached in session.openTabs) {
                                val fileEntry = filesByUri[cached.uriString] ?: continue
                                val content = workspace.readText(fileEntry.documentUri) ?: continue
                                restoredTabs.add(
                                    SvgTabDocument(
                                        title = fileEntry.name,
                                        fileUri = fileEntry.documentUri,
                                        textFieldValue = TextFieldValue(content, TextRange(0)),
                                        lastSavedText = content,
                                        foldedLines = cached.foldedLines
                                    )
                                )
                            }
                        }

                        val restoredActiveId = restoredTabs.firstOrNull {
                            it.fileUri?.toString() == session?.activeFileUri
                        }?.id ?: restoredTabs.firstOrNull()?.id

                        withContext(Dispatchers.Main) {
                            folderUri = treeUri
                            folderName = name
                            folderNotice = null
                            workspaceFiles = files
                            tabs = restoredTabs
                            activeTabId = restoredActiveId
                            isInitializing = false
                            syncFolderSessionCache(treeUri, restoredTabs, restoredActiveId)
                        }
                    }
                }

                // Carga inicial única desde filesDir sin bloquear el hilo principal.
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

                // Refresca la lista de archivos y sincroniza cambios externos en disco (limpiando Undo/Redo).
                fun refreshFolderAndSyncExternal() {
                    val tree = folderUri ?: return
                    val currentTabsSnapshot = tabs
                    ioScope.launch {
                        val files = workspace.listSvgFiles(tree)
                        if (files == null) {
                            withContext(Dispatchers.Main) {
                                handleRevokedFolder("Se perdió el acceso a la carpeta seleccionada.")
                            }
                            return@launch
                        }
                        val filesByUri = files.associateBy { it.documentUri.toString() }
                        val diskUpdates = HashMap<String, String?>()
                        for (tab in currentTabsSnapshot) {
                            val uriStr = tab.fileUri?.toString() ?: continue
                            val entry = filesByUri[uriStr]
                            if (entry == null || !workspace.isDocumentReadable(entry.documentUri)) {
                                diskUpdates[tab.id] = null
                            } else if (!tab.isDirty) {
                                val diskText = workspace.readText(entry.documentUri)
                                if (diskText != null && diskText != tab.lastSavedText) {
                                    diskUpdates[tab.id] = diskText
                                }
                            }
                        }

                        withContext(Dispatchers.Main) {
                            workspaceFiles = files
                            if (diskUpdates.isNotEmpty()) {
                                val nextTabs = tabs.mapNotNull { tab ->
                                    if (!diskUpdates.containsKey(tab.id)) {
                                        tab
                                    } else {
                                        val externalText = diskUpdates[tab.id]
                                        if (externalText == null) {
                                            null
                                        } else {
                                            tab.syncExternalDiskUpdate(externalText)
                                        }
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

                            val savedSnapshots = HashMap<String, String>()
                            var hadWriteError = false
                            for ((tabId, uri, textSnapshot) in dirtySnapshots) {
                                if (workspace.writeText(uri, textSnapshot)) {
                                    savedSnapshots[tabId] = textSnapshot
                                } else {
                                    hadWriteError = true
                                }
                            }

                            val refreshedFiles = workspace.listSvgFiles(tree)
                            withContext(Dispatchers.Main) {
                                isSaving = false
                                if (refreshedFiles == null) {
                                    handleRevokedFolder("La carpeta ya no está disponible.")
                                    return@withContext
                                }
                                workspaceFiles = refreshedFiles
                                if (savedSnapshots.isNotEmpty()) {
                                    tabs = tabs.map { cur ->
                                        val written = savedSnapshots[cur.id]
                                        if (written != null) cur.copy(lastSavedText = written) else cur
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

                SvgEditorScreen(
                    isInitializing = isInitializing,
                    hasFolder = folderUri != null,
                    folderName = folderName,
                    folderNotice = folderNotice,
                    workspaceFiles = workspaceFiles,
                    tabs = tabs,
                    activeTab = activeTab,
                    preferences = privateState.preferences,
                    isSaving = isSaving,
                    saveErrorNotice = saveErrorNotice,
                    onSelectFolder = { folderPickerLauncher.launch(folderUri) },
                    onRefreshFolder = { refreshFolderAndSyncExternal() },
                    onCreateFileInFolder = { preferredName ->
                        val tree = folderUri ?: return@SvgEditorScreen
                        ioScope.launch {
                            val created = workspace.createUniqueSvgFile(
                                treeUri = tree,
                                preferredName = preferredName,
                                initialContent = SvgTemplates.STARTER_TEMPLATE
                            )
                            val refreshed = workspace.listSvgFiles(tree)
                            withContext(Dispatchers.Main) {
                                if (refreshed == null) {
                                    handleRevokedFolder("La carpeta dejó de estar disponible.")
                                    return@withContext
                                }
                                workspaceFiles = refreshed
                                if (created != null) {
                                    val newTab = SvgTabDocument(
                                        title = created.name,
                                        fileUri = created.documentUri,
                                        textFieldValue = TextFieldValue(
                                            SvgTemplates.STARTER_TEMPLATE,
                                            TextRange(0)
                                        ),
                                        lastSavedText = SvgTemplates.STARTER_TEMPLATE
                                    )
                                    val nextTabs = tabs + newTab
                                    tabs = nextTabs
                                    activeTabId = newTab.id
                                    syncFolderSessionCache(tree, nextTabs, newTab.id)
                                }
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
                                    fileUri = file.documentUri,
                                    textFieldValue = TextFieldValue(content, TextRange(0)),
                                    lastSavedText = content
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
                    onCopyWholeSvg = {
                        val text = activeTab?.textFieldValue?.text ?: return@SvgEditorScreen
                        clipboard.setPrimaryClip(ClipData.newPlainText("SVG Code", text))
                    },
                    onUpdatePreferences = { nextPrefs: EditorPreferences ->
                        persistPrivateStateAsync(privateState.copy(preferences = nextPrefs))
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
