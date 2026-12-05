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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lithiumr2.svgeditor.editor.SvgLayerNode
import com.lithiumr2.svgeditor.editor.SvgMetrics
import com.lithiumr2.svgeditor.editor.SvgTemplates
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

// Hoja inferior de Herramientas y Capas: agrupa utilidades rápidas XML (Formatear, Minificar,
// Comentar, Copia limpia, Snippets estructurales, Plantillas) y árbol jerárquico con desplazamiento (dx, dy).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersSheet(
    layers: List<SvgLayerNode>,
    metrics: SvgMetrics,
    viewBoxLabel: String,
    onFormatXml: () -> Unit,
    onMinifyXml: () -> Unit,
    onToggleComment: () -> Unit,
    onCleanCopy: () -> Unit,
    onInsertSnippet: (SvgTemplates.StructuralSnippet) -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenFindReplace: () -> Unit,
    onOpenColorPicker: () -> Unit,
    onCopyAll: () -> Unit,
    onSelectLayer: (SvgLayerNode) -> Unit,
    onToggleVisibility: (SvgLayerNode) -> Unit,
    onDuplicateLayer: (SvgLayerNode) -> Unit,
    onShiftLayer: (SvgLayerNode, Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSnippetsPicker by remember { mutableStateOf(false) }
    var shiftTargetNode by remember { mutableStateOf<SvgLayerNode?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GrayPalette.BgSurface,
        contentColor = GrayPalette.TextPrimary,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(bottom = 16.dp)
        ) {
            // Fila 1 de utilidades XML
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgRoot)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolButton(label = "Formatear", modifier = Modifier.weight(1f), onClick = onFormatXml)
                    ToolButton(label = "Minificar", modifier = Modifier.weight(1f), onClick = onMinifyXml)
                    ToolButton(label = "Comentar", modifier = Modifier.weight(1f), onClick = onToggleComment)
                    ToolButton(label = "Copia limpia", modifier = Modifier.weight(1f), onClick = onCleanCopy)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolButton(
                        label = if (showSnippetsPicker) "Ocultar" else "Snippets",
                        active = showSnippetsPicker,
                        modifier = Modifier.weight(1f),
                        onClick = { showSnippetsPicker = !showSnippetsPicker }
                    )
                    ToolButton(label = "Buscar", modifier = Modifier.weight(1f), onClick = onOpenFindReplace)
                    ToolButton(label = "Color", modifier = Modifier.weight(1f), onClick = onOpenColorPicker)
                    ToolButton(label = "Plantillas", modifier = Modifier.weight(1f), onClick = onOpenTemplates)
                    ToolButton(label = "Copiar", modifier = Modifier.weight(1f), onClick = onCopyAll)
                }
            }
            HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

            if (showSnippetsPicker) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GrayPalette.BgElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "INSERTAR EN CURSOR",
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                    SvgTemplates.STRUCTURAL_SNIPPETS.forEach { snippet ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                                .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                                .clickable { onInsertSnippet(snippet) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = snippet.label,
                                color = GrayPalette.TextBright,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = snippet.subtitle,
                                color = GrayPalette.TextMuted,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Capas SVG (${layers.size})",
                    color = GrayPalette.TextBright,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "viewBox $viewBoxLabel · ${metrics.byteCount}B",
                    color = GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
            HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

            if (layers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sin nodos SVG detectados",
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(layers) { node ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLayer(node) }
                                .padding(
                                    start = (14 + node.depth * 14).dp,
                                    end = 10.dp,
                                    top = 8.dp,
                                    bottom = 8.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "<${node.tag}>",
                                color = if (node.hidden) GrayPalette.TextMuted else GrayPalette.TextBright,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (node.id.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "#${node.id}",
                                    color = GrayPalette.TextSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }

                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "L${node.startLine}",
                                color = GrayPalette.TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )

                            if (node.depth > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                LayerActionIconButton(
                                    icon = EditorIcons.MoveAxes,
                                    desc = "Desplazar (dx, dy)",
                                    tintMuted = false,
                                    onClick = { shiftTargetNode = node }
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                LayerActionIconButton(
                                    icon = if (node.hidden) EditorIcons.EyeOff else EditorIcons.Eye,
                                    desc = "Alternar visibilidad",
                                    tintMuted = node.hidden,
                                    onClick = { onToggleVisibility(node) }
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                LayerActionIconButton(
                                    icon = EditorIcons.Duplicate,
                                    desc = "Duplicar nodo",
                                    tintMuted = false,
                                    onClick = { onDuplicateLayer(node) }
                                )
                            }
                        }
                        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
                    }
                }
            }
        }
    }

    val targetNode = shiftTargetNode
    if (targetNode != null) {
        ShiftCoordinatesDialog(
            node = targetNode,
            onApply = { dx, dy ->
                onShiftLayer(targetNode, dx, dy)
                shiftTargetNode = null
            },
            onDismiss = { shiftTargetNode = null }
        )
    }
}

@Composable
private fun LayerActionIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    tintMuted: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (tintMuted) GrayPalette.TextMuted else GrayPalette.TextPrimary,
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
private fun ShiftCoordinatesDialog(
    node: SvgLayerNode,
    onApply: (Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    var dxText by remember { mutableStateOf("4") }
    var dyText by remember { mutableStateOf("0") }
    val isDirectPrimitive = node.tag.lowercase() in setOf(
        "circle", "ellipse", "rect", "text", "tspan", "use", "image", "line"
    )

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.Border, RoundedCornerShape(4.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Desplazar <${node.tag}>${if (node.id.isNotEmpty()) " #${node.id}" else ""}",
                color = GrayPalette.TextBright,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (isDirectPrimitive) {
                    "Modo: ajusta atributos directos (cx/cy o x/y)."
                } else {
                    "Modo: actualiza transform=\"translate(x, y)\"."
                },
                color = GrayPalette.TextMuted,
                fontSize = 11.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "dx",
                        color = GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                    BasicTextField(
                        value = dxText,
                        onValueChange = { dxText = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = GrayPalette.TextBright,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp
                        ),
                        cursorBrush = SolidColor(GrayPalette.TextBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "dy",
                        color = GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                    BasicTextField(
                        value = dyText,
                        onValueChange = { dyText = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = GrayPalette.TextBright,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp
                        ),
                        cursorBrush = SolidColor(GrayPalette.TextBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            // Pasos rápidos de precisión
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "-X" to Pair(-4f, 0f),
                    "+X" to Pair(4f, 0f),
                    "-Y" to Pair(0f, -4f),
                    "+Y" to Pair(0f, 4f)
                ).forEach { (lbl, vec) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                            .clickable { onApply(vec.first, vec.second) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            color = GrayPalette.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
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
                    Text(
                        text = "Cancelar",
                        color = GrayPalette.TextPrimary,
                        fontSize = 12.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .background(GrayPalette.TextPrimary, RoundedCornerShape(3.dp))
                        .clickable {
                            val dx = dxText.trim().toFloatOrNull() ?: 0f
                            val dy = dyText.trim().toFloatOrNull() ?: 0f
                            onApply(dx, dy)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aplicar",
                        color = GrayPalette.BgRoot,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolButton(
    label: String,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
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
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) GrayPalette.BgRoot else GrayPalette.TextPrimary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
