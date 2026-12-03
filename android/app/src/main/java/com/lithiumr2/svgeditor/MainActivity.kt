package com.lithiumr2.svgeditor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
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
import com.lithiumr2.svgeditor.editor.ProjectWorkspace
import com.lithiumr2.svgeditor.editor.SvgTabDocument
import com.lithiumr2.svgeditor.editor.SvgTemplates
import com.lithiumr2.svgeditor.editor.WorkspaceSvgFile
import com.lithiumr2.svgeditor.ui.SvgEditorScreen
import com.lithiumr2.svgeditor.ui.theme.SvgEditorTheme

class MainActivity : ComponentActivity() {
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
                var folderUri by remember { mutableStateOf<Uri?>(workspace.getSavedTreeUri()) }
                var folderName by remember { mutableStateOf<String?>(null) }
                var workspaceFiles by remember { mutableStateOf<List<WorkspaceSvgFile>>(emptyList()) }

                var tabs by remember { mutableStateOf(listOf(SvgTabDocument.starter())) }
                var activeTabId by remember { mutableStateOf(tabs.first().id) }

                val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

                fun refreshFolder(uri: Uri?) {
                    if (uri == null) {
                        folderName = null
                        workspaceFiles = emptyList()
                        return
                    }
                    folderName = workspace.queryFolderName(uri)
                    workspaceFiles = workspace.listSvgFiles(uri)
                }

                LaunchedEffect(folderUri) {
                    refreshFolder(folderUri)
                }

                fun updateTab(updated: SvgTabDocument) {
                    tabs = tabs.map { if (it.id == updated.id) updated else it }
                }

                fun flushDirtyTabs() {
                    var savedAny = false
                    tabs = tabs.map { tab ->
                        val uri = tab.fileUri
                        if (uri != null && tab.isDirty && workspace.writeText(uri, tab.textFieldValue.text)) {
                            savedAny = true
                            tab.copy(lastSavedText = tab.textFieldValue.text)
                        } else {
                            tab
                        }
                    }
                    if (savedAny && folderUri != null) {
                        workspaceFiles = workspace.listSvgFiles(folderUri!!)
                    }
                }

                val folderPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri != null) {
                        workspace.persistTreeUri(uri)
                        folderUri = uri
                    }
                }

                val openSingleLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        val existing = tabs.firstOrNull { it.fileUri == uri }
                        if (existing != null) {
                            activeTabId = existing.id
                            return@rememberLauncherForActivityResult
                        }
                        val content = workspace.readText(uri) ?: return@rememberLauncherForActivityResult
                        val name = queryDisplayName(uri) ?: "imported.svg"
                        val newTab = SvgTabDocument(
                            title = name,
                            fileUri = uri,
                            textFieldValue = TextFieldValue(content, TextRange(0)),
                            lastSavedText = content
                        )
                        tabs = tabs + newTab
                        activeTabId = newTab.id
                    }
                }

                val createDocLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("image/svg+xml")
                ) { uri ->
                    if (uri != null) {
                        val cur = activeTab
                        if (workspace.writeText(uri, cur.textFieldValue.text)) {
                            val name = queryDisplayName(uri) ?: cur.title
                            updateTab(
                                cur.copy(
                                    title = name,
                                    fileUri = uri,
                                    lastSavedText = cur.textFieldValue.text
                                )
                            )
                        }
                    }
                }

                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

                SvgEditorScreen(
                    folderName = folderName,
                    workspaceFiles = workspaceFiles,
                    tabs = tabs,
                    activeTab = activeTab,
                    onSelectFolder = { folderPickerLauncher.launch(folderUri) },
                    onRefreshFolder = { refreshFolder(folderUri) },
                    onCreateFileInFolder = { rawName ->
                        val tree = folderUri ?: return@SvgEditorScreen
                        val created = workspace.createSvgFile(tree, rawName, SvgTemplates.PRESETS[1].code)
                        if (created != null) {
                            refreshFolder(tree)
                            val newTab = SvgTabDocument(
                                title = created.name,
                                fileUri = created.documentUri,
                                textFieldValue = TextFieldValue(SvgTemplates.PRESETS[1].code, TextRange(0)),
                                lastSavedText = SvgTemplates.PRESETS[1].code
                            )
                            tabs = tabs + newTab
                            activeTabId = newTab.id
                        }
                    },
                    onOpenWorkspaceFile = { file ->
                        val existing = tabs.firstOrNull { it.fileUri == file.documentUri }
                        if (existing != null) {
                            activeTabId = existing.id
                        } else {
                            val content = workspace.readText(file.documentUri) ?: return@SvgEditorScreen
                            val opened = SvgTabDocument(
                                title = file.name,
                                fileUri = file.documentUri,
                                textFieldValue = TextFieldValue(content, TextRange(0)),
                                lastSavedText = content
                            )
                            tabs = tabs + opened
                            activeTabId = opened.id
                        }
                    },
                    onSelectTab = { id -> activeTabId = id },
                    onCloseTab = { id ->
                        if (tabs.size <= 1) return@SvgEditorScreen
                        val idx = tabs.indexOfFirst { it.id == id }
                        val remaining = tabs.filterNot { it.id == id }
                        tabs = remaining
                        if (activeTabId == id && remaining.isNotEmpty()) {
                            activeTabId = remaining[idx.coerceAtMost(remaining.lastIndex)].id
                        }
                    },
                    onAddTab = {
                        val nextIdx = tabs.size + 1
                        val preset = SvgTemplates.PRESETS[1].code
                        val added = SvgTabDocument(
                            title = "svg_$nextIdx.svg",
                            fileUri = null,
                            textFieldValue = TextFieldValue(preset, TextRange(0)),
                            lastSavedText = preset
                        )
                        tabs = tabs + added
                        activeTabId = added.id
                    },
                    onUpdateActiveTab = ::updateTab,
                    onApplyTemplate = { preset ->
                        val cur = activeTab
                        updateTab(
                            cur.applyEdit(TextFieldValue(preset.code, TextRange(0)))
                        )
                    },
                    onOpenSingleFile = {
                        openSingleLauncher.launch(arrayOf("image/svg+xml", "text/xml", "application/xml", "*/*"))
                    },
                    onSaveFile = {
                        val cur = activeTab
                        val uri = cur.fileUri
                        if (uri != null && workspace.writeText(uri, cur.textFieldValue.text)) {
                            updateTab(cur.copy(lastSavedText = cur.textFieldValue.text))
                            refreshFolder(folderUri)
                        } else {
                            createDocLauncher.launch(cur.title)
                        }
                    },
                    onFlushAutosave = ::flushDirtyTabs,
                    onCopyWholeSvg = {
                        clipboard.setPrimaryClip(ClipData.newPlainText("SVG Code", activeTab.textFieldValue.text))
                    },
                    onCutSelection = {
                        val tfv = activeTab.textFieldValue
                        val s = tfv.selection.min.coerceIn(0, tfv.text.length)
                        val e = tfv.selection.max.coerceIn(0, tfv.text.length)
                        if (e > s) {
                            clipboard.setPrimaryClip(ClipData.newPlainText("SVG Cut", tfv.text.substring(s, e)))
                            val next = tfv.text.removeRange(s, e)
                            updateTab(activeTab.applyEdit(TextFieldValue(next, TextRange(s))))
                        }
                    },
                    onCopySelection = {
                        val tfv = activeTab.textFieldValue
                        val s = tfv.selection.min.coerceIn(0, tfv.text.length)
                        val e = tfv.selection.max.coerceIn(0, tfv.text.length)
                        val selected = if (e > s) tfv.text.substring(s, e) else tfv.text
                        clipboard.setPrimaryClip(ClipData.newPlainText("SVG Copy", selected))
                    },
                    onPasteAtCursor = {
                        val clip = clipboard.primaryClip
                        val pasted = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
                        if (!pasted.isNullOrEmpty()) {
                            val tfv = activeTab.textFieldValue
                            val s = tfv.selection.min.coerceIn(0, tfv.text.length)
                            val e = tfv.selection.max.coerceIn(0, tfv.text.length)
                            val next = buildString {
                                append(tfv.text.substring(0, s))
                                append(pasted)
                                append(tfv.text.substring(e))
                            }
                            updateTab(activeTab.applyEdit(TextFieldValue(next, TextRange(s + pasted.length))))
                        }
                    }
                )
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }
}
