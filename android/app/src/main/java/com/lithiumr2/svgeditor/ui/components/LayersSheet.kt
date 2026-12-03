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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lithiumr2.svgeditor.editor.SvgLayerNode
import com.lithiumr2.svgeditor.editor.SvgMetrics
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

// Hoja inferior de Herramientas y Capas: agrupa Formatear XML, Minificar,
// Plantillas, Copiar SVG y el árbol jerárquico extraído por C++.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersSheet(
    layers: List<SvgLayerNode>,
    metrics: SvgMetrics,
    viewBoxLabel: String,
    onFormatXml: () -> Unit,
    onMinifyXml: () -> Unit,
    onOpenTemplates: () -> Unit,
    onCopyAll: () -> Unit,
    onSelectLayer: (SvgLayerNode) -> Unit,
    onToggleVisibility: (SvgLayerNode) -> Unit,
    onDuplicateLayer: (SvgLayerNode) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .heightIn(max = 480.dp)
                .padding(bottom = 16.dp)
        ) {
            // Barra de herramientas XML
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgRoot)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToolButton(label = "Formatear", modifier = Modifier.weight(1f), onClick = onFormatXml)
                ToolButton(label = "Minificar", modifier = Modifier.weight(1f), onClick = onMinifyXml)
                ToolButton(label = "Plantillas", modifier = Modifier.weight(1f), onClick = onOpenTemplates)
                ToolButton(label = "Copiar", modifier = Modifier.weight(1f), onClick = onCopyAll)
            }
            HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)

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

                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "L${node.startLine}",
                                color = GrayPalette.TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )

                            if (node.depth > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                                        .clickable { onToggleVisibility(node) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (node.hidden) EditorIcons.EyeOff else EditorIcons.Eye,
                                        contentDescription = "Alternar visibilidad",
                                        tint = if (node.hidden) GrayPalette.TextMuted else GrayPalette.TextPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                                        .clickable { onDuplicateLayer(node) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = EditorIcons.Duplicate,
                                        contentDescription = "Duplicar nodo",
                                        tint = GrayPalette.TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = GrayPalette.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
