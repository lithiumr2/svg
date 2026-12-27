package com.lithiumr2.svgeditor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lithiumr2.svgeditor.editor.BlockAttrSpec
import com.lithiumr2.svgeditor.editor.SvgBlockTools
import com.lithiumr2.svgeditor.editor.SvgColorUtils
import com.lithiumr2.svgeditor.editor.SvgLayerNode
import com.lithiumr2.svgeditor.editor.SvgValidationResult
import com.lithiumr2.svgeditor.ui.theme.GrayPalette

private data class VisibleBlockItem(
    val node: SvgLayerNode,
    val childCount: Int,
    val isContainer: Boolean,
    val isCollapsed: Boolean,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean
)

// Editor visual por bloques jerárquicos sincronizado en tiempo real con el XML del archivo activo.
// Cada tarjeta representa un elemento del árbol SVG con sangría por profundidad y campos rápidos
// ("estadísticas") que realizan mutaciones quirúrgicas preservando comentarios y atributos extra.
@Composable
fun SvgBlocksEditor(
    tabId: String,
    nodes: List<SvgLayerNode>,
    validationError: SvgValidationResult.Invalid?,
    onSetAttribute: (SvgLayerNode, String, String) -> Unit,
    onRemoveAttribute: (SvgLayerNode, String) -> Unit,
    onSetTextContent: (SvgLayerNode, String) -> Unit,
    onOpenColorPicker: (SvgLayerNode, String, String) -> Unit,
    onAddChildBlock: (SvgLayerNode, String) -> Unit,
    onDuplicateBlock: (SvgLayerNode) -> Unit,
    onDeleteBlock: (SvgLayerNode) -> Unit,
    onMoveBlock: (SvgLayerNode, Int) -> Unit,
    onToggleVisibility: (SvgLayerNode) -> Unit,
    onGoToErrorInCode: (Int, Int) -> Unit,
    onSwitchToCode: () -> Unit,
    modifier: Modifier = Modifier,
    onJumpToCode: (SvgLayerNode) -> Unit = { onGoToErrorInCode(it.startLine, 1) }
) {
    var collapsedNodeIndices by remember(tabId) { mutableStateOf<Set<Int>>(emptySet()) }
    var addChildTarget by remember(tabId) { mutableStateOf<SvgLayerNode?>(null) }
    var addAttrTarget by remember(tabId) { mutableStateOf<SvgLayerNode?>(null) }

    val childCounts = remember(nodes) {
        val map = HashMap<Int, Int>()
        for (n in nodes) {
            if (n.parentIndex >= 0) {
                map[n.parentIndex] = (map[n.parentIndex] ?: 0) + 1
            }
        }
        map
    }

    val siblingsByParent = remember(nodes) {
        nodes.groupBy { it.parentIndex }
    }

    val visibleItems = remember(nodes, collapsedNodeIndices, childCounts, siblingsByParent) {
        val out = ArrayList<VisibleBlockItem>(nodes.size)
        val hiddenAncestors = HashSet<Int>()
        for (node in nodes) {
            if (node.parentIndex in hiddenAncestors) {
                hiddenAncestors.add(node.index)
                continue
            }
            val cCount = childCounts[node.index] ?: 0
            val container = SvgBlockTools.isContainerTag(node.tag) || cCount > 0
            val collapsed = container && node.index in collapsedNodeIndices
            if (collapsed) {
                hiddenAncestors.add(node.index)
            }
            val siblings = siblingsByParent[node.parentIndex].orEmpty()
            val pos = siblings.indexOfFirst { it.index == node.index }
            out.add(
                VisibleBlockItem(
                    node = node,
                    childCount = cCount,
                    isContainer = container,
                    isCollapsed = collapsed,
                    canMoveUp = node.parentIndex >= 0 && pos > 0,
                    canMoveDown = node.parentIndex >= 0 && pos >= 0 && pos < siblings.lastIndex
                )
            )
        }
        out
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(GrayPalette.BgRoot)
    ) {
        if (validationError != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgElevated)
                    .border(1.dp, GrayPalette.Border)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Error XML en Ln ${validationError.line} : Col ${validationError.col}",
                        color = GrayPalette.TextBright,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = validationError.message,
                        color = GrayPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .background(GrayPalette.TextPrimary, RoundedCornerShape(3.dp))
                        .clickable { onGoToErrorInCode(validationError.line, validationError.col) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Ir en Código",
                        color = GrayPalette.BgRoot,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (visibleItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                        .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(4.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "No hay bloques SVG válidos todavía",
                        color = GrayPalette.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Cambia al modo Código para corregir o escribir la etiqueta raíz <svg>.",
                        color = GrayPalette.TextSecondary,
                        fontSize = 11.sp
                    )
                    Box(
                        modifier = Modifier
                            .background(GrayPalette.TextPrimary, RoundedCornerShape(3.dp))
                            .clickable(onClick = onSwitchToCode)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Volver a Código",
                            color = GrayPalette.BgRoot,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        } else {
            val mutationsEnabled = validationError == null
            val collapsibleIndices = remember(nodes, childCounts) {
                nodes
                    .filter { SvgBlockTools.isContainerTag(it.tag) || (childCounts[it.index] ?: 0) > 0 }
                    .map { it.index }
                    .toSet()
            }
            val allCollapsed = collapsibleIndices.isNotEmpty() &&
                collapsibleIndices.all { it in collapsedNodeIndices }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgSurface)
                    .border(1.dp, GrayPalette.BorderSubtle)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${nodes.size} ${if (nodes.size == 1) "nodo" else "nodos"}",
                    color = GrayPalette.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
                if (collapsibleIndices.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                                .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
                                .clickable {
                                    collapsedNodeIndices = if (allCollapsed) {
                                        emptySet()
                                    } else {
                                        collapsibleIndices
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (allCollapsed) "Expandir todo" else "Colapsar todo",
                                color = GrayPalette.TextSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(
                    items = visibleItems,
                    key = { "${it.node.index}:${it.node.tag}" }
                ) { item ->
                    BlockNodeCard(
                        item = item,
                        mutationsEnabled = mutationsEnabled,
                        onToggleCollapse = {
                            val idx = item.node.index
                            collapsedNodeIndices = if (idx in collapsedNodeIndices) {
                                collapsedNodeIndices - idx
                            } else {
                                collapsedNodeIndices + idx
                            }
                        },
                        onSetAttribute = { name, value ->
                            onSetAttribute(item.node, name, value)
                        },
                        onRemoveAttribute = { name ->
                            onRemoveAttribute(item.node, name)
                        },
                        onSetTextContent = { text ->
                            onSetTextContent(item.node, text)
                        },
                        onOpenColorPicker = { attrName, hex ->
                            onOpenColorPicker(item.node, attrName, hex)
                        },
                        onRequestAddChild = { addChildTarget = item.node },
                        onRequestAddAttr = { addAttrTarget = item.node },
                        onJumpToCode = { onJumpToCode(item.node) },
                        onDuplicate = { onDuplicateBlock(item.node) },
                        onDelete = { onDeleteBlock(item.node) },
                        onMoveUp = { onMoveBlock(item.node, -1) },
                        onMoveDown = { onMoveBlock(item.node, 1) },
                        onToggleVisibility = { onToggleVisibility(item.node) }
                    )
                }
            }
        }
    }

    val childTarget = addChildTarget
    if (childTarget != null) {
        AddChildBlockDialog(
            parentNode = childTarget,
            onSelectTag = { tag ->
                addChildTarget = null
                collapsedNodeIndices = collapsedNodeIndices - childTarget.index
                onAddChildBlock(childTarget, tag)
            },
            onDismiss = { addChildTarget = null }
        )
    }

    val attrTarget = addAttrTarget
    if (attrTarget != null) {
        AddExtraAttrDialog(
            node = attrTarget,
            onConfirm = { name, value ->
                addAttrTarget = null
                onSetAttribute(attrTarget, name, value)
            },
            onDismiss = { addAttrTarget = null }
        )
    }
}

@Composable
private fun BlockNodeCard(
    item: VisibleBlockItem,
    mutationsEnabled: Boolean,
    onToggleCollapse: () -> Unit,
    onSetAttribute: (String, String) -> Unit,
    onRemoveAttribute: (String) -> Unit,
    onSetTextContent: (String) -> Unit,
    onOpenColorPicker: (String, String) -> Unit,
    onRequestAddChild: () -> Unit,
    onRequestAddAttr: () -> Unit,
    onJumpToCode: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleVisibility: () -> Unit
) {
    val node = item.node
    val indentDp = (node.depth.coerceIn(0, 5) * 12).dp
    val attrMap = remember(node.attributes) {
        node.attributes.associate { it.name.lowercase() to it.value }
    }
    val primarySpecs = remember(node.tag) { SvgBlockTools.getPrimaryAttrsForTag(node.tag) }
    val primaryNames = remember(primarySpecs) { primarySpecs.map { it.name.lowercase() }.toSet() }
    val extraAttrs = remember(node.attributes, primaryNames) {
        node.attributes.filter { it.name.lowercase() !in primaryNames }
    }

    val headerColorHex = remember(attrMap) {
        listOf("fill", "stop-color", "stroke")
            .mapNotNull { attrMap[it] }
            .firstOrNull { SvgColorUtils.parseComposeColor(it) != null }
    }
    val headerSwatchColor = remember(headerColorHex) {
        headerColorHex?.let { SvgColorUtils.parseComposeColor(it) }
    }
    val summary = remember(node) { SvgBlockTools.summarizeNode(node) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp)
            .alpha(if (node.hidden) 0.56f else 1f)
            .background(
                color = if (item.isContainer) GrayPalette.BgElevated else GrayPalette.BgSurface,
                shape = RoundedCornerShape(3.dp)
            )
            .border(
                width = 1.dp,
                color = if (item.isContainer) GrayPalette.Border else GrayPalette.BorderSubtle,
                shape = RoundedCornerShape(3.dp)
            )
    ) {
        // Cabecera del bloque: etiqueta, resumen, muestra rápida y acciones de árbol
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgElevated)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (item.isContainer) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
                        .clickable(onClick = onToggleCollapse),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.isCollapsed) EditorIcons.ChevronRight else EditorIcons.ChevronDown,
                        contentDescription = if (item.isCollapsed) "Expandir bloque" else "Colapsar bloque",
                        tint = GrayPalette.TextPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (headerSwatchColor != null) {
                CheckerSwatch(
                    color = headerSwatchColor,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(enabled = mutationsEnabled) {
                            val attrTarget = listOf("fill", "stop-color", "stroke")
                                .firstOrNull { attrMap[it] == headerColorHex } ?: "fill"
                            onOpenColorPicker(attrTarget, headerColorHex ?: "#E0E0E0")
                        }
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "<${node.tag}>",
                        color = GrayPalette.TextBright,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    if (node.id.isNotBlank()) {
                        Text(
                            text = "#${node.id}",
                            color = GrayPalette.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.isCollapsed && item.childCount > 0) {
                        Text(
                            text = "· ${item.childCount} nodos",
                            color = GrayPalette.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                    }
                }
                if (summary.isNotBlank()) {
                    Text(
                        text = summary,
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (SvgBlockTools.isContainerTag(node.tag)) {
                    Box(
                        modifier = Modifier
                            .height(26.dp)
                            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                            .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                            .clickable(enabled = mutationsEnabled, onClick = onRequestAddChild)
                            .padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+ Nodo",
                            color = GrayPalette.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                BlockIconBtn(
                    icon = EditorIcons.CodeBrackets,
                    contentDescription = "Ver en Código",
                    enabled = true,
                    onClick = onJumpToCode
                )

                if (node.parentIndex >= 0) {
                    BlockIconBtn(
                        icon = EditorIcons.ArrowUp,
                        contentDescription = "Subir bloque",
                        enabled = mutationsEnabled && item.canMoveUp,
                        onClick = onMoveUp
                    )
                    BlockIconBtn(
                        icon = EditorIcons.ArrowDown,
                        contentDescription = "Bajar bloque",
                        enabled = mutationsEnabled && item.canMoveDown,
                        onClick = onMoveDown
                    )
                    BlockIconBtn(
                        icon = if (node.hidden) EditorIcons.EyeOff else EditorIcons.Eye,
                        contentDescription = "Mostrar u ocultar",
                        enabled = mutationsEnabled,
                        onClick = onToggleVisibility
                    )
                    BlockIconBtn(
                        icon = EditorIcons.Duplicate,
                        contentDescription = "Duplicar bloque",
                        enabled = mutationsEnabled,
                        onClick = onDuplicate
                    )
                    BlockIconBtn(
                        icon = EditorIcons.Trash,
                        contentDescription = "Eliminar bloque",
                        enabled = mutationsEnabled,
                        onClick = onDelete
                    )
                }
            }
        }

        if (!item.isCollapsed) {
            HorizontalDivider(thickness = 1.dp, color = GrayPalette.BorderSubtle)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GrayPalette.BgSurface)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Campos de propiedades ("estadísticas") agrupados en filas de 2 columnas para campos compactos
                val groupedRows = remember(primarySpecs) { buildSpecRows(primarySpecs) }
                groupedRows.forEach { rowSpecs ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowSpecs.forEach { spec ->
                            val currentVal = attrMap[spec.name.lowercase()] ?: ""
                            BlockAttrField(
                                fieldKey = "${node.index}:${node.tag}:${spec.name}",
                                label = spec.label,
                                value = currentVal,
                                placeholder = spec.placeholder,
                                isColor = spec.isColor,
                                enabled = mutationsEnabled,
                                onValueChange = { next -> onSetAttribute(spec.name, next) },
                                onOpenColorPicker = {
                                    onOpenColorPicker(
                                        spec.name,
                                        currentVal.ifBlank { spec.placeholder.ifBlank { "#E0E0E0" } }
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowSpecs.size == 1 && !rowSpecs[0].isWide) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // Texto interno para etiquetas hoja (<text>, <tspan>, <title>, <desc>)
                if (SvgBlockTools.isTextLeafTag(node.tag) && !node.selfClosing) {
                    BlockAttrField(
                        fieldKey = "${node.index}:${node.tag}:__text__",
                        label = "texto",
                        value = node.textContent,
                        placeholder = "Contenido de texto",
                        isColor = false,
                        enabled = mutationsEnabled,
                        onValueChange = onSetTextContent,
                        onOpenColorPicker = {},
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Atributos adicionales ya presentes en el código (se preservan y se pueden editar/quitar)
                if (extraAttrs.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "OTROS ATRIBUTOS",
                            color = GrayPalette.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp
                        )
                        extraAttrs.forEach { attr ->
                            val isHexLike = SvgColorUtils.parseComposeColor(attr.value) != null
                            val attrNameLower = attr.name.lowercase()
                            val isColorAttr = isHexLike ||
                                attrNameLower == "fill" ||
                                attrNameLower == "stroke" ||
                                attrNameLower == "stop-color" ||
                                attrNameLower.contains("color")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BlockAttrField(
                                    fieldKey = "${node.index}:${node.tag}:extra:${attr.name}",
                                    label = attr.name,
                                    value = attr.value,
                                    placeholder = "",
                                    isColor = isColorAttr,
                                    enabled = mutationsEnabled,
                                    onValueChange = { next -> onSetAttribute(attr.name, next) },
                                    onOpenColorPicker = {
                                        onOpenColorPicker(
                                            attr.name,
                                            attr.value.ifBlank { "#E0E0E0" }
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                                        .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
                                        .clickable(enabled = mutationsEnabled) {
                                            onRemoveAttribute(attr.name)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "×",
                                        color = GrayPalette.TextSecondary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Box(
                        modifier = Modifier
                            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                            .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
                            .clickable(enabled = mutationsEnabled, onClick = onRequestAddAttr)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "+ Atributo",
                            color = GrayPalette.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp
                        )
                    }
                }
            }
        }
    }
}

private fun buildSpecRows(specs: List<BlockAttrSpec>): List<List<BlockAttrSpec>> {
    val rows = ArrayList<List<BlockAttrSpec>>()
    var currentRow = ArrayList<BlockAttrSpec>(2)
    for (spec in specs) {
        if (spec.isWide) {
            if (currentRow.isNotEmpty()) {
                rows.add(currentRow)
                currentRow = ArrayList(2)
            }
            rows.add(listOf(spec))
        } else {
            currentRow.add(spec)
            if (currentRow.size == 2) {
                rows.add(currentRow)
                currentRow = ArrayList(2)
            }
        }
    }
    if (currentRow.isNotEmpty()) {
        rows.add(currentRow)
    }
    return rows
}

@Composable
private fun BlockIconBtn(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .alpha(if (enabled) 1f else 0.32f)
            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
            .border(1.dp, GrayPalette.BorderSubtle, RoundedCornerShape(3.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = GrayPalette.TextPrimary,
            modifier = Modifier.size(13.dp)
        )
    }
}

// Campo compacto con buffer local sensible al foco para escribir rápido en móvil
// sin que el cursor salte mientras el XML se sincroniza en vivo.
@Composable
private fun BlockAttrField(
    fieldKey: String,
    label: String,
    value: String,
    placeholder: String,
    isColor: Boolean,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onOpenColorPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by remember(fieldKey) { mutableStateOf(value) }
    var isFocused by remember(fieldKey) { mutableStateOf(false) }

    LaunchedEffect(value, isFocused) {
        if (!isFocused && draft != value) {
            draft = value
        }
    }

    val parsedColor = remember(draft, isColor) {
        if (isColor) SvgColorUtils.parseComposeColor(draft) else null
    }

    Column(
        modifier = modifier
            .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
            .border(
                width = 1.dp,
                color = if (isFocused) GrayPalette.TextMuted else GrayPalette.BorderSubtle,
                shape = RoundedCornerShape(3.dp)
            )
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = GrayPalette.TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isColor) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(enabled = enabled, onClick = onOpenColorPicker),
                    contentAlignment = Alignment.Center
                ) {
                    if (parsedColor != null) {
                        CheckerSwatch(
                            color = parsedColor,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(GrayPalette.BgElevated, RoundedCornerShape(2.dp))
                                .border(1.dp, GrayPalette.Border, RoundedCornerShape(2.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "#",
                                color = GrayPalette.TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp
                            )
                        }
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                if (draft.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        color = GrayPalette.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { next ->
                        draft = next
                        onValueChange(next)
                    },
                    enabled = enabled,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = GrayPalette.TextBright,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp
                    ),
                    cursorBrush = SolidColor(GrayPalette.TextBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focusState ->
                            isFocused = focusState.isFocused
                        }
                )
            }
        }
    }
}

@Composable
private fun AddChildBlockDialog(
    parentNode: SvgLayerNode,
    onSelectTag: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.Border, RoundedCornerShape(4.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Añadir hijo dentro de <${parentNode.tag}>",
                color = GrayPalette.TextBright,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            val rows = remember { SvgBlockTools.ADDABLE_BLOCK_TAGS.chunked(3) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rows.forEach { rowTags ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowTags.forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .background(GrayPalette.BgRoot, RoundedCornerShape(3.dp))
                                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                                    .clickable { onSelectTag(tag) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "<$tag>",
                                    color = GrayPalette.TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        repeat(3 - rowTags.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                    .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "Cancelar", color = GrayPalette.TextPrimary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun AddExtraAttrDialog(
    node: SvgLayerNode,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var attrName by remember { mutableStateOf("") }
    var attrValue by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GrayPalette.BgSurface, RoundedCornerShape(4.dp))
                .border(1.dp, GrayPalette.Border, RoundedCornerShape(4.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Nuevo atributo en <${node.tag}>",
                color = GrayPalette.TextBright,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SvgBlockTools.EXTRA_ATTR_SUGGESTIONS.forEach { sug ->
                    val selected = attrName.equals(sug, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .background(
                                if (selected) GrayPalette.TextPrimary else GrayPalette.BgRoot,
                                RoundedCornerShape(3.dp)
                            )
                            .border(
                                1.dp,
                                if (selected) GrayPalette.TextPrimary else GrayPalette.Border,
                                RoundedCornerShape(3.dp)
                            )
                            .clickable {
                                attrName = sug
                                if (attrValue.isBlank()) {
                                    attrValue = when (sug) {
                                        "opacity", "fill-opacity", "stroke-opacity" -> "0.8"
                                        "stroke-width" -> "2"
                                        "fill", "stroke" -> "#E0E0E0"
                                        "display" -> "none"
                                        else -> ""
                                    }
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = sug,
                            color = if (selected) GrayPalette.BgRoot else GrayPalette.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            BlockAttrField(
                fieldKey = "add-attr-name",
                label = "nombre",
                value = attrName,
                placeholder = "opacity, transform, id…",
                isColor = false,
                enabled = true,
                onValueChange = { attrName = it },
                onOpenColorPicker = {},
                modifier = Modifier.fillMaxWidth()
            )
            BlockAttrField(
                fieldKey = "add-attr-val",
                label = "valor",
                value = attrValue,
                placeholder = "0.5",
                isColor = false,
                enabled = true,
                onValueChange = { attrValue = it },
                onOpenColorPicker = {},
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .background(GrayPalette.BgElevated, RoundedCornerShape(3.dp))
                        .border(1.dp, GrayPalette.Border, RoundedCornerShape(3.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "Cancelar", color = GrayPalette.TextPrimary, fontSize = 12.sp)
                }
                val canSave = attrName.trim().isNotEmpty()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .alpha(if (canSave) 1f else 0.4f)
                        .background(GrayPalette.TextPrimary, RoundedCornerShape(3.dp))
                        .clickable(enabled = canSave) {
                            onConfirm(attrName.trim(), attrValue)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Añadir",
                        color = GrayPalette.BgRoot,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
