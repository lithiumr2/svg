package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lithiumr2.svgeditor.editor.SvgColorUtils
import com.lithiumr2.svgeditor.ui.theme.GrayPalette
import kotlin.math.roundToInt

// Selector de color sobrio en escala de grises con interruptor explícito para canal alfa (#RRGGBBAA).
// Si el interruptor está desactivado, garantiza siempre salida de 6 dígitos (#RRGGBB).
@Composable
fun ColorPickerDialog(
    initialHex: String,
    projectPalette: List<String>,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val initialNormalized = remember(initialHex) {
        SvgColorUtils.normalizeToRgbaHex(initialHex) ?: "#E0E0E0FF"
    }
    val initialHasAlpha = remember(initialHex, initialNormalized) {
        val clean = initialHex.trim().removePrefix("#")
        clean.length == 8 && !initialNormalized.endsWith("FF")
    }

    // Estado fuente único en HSVA: al mover el cuadro SV, el matiz o el alfa,
    // actualizamos tanto `hsva` como el campo de texto `hexInput` de forma sincronizada.
    var hsva by remember(initialNormalized) { mutableStateOf(SvgColorUtils.hexToHsva(initialNormalized)) }
    var includeAlpha by remember(initialHasAlpha) { mutableStateOf(initialHasAlpha) }
    var hexInput by remember(initialNormalized, initialHasAlpha) {
        mutableStateOf(SvgColorUtils.hsvaToHex(SvgColorUtils.hexToHsva(initialNormalized), initialHasAlpha))
    }

    val currentOutputHex = remember(hsva, includeAlpha) {
        SvgColorUtils.hsvaToHex(hsva, includeAlpha)
    }
    val previewColor = remember(currentOutputHex) {
        SvgColorUtils.parseComposeColor(currentOutputHex) ?: GrayPalette.TextPrimary
    }
    val oldColor = remember(initialNormalized) {
        SvgColorUtils.parseComposeColor(initialNormalized) ?: GrayPalette.TextMuted
    }

    fun updateFromHsva(next: SvgColorUtils.HsvaColor, nextIncludeAlpha: Boolean = includeAlpha) {
        hsva = next
        includeAlpha = nextIncludeAlpha
        hexInput = SvgColorUtils.hsvaToHex(next, nextIncludeAlpha)
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.Border, RoundedCornerShape(4.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Cabecera con comparación Anterior vs Nuevo sobre trama de transparencia
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Selector de color",
                    color = GrayPalette.TextBright,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CheckerSwatch(color = oldColor, modifier = Modifier.size(22.dp))
                    Text(
                        text = "→",
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                    CheckerSwatch(color = previewColor, modifier = Modifier.size(22.dp))
                }
            }

            // Área 2D Saturación (horizontal) x Brillo/Valor (vertical)
            val huePureColor = remember(hsva.hue) {
                Color.hsv(hsva.hue.coerceIn(0f, 360f), 1f, 1f)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .pointerInput(hsva.hue, hsva.alpha, includeAlpha) {
                        detectTapGestures { pos ->
                            val s = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val v = 1f - (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            updateFromHsva(hsva.copy(saturation = s, value = v))
                        }
                    }
                    .pointerInput(hsva.hue, hsva.alpha, includeAlpha) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val s = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val v = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            updateFromHsva(hsva.copy(saturation = s, value = v))
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(Color.White, huePureColor))
                    )
                    drawRect(
                        brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
                    )
                    val cx = hsva.saturation * size.width
                    val cy = (1f - hsva.value) * size.height
                    drawCircle(
                        color = Color.Black,
                        radius = 7.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 5.5.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }

            // Barra de matiz (Hue 0°..360°)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .pointerInput(hsva.saturation, hsva.value, hsva.alpha, includeAlpha) {
                        detectTapGestures { pos ->
                            val h = ((pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                            updateFromHsva(hsva.copy(hue = h))
                        }
                    }
                    .pointerInput(hsva.saturation, hsva.value, hsva.alpha, includeAlpha) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val h = ((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                            updateFromHsva(hsva.copy(hue = h))
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val spectrum = listOf(
                        Color.Red,
                        Color.Yellow,
                        Color.Green,
                        Color.Cyan,
                        Color.Blue,
                        Color.Magenta,
                        Color.Red
                    )
                    drawRect(brush = Brush.horizontalGradient(spectrum))
                    val x = (hsva.hue / 360f).coerceIn(0f, 1f) * size.width
                    drawLine(
                        color = Color.White,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 2.5.dp.toPx()
                    )
                }
            }

            // Interruptor explícito de canal alfa (#RRGGBBAA vs #RRGGBB)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
                    .clickable {
                        val nextAlphaMode = !includeAlpha
                        val nextAlpha = if (nextAlphaMode) hsva.alpha else 1f
                        updateFromHsva(hsva.copy(alpha = nextAlpha), nextAlphaMode)
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Incluir canal alfa (#RRGGBBAA)",
                        color = GrayPalette.TextPrimary,
                        fontSize = 11.5.sp
                    )
                    Text(
                        text = if (includeAlpha) {
                            "Salida 8 dígitos · opacidad ${(hsva.alpha * 100).roundToInt()}%"
                        } else {
                            "Salida sólida 6 dígitos (#RRGGBB)"
                        },
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .background(
                            if (includeAlpha) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                            RoundedCornerShape(3.dp)
                        )
                        .border(
                            1.dp,
                            if (includeAlpha) GrayPalette.TextPrimary else GrayPalette.Border,
                            RoundedCornerShape(3.dp)
                        )
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (includeAlpha) "ON" else "OFF",
                        color = if (includeAlpha) GrayPalette.BgRoot else GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Barra de opacidad visible solo cuando el canal alfa está activado explícitamente
            if (includeAlpha) {
                val opaqueColor = remember(hsva.hue, hsva.saturation, hsva.value) {
                    Color.hsv(hsva.hue.coerceIn(0f, 360f), hsva.saturation, hsva.value)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .pointerInput(hsva.hue, hsva.saturation, hsva.value) {
                            detectTapGestures { pos ->
                                val a = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                updateFromHsva(hsva.copy(alpha = a), true)
                            }
                        }
                        .pointerInput(hsva.hue, hsva.saturation, hsva.value) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val a = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                updateFromHsva(hsva.copy(alpha = a), true)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCheckerPattern()
                        drawRect(
                            brush = Brush.horizontalGradient(listOf(Color.Transparent, opaqueColor))
                        )
                        val x = hsva.alpha.coerceIn(0f, 1f) * size.width
                        drawLine(
                            color = Color.White,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 2.5.dp.toPx()
                        )
                    }
                }
            }

            // Campo editable de código Hex + formato resultante
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "HEX",
                    color = GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
                BasicTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val cleaned = raw.uppercase().filter {
                            it == '#' || it in '0'..'9' || it in 'A'..'F'
                        }.take(9)
                        hexInput = cleaned
                        val digits = cleaned.removePrefix("#")
                        if (digits.length == 3 || digits.length == 6 || digits.length == 8) {
                            val norm = SvgColorUtils.normalizeToRgbaHex(cleaned)
                            if (norm != null) {
                                hsva = SvgColorUtils.hexToHsva(norm)
                                if (digits.length == 8) {
                                    includeAlpha = true
                                }
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = GrayPalette.TextBright,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    ),
                    cursorBrush = SolidColor(GrayPalette.TextBright),
                    modifier = Modifier
                        .weight(1f)
                        .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }

            // Fila rápida de colores usados en el archivo y carpeta
            if (projectPalette.isNotEmpty()) {
                HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "COLORES DEL ARCHIVO / CARPETA",
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        projectPalette.forEach { hexItem ->
                            val swatchColor = SvgColorUtils.parseComposeColor(hexItem) ?: return@forEach
                            val itemHasAlpha = hexItem.removePrefix("#").length == 8 &&
                                !hexItem.uppercase().endsWith("FF")
                            Row(
                                modifier = Modifier
                                    .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                                    .clickable {
                                        val nextAlphaMode = includeAlpha || itemHasAlpha
                                        val nextHsva = SvgColorUtils.hexToHsva(hexItem)
                                        updateFromHsva(
                                            if (nextAlphaMode) nextHsva else nextHsva.copy(alpha = 1f),
                                            nextAlphaMode
                                        )
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                CheckerSwatch(color = swatchColor, modifier = Modifier.size(13.dp))
                                Text(
                                    text = hexItem,
                                    color = GrayPalette.TextSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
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
                    Text(text = "Cancelar", color = GrayPalette.TextPrimary, fontSize = 12.sp)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .background(GrayPalette.TextPrimary, RoundedCornerShape(3.dp))
                        .clickable { onApply(currentOutputHex) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aplicar $currentOutputHex",
                        color = GrayPalette.BgRoot,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun CheckerSwatch(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .border(1.dp, GrayPalette.Border, RoundedCornerShape(2.dp))
    ) {
        drawCheckerPattern()
        drawRect(color = color)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCheckerPattern() {
    val cell = 4.dp.toPx().coerceAtLeast(3f)
    val cols = (size.width / cell).toInt() + 1
    val rows = (size.height / cell).toInt() + 1
    val c1 = Color(0xFF2B2B2B)
    val c2 = Color(0xFF474747)
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            drawRect(
                color = if ((r + c) % 2 == 0) c1 else c2,
                topLeft = Offset(c * cell, r * cell),
                size = androidx.compose.ui.geometry.Size(cell, cell)
            )
        }
    }
}
