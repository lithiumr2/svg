package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lithiumr2.svgeditor.editor.HexColorSpan
import com.lithiumr2.svgeditor.editor.SvgColorUtils
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

data class SvgShortcut(
    val label: String,
    val snippet: String,
    val cursorOffsetFromEnd: Int = 0
)

// Barra táctil inferior ordenada por frecuencia: Tab configurable (2/4 espacios), símbolos y primitivas.
fun buildSvgShortcuts(tabWidth: Int): List<SvgShortcut> {
    val spaces = " ".repeat(if (tabWidth == 4) 4 else 2)
    return listOf(
        SvgShortcut("Tab", spaces),
        SvgShortcut("<", "<"),
        SvgShortcut(">", ">"),
        SvgShortcut("/>", "/>"),
        SvgShortcut("/", "/"),
        SvgShortcut("=", "="),
        SvgShortcut("\"", "\""),
        SvgShortcut("#", "#"),
        SvgShortcut("<g>", "<g>\n$spaces\n</g>", 5),
        SvgShortcut("<rect />", "<rect x=\"\" y=\"\" width=\"\" height=\"\" />", 28),
        SvgShortcut("<circle />", "<circle cx=\"\" cy=\"\" r=\"\" />", 16),
        SvgShortcut("<path d=\"\" />", "<path d=\"\" />", 4),
        SvgShortcut("cx=\"\"", "cx=\"\"", 1),
        SvgShortcut("cy=\"\"", "cy=\"\"", 1),
        SvgShortcut("r=\"\"", "r=\"\"", 1),
        SvgShortcut("#region", "<!-- #region Nombre -->\n\n<!-- #endregion -->", 19)
    )
}

// Dock táctil de dos tiras sobre el teclado:
// - Fila superior: movimiento de cursor, atajos de selección, duplicar línea, muestra de color y Buscar.
// - Fila inferior: símbolos frecuentes y primitivas SVG.
// Todos los controles usan Box clicable sin foco para no cerrar el teclado suave ni perder el cursor.
@Composable
fun ShortcutKeyboardBar(
    tabWidth: Int,
    activeHexAtCursor: HexColorSpan?,
    isFindOpen: Boolean,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onSelectWord: () -> Unit,
    onSelectLine: () -> Unit,
    onExpandSelection: () -> Unit,
    onDuplicateLine: () -> Unit,
    onPickColor: () -> Unit,
    onToggleFind: () -> Unit,
    onInsert: (SvgShortcut) -> Unit,
    modifier: Modifier = Modifier
) {
    val shortcuts = remember(tabWidth) { buildSvgShortcuts(tabWidth) }
    val activeSwatchColor: Color? = remember(activeHexAtCursor) {
        activeHexAtCursor?.let { SvgColorUtils.parseComposeColor(it.normalizedRgbaHex) }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(GrayPalette.BgSurface)
    ) {
        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

        // Tira superior de cursor y selección táctil
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(GrayPalette.BgRoot),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item("left") { TouchUtilityKey(label = "←", onClick = onMoveLeft) }
            item("down") { TouchUtilityKey(label = "↓", onClick = onMoveDown) }
            item("up") { TouchUtilityKey(label = "↑", onClick = onMoveUp) }
            item("right") { TouchUtilityKey(label = "→", onClick = onMoveRight) }

            item("word") { TouchUtilityKey(label = "Palabra", onClick = onSelectWord) }
            item("line") { TouchUtilityKey(label = "Línea", onClick = onSelectLine) }
            item("expand") { TouchUtilityKey(label = "Expandir", onClick = onExpandSelection) }
            item("dup") { TouchUtilityKey(label = "Dup", onClick = onDuplicateLine) }

            item("color") {
                Row(
                    modifier = Modifier
                        .height(27.dp)
                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .clickable(onClick = onPickColor)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (activeSwatchColor != null) {
                        CheckerSwatch(color = activeSwatchColor, modifier = Modifier.size(12.dp))
                        Text(
                            text = activeHexAtCursor!!.raw,
                            color = GrayPalette.TextBright,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = "Color",
                            color = GrayPalette.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            item("find") {
                TouchUtilityKey(
                    label = "Buscar",
                    active = isFindOpen,
                    onClick = onToggleFind
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

        // Tira inferior de inserción rápida
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(GrayPalette.BgSurface),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(shortcuts) { shortcut ->
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .clickable { onInsert(shortcut) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = shortcut.label,
                        color = GrayPalette.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun TouchUtilityKey(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(27.dp)
            .background(
                if (active) GrayPalette.TextPrimary else GrayPalette.BgElevated,
                RoundedCornerShape(3.dp)
            )
            .border(
                1.dp,
                if (active) GrayPalette.TextPrimary else GrayPalette.Border,
                RoundedCornerShape(3.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) GrayPalette.BgRoot else GrayPalette.TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            maxLines = 1
        )
    }
}
