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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
    SvgShortcut("<", "<"),
    SvgShortcut(">", ">"),
    SvgShortcut("/", "/"),
    SvgShortcut("=", "="),
    SvgShortcut("\"", "\""),
    SvgShortcut("'", "'"),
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
        items(DEFAULT_SVG_SHORTCUTS) { shortcut ->
            Box(
                modifier = Modifier
                    .height(32.dp)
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
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
    }
}
