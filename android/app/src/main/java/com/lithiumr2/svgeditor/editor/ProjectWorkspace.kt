package com.lithiumr2.svgeditor.editor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile

data class WorkspaceSvgFile(
    val documentUri: Uri,
    val name: String,
    val sizeBytes: Long
)

// Gestiona la carpeta seleccionada mediante Android SAF (OpenDocumentTree + DocumentFile),
// validando permisos persistentes reales y ejecutando lecturas/escrituras directas sobre los .svg.
class ProjectWorkspace(private val context: Context) {

    fun persistTreePermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
    }

    // Verifica que el permiso SAF siga vigente y que la carpeta continúe existiendo en el almacenamiento.
    fun isFolderAccessible(treeUri: Uri): Boolean {
        val hasPerm = context.contentResolver.persistedUriPermissions.any {
            it.uri == treeUri && it.isReadPermission && it.isWritePermission
        }
        if (!hasPerm) return false

        val folderDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        return folderDoc != null && folderDoc.exists() && folderDoc.isDirectory && folderDoc.canRead()
    }

    fun queryFolderName(treeUri: Uri): String {
        val folderDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        val docName = folderDoc?.name
        if (!docName.isNullOrBlank()) return docName

        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return runCatching {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: treeUri.lastPathSegment?.substringAfterLast(':') ?: "Carpeta"
    }

    // Devuelve null si la carpeta dejó de existir o si el permiso SAF fue revocado.
    fun listSvgFiles(treeUri: Uri): List<WorkspaceSvgFile>? {
        if (!isFolderAccessible(treeUri)) return null

        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        val result = ArrayList<WorkspaceSvgFile>()
        val queryOk = runCatching {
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
            } != null
        }.getOrDefault(false)

        if (!queryOk) return null
        return result.sortedBy { it.name.lowercase() }
    }

    // Crea un archivo .svg directamente dentro de la carpeta SAF sin colisionar con los existentes.
    fun createUniqueSvgFile(
        treeUri: Uri,
        preferredName: String?,
        initialContent: String
    ): WorkspaceSvgFile? {
        if (!isFolderAccessible(treeUri)) return null
        val folderDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        val existingNames = listSvgFiles(treeUri)?.map { it.name.lowercase() }?.toSet() ?: emptySet()

        val targetName = if (!preferredName.isNullOrBlank()) {
            val trimmed = preferredName.trim()
            val normalized = if (trimmed.endsWith(".svg", ignoreCase = true)) trimmed else "$trimmed.svg"
            if (normalized == ".svg") return null
            deduplicateFileName(normalized, existingNames)
        } else {
            var idx = 1
            while (existingNames.contains("svg_$idx.svg")) {
                idx++
            }
            "svg_$idx.svg"
        }

        val createdDoc = runCatching {
            folderDoc.createFile("image/svg+xml", targetName)
        }.getOrNull() ?: return null

        if (!writeText(createdDoc.uri, initialContent)) {
            return null
        }

        val finalName = createdDoc.name ?: targetName
        return WorkspaceSvgFile(
            documentUri = createdDoc.uri,
            name = finalName,
            sizeBytes = initialContent.toByteArray(Charsets.UTF_8).size.toLong()
        )
    }

    fun isDocumentReadable(uri: Uri): Boolean {
        val doc = runCatching { DocumentFile.fromSingleUri(context, uri) }.getOrNull()
        return doc != null && doc.exists() && doc.canRead()
    }

    fun readText(uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            }
        }.getOrNull()
    }

    // Trunca y escribe el contenido actualizado directamente sobre el archivo SAF existente.
    fun writeText(uri: Uri, content: String): Boolean {
        val modes = listOf("wt", "rwt")
        for (mode in modes) {
            val wrote = runCatching {
                val stream = context.contentResolver.openOutputStream(uri, mode) ?: return@runCatching false
                stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                    writer.write(content)
                    writer.flush()
                }
                true
            }.getOrDefault(false)
            if (wrote) return true
        }
        return false
    }

    private fun deduplicateFileName(baseWithExt: String, existingLower: Set<String>): String {
        if (!existingLower.contains(baseWithExt.lowercase())) return baseWithExt
        val stem = baseWithExt.substringBeforeLast('.')
        var n = 2
        while (existingLower.contains("${stem}_$n.svg".lowercase())) {
            n++
        }
        return "${stem}_$n.svg"
    }
}
