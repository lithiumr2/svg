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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.view.WindowCompat
import com.lithiumr2.svgeditor.editor.SvgTemplates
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
                // rememberSaveable + TextFieldValue.Saver protege el código y la selección
                // ante rotaciones o recreaciones del sistema mientras se edita.
                var fileName by rememberSaveable { mutableStateOf(SvgTemplates.DEFAULT_FILE_NAME) }
                var isDirty by rememberSaveable { mutableStateOf(false) }
                var activeUriString by rememberSaveable { mutableStateOf<String?>(null) }
                var codeState by rememberSaveable(stateSaver = TextFieldValue.Saver) {
                    mutableStateOf(
                        TextFieldValue(
                            text = SvgTemplates.STARTER_TEMPLATE,
                            selection = TextRange(0)
                        )
                    )
                }

                val openLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        val content = readTextFromUri(uri)
                        if (content != null) {
                            activeUriString = uri.toString()
                            fileName = queryDisplayName(uri) ?: "imported.svg"
                            codeState = TextFieldValue(content, TextRange(0))
                            isDirty = false
                        }
                    }
                }

                val createLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("image/svg+xml")
                ) { uri ->
                    if (uri != null) {
                        if (writeTextToUri(uri, codeState.text)) {
                            activeUriString = uri.toString()
                            fileName = queryDisplayName(uri) ?: fileName
                            isDirty = false
                        }
                    }
                }

                SvgEditorScreen(
                    fileName = fileName,
                    isDirty = isDirty,
                    codeState = codeState,
                    onCodeChange = { next ->
                        if (next.text != codeState.text) {
                            isDirty = true
                        }
                        codeState = next
                    },
                    onApplyTemplate = { preset ->
                        activeUriString = null
                        fileName = SvgTemplates.DEFAULT_FILE_NAME
                        codeState = TextFieldValue(
                            text = preset.code,
                            selection = TextRange(0)
                        )
                        isDirty = false
                    },
                    onOpenFile = {
                        openLauncher.launch(arrayOf("image/svg+xml", "text/xml", "application/xml", "*/*"))
                    },
                    onSaveFile = {
                        val currentUri = activeUriString?.let { Uri.parse(it) }
                        if (currentUri != null && writeTextToUri(currentUri, codeState.text)) {
                            isDirty = false
                        } else {
                            createLauncher.launch(fileName)
                        }
                    },
                    onCopyCode = {
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("SVG Code", codeState.text))
                    }
                )
            }
        }
    }

    private fun readTextFromUri(uri: Uri): String? {
        return runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
    }

    private fun writeTextToUri(uri: Uri, content: String): Boolean {
        return runCatching {
            contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use {
                it.write(content)
            }
            true
        }.getOrDefault(false)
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
