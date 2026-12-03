package com.lithiumr2.svgeditor.editor

import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.util.UUID

// Cada pestaña conserva de forma aislada su URI, contenido, historial Undo/Redo
// y líneas plegadas para que alternar archivos no pierda contexto ni historial.
data class SvgTabDocument(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val fileUri: Uri? = null,
    val textFieldValue: TextFieldValue,
    val lastSavedText: String,
    val undoStack: List<TextFieldValue> = emptyList(),
    val redoStack: List<TextFieldValue> = emptyList(),
    val foldedLines: Set<Int> = emptySet()
) {
    val isDirty: Boolean
        get() = textFieldValue.text != lastSavedText

    fun canUndo(): Boolean = undoStack.isNotEmpty()
    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun applyEdit(next: TextFieldValue, nextFoldedLines: Set<Int>? = null): SvgTabDocument {
        val resolvedFolds = nextFoldedLines ?: foldedLines
        if (next.text == textFieldValue.text) {
            return copy(textFieldValue = next, foldedLines = resolvedFolds)
        }
        val nextUndo = (undoStack + textFieldValue).takeLast(60)
        return copy(
            textFieldValue = next,
            undoStack = nextUndo,
            redoStack = emptyList(),
            foldedLines = resolvedFolds
        )
    }

    fun undo(): SvgTabDocument {
        if (undoStack.isEmpty()) return this
        val prev = undoStack.last()
        return copy(
            textFieldValue = prev,
            undoStack = undoStack.dropLast(1),
            redoStack = (redoStack + textFieldValue).takeLast(60)
        )
    }

    fun redo(): SvgTabDocument {
        if (redoStack.isEmpty()) return this
        val next = redoStack.last()
        return copy(
            textFieldValue = next,
            undoStack = (undoStack + textFieldValue).takeLast(60),
            redoStack = redoStack.dropLast(1)
        )
    }

    fun toggleFold(startLine: Int): SvgTabDocument {
        val nextFolds = if (foldedLines.contains(startLine)) {
            foldedLines - startLine
        } else {
            foldedLines + startLine
        }
        return copy(foldedLines = nextFolds)
    }

    fun expandFolds(lines: Set<Int>): SvgTabDocument {
        if (lines.isEmpty()) return this
        return copy(foldedLines = foldedLines - lines)
    }

    companion object {
        fun starter(): SvgTabDocument = SvgTabDocument(
            title = SvgTemplates.DEFAULT_FILE_NAME,
            fileUri = null,
            textFieldValue = TextFieldValue(
                text = SvgTemplates.STARTER_TEMPLATE,
                selection = TextRange(0)
            ),
            lastSavedText = SvgTemplates.STARTER_TEMPLATE
        )
    }
}
