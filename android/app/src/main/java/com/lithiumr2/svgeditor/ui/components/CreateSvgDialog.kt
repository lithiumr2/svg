package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lithiumr2.svgeditor.editor.SvgTemplates
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

private val VIEWBOX_PRESETS = listOf(
    "16×16" to "0 0 16 16",
    "24×24" to "0 0 24 24",
    "32×32" to "0 0 32 32",
    "64×64" to "0 0 64 64",
    "-50..50" to "-50 -50 100 100"
)

// Diálogo sobrio en escala de grises para crear un nuevo archivo .svg.
// Fija ".svg" al final en gris tenue (no borrable) y genera la estructura mínima
// con viewBox, atributos width/height opcionales y el cursor centrado dentro de <svg>.
@Composable
fun CreateSvgDialog(
    targetFolderLabel: String,
    initialStem: String,
    onConfirm: (fileName: String, initialContent: String, initialCursorOffset: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var stemField by remember(initialStem) {
        mutableStateOf(
            TextFieldValue(
                text = initialStem,
                selection = TextRange(0, initialStem.length)
            )
        )
    }
    var viewBoxText by remember { mutableStateOf(SvgTemplates.DEFAULT_VIEWBOX) }
    var widthText by remember { mutableStateOf("") }
    var heightText by remember { mutableStateOf("") }

    val nameFocusRequester = remember { FocusRequester() }
    val finalFileName = remember(stemField.text) {
        SvgTemplates.buildSvgFileName(stemField.text)
    }
    val canCreate = finalFileName.isNotEmpty()

    fun submitIfValid() {
        if (!canCreate) return
        val built = SvgTemplates.buildMinimalSvgDocument(
            viewBox = viewBoxText,
            width = widthText,
            height = heightText
        )
        onConfirm(finalFileName, built.code, built.cursorOffset)
    }

    LaunchedEffect(Unit) {
        runCatching { nameFocusRequester.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.Border, RoundedCornerShape(4.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Nuevo archivo .svg",
                    color = GrayPalette.TextBright,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Destino: $targetFolderLabel",
                    color = GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Campo de nombre con sufijo ".svg" fijo en gris tenue al final
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Nombre",
                    color = GrayPalette.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (stemField.text.isEmpty()) {
                            Text(
                                text = "nombre",
                                color = GrayPalette.TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp
                            )
                        }
                        BasicTextField(
                            value = stemField,
                            onValueChange = { incoming ->
                                val normalized = SvgTemplates.normalizeSvgStem(incoming.text)
                                val clampedSel = TextRange(
                                    incoming.selection.start.coerceIn(0, normalized.length),
                                    incoming.selection.end.coerceIn(0, normalized.length)
                                )
                                stemField = incoming.copy(
                                    text = normalized,
                                    selection = clampedSel
                                )
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = GrayPalette.TextBright,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp
                            ),
                            cursorBrush = SolidColor(GrayPalette.TextBright),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitIfValid() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(nameFocusRequester)
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = ".svg",
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp
                    )
                }
            }

            // viewBox rápido
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "viewBox",
                    color = GrayPalette.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
                GrayMonoField(
                    value = viewBoxText,
                    onValueChange = { viewBoxText = it },
                    placeholder = SvgTemplates.DEFAULT_VIEWBOX
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VIEWBOX_PRESETS.forEach { (label, vbValue) ->
                        val active = viewBoxText.trim() == vbValue
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (active) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                                    RoundedCornerShape(3.dp)
                                )
                                .border(
                                    1.dp,
                                    if (active) GrayPalette.TextPrimary else GrayPalette.BorderSubtle,
                                    RoundedCornerShape(3.dp)
                                )
                                .clickable { viewBoxText = vbValue }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) GrayPalette.BgRoot else GrayPalette.TextSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Dimensiones opcionales width / height (omitidas si quedan vacías)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "width (opcional)",
                        color = GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp
                    )
                    GrayMonoField(
                        value = widthText,
                        onValueChange = { widthText = it },
                        placeholder = "Omitir"
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "height (opcional)",
                        color = GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp
                    )
                    GrayMonoField(
                        value = heightText,
                        onValueChange = { heightText = it },
                        placeholder = "Omitir"
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancelar",
                        color = GrayPalette.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .background(
                            if (canCreate) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                            RoundedCornerShape(3.dp)
                        )
                        .border(
                            1.dp,
                            if (canCreate) GrayPalette.TextPrimary else GrayPalette.BorderSubtle,
                            RoundedCornerShape(3.dp)
                        )
                        .clickable(enabled = canCreate, onClick = ::submitIfValid),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Crear",
                        color = if (canCreate) GrayPalette.BgRoot else GrayPalette.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun GrayMonoField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = GrayPalette.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = GrayPalette.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            ),
            cursorBrush = SolidColor(GrayPalette.TextBright),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
