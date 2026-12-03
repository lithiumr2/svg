package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

data class SvgShortcut(
    val label: String,
    val snippet: String,
    val cursorOffsetFromEnd: Int = 0
)

val DEFAULT_SVG_SHORTCUTS = listOf(
    SvgShortcut("Tab", "  "),
    SvgShortcut("<", "<"),
    SvgShortcut(">", ">"),
    SvgShortcut("/", "/"),
    SvgShortcut("=", "="),
    SvgShortcut("\"", "\""),
    SvgShortcut("'", "'"),
    SvgShortcut("#region", "<!-- #region Nombre -->\n\n<!-- #endregion -->", 22),
    SvgShortcut("<svg viewBox=\"0 0 32 32\">", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 32 32\">\n  \n</svg>", 7),
    SvgShortcut("<rect />", "<rect x=\"\" y=\"\" width=\"\" height=\"\" />", 26),
    SvgShortcut("<circle />", "<circle cx=\"\" cy=\"\" r=\"\" />", 18),
    SvgShortcut("<path d=\"\" />", "<path d=\"\" />", 4),
    SvgShortcut("<g>", "<g>\n  \n</g>", 5),
    SvgShortcut("fill=\"\"", "fill=\"\"", 1),
    SvgShortcut("stroke=\"\"", "stroke=\"\"", 1),
    SvgShortcut("x=\"\"", "x=\"\"", 1),
    SvgShortcut("y=\"\"", "y=\"\"", 1),
    SvgShortcut("width=\"\"", "width=\"\"", 1),
    SvgShortcut("height=\"\"", "height=\"\"", 1)
)

@Composable
fun ShortcutKeyboardBar(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCut: () -> Unit,
    onCopySelection: () -> Unit,
    onPaste: () -> Unit,
    onInsert: (SvgShortcut) -> Unit,
    modifier: Modifier = Modifier
) {
    HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(GrayPalette.BgSurface),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .clickable(enabled = canUndo, onClick = onUndo)
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = EditorIcons.Undo,
                    contentDescription = "Deshacer",
                    tint = if (canUndo) GrayPalette.TextPrimary else GrayPalette.TextMuted,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        item {
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .clickable(enabled = canRedo, onClick = onRedo)
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = EditorIcons.Redo,
                    contentDescription = "Rehacer",
                    tint = if (canRedo) GrayPalette.TextPrimary else GrayPalette.TextMuted,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        item { ShortcutActionChip("Cortar", onCut) }
        item { ShortcutActionChip("Copiar", onCopySelection) }
        item { ShortcutActionChip("Pegar", onPaste) }

        items(DEFAULT_SVG_SHORTCUTS) { shortcut ->
            ShortcutActionChip(shortcut.label) { onInsert(shortcut) }
        }
    }
}

@Composable
private fun ShortcutActionChip(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(32.dp)
            .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = GrayPalette.TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}
