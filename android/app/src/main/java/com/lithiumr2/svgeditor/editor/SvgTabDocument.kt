package com.lithiumr2.svgeditor.editor

import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.util.UUID

// Cada pestaña mantiene en memoria el documento activo, su URI dentro de la carpeta SAF,
// las líneas plegadas y un historial Undo/Redo acotado (máximo 75 pasos) que nunca se guarda en disco.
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

    // Registra una edición en el historial en RAM y actualiza opcionalmente las líneas plegadas de forma atómica.
    fun applyEdit(next: TextFieldValue, nextFoldedLines: Set<Int>? = null): SvgTabDocument {
        val resolvedFolds = nextFoldedLines ?: foldedLines
        if (next.text == textFieldValue.text) {
            return copy(textFieldValue = next, foldedLines = resolvedFolds)
        }
        val nextUndo = (undoStack + textFieldValue).takeLast(MAX_UNDO_STEPS)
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
            redoStack = (redoStack + textFieldValue).takeLast(MAX_UNDO_STEPS)
        )
    }

    fun redo(): SvgTabDocument {
        if (redoStack.isEmpty()) return this
        val next = redoStack.last()
        return copy(
            textFieldValue = next,
            undoStack = (undoStack + textFieldValue).takeLast(MAX_UNDO_STEPS),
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

    // Si el archivo cambió fuera de la app en la carpeta, sincroniza el texto de disco
    // y limpia Undo/Redo en memoria para evitar deshacer contra un estado obsoleto.
    fun syncExternalDiskUpdate(diskContent: String): SvgTabDocument {
        return copy(
            textFieldValue = TextFieldValue(text = diskContent, selection = TextRange(0)),
            lastSavedText = diskContent,
            undoStack = emptyList(),
            redoStack = emptyList(),
            foldedLines = emptySet()
        )
    }

    companion object {
        const val MAX_UNDO_STEPS = 75
    }
}
