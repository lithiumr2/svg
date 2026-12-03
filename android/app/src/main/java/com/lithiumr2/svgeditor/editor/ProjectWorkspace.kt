package com.lithiumr2.svgeditor.editor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit

data class WorkspaceSvgFile(
    val documentUri: Uri,
    val name: String,
    val sizeBytes: Long
)

// Gestiona la carpeta raíz seleccionada mediante Storage Access Framework (SAF)
// usando consultas directas con DocumentsContract para evitar dependencias extra.
class ProjectWorkspace(private val context: Context) {

    private val prefs = context.getSharedPreferences("svg_ide_workspace", Context.MODE_PRIVATE)

    fun getSavedTreeUri(): Uri? {
        val raw = prefs.getString(KEY_TREE_URI, null) ?: return null
        val uri = Uri.parse(raw)
        val hasPerm = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission
        }
        return if (hasPerm) uri else null
    }

    fun persistTreeUri(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        prefs.edit { putString(KEY_TREE_URI, treeUri.toString()) }
    }

    fun queryFolderName(treeUri: Uri): String {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return context.contentResolver.query(
            docUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: treeUri.lastPathSegment?.substringAfterLast(':') ?: "Proyecto"
    }

    fun listSvgFiles(treeUri: Uri): List<WorkspaceSvgFile> {
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        val result = ArrayList<WorkspaceSvgFile>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx)
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    val size = cursor.getLong(sizeIdx)
                    if (mime != DocumentsContract.Document.MIME_TYPE_DIR &&
                        name.endsWith(".svg", ignoreCase = true)
                    ) {
                        val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        result.add(WorkspaceSvgFile(fileUri, name, size))
                    }
                }
            }
        }
        return result.sortedBy { it.name.lowercase() }
    }

    fun createSvgFile(treeUri: Uri, rawName: String, initialContent: String): WorkspaceSvgFile? {
        val safeName = if (rawName.endsWith(".svg", ignoreCase = true)) {
            rawName.trim()
        } else {
            "${rawName.trim()}.svg"
        }
        if (safeName == ".svg") return null

        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        val createdUri = runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                "image/svg+xml",
                safeName
            )
        }.getOrNull() ?: return null

        writeText(createdUri, initialContent)
        return WorkspaceSvgFile(createdUri, safeName, initialContent.length.toLong())
    }

    fun readText(uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
    }

    fun writeText(uri: Uri, content: String): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use {
                it.write(content)
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        private const val KEY_TREE_URI = "persisted_tree_uri"
    }
}
