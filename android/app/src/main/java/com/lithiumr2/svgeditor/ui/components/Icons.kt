package com.lithiumr2.svgeditor.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object EditorIcons {

    val MenuFolder: ImageVector by lazy {
        vector("MenuFolder") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(3f, 6f); lineTo(21f, 6f)
                moveTo(3f, 12f); lineTo(21f, 12f)
                moveTo(3f, 18f); lineTo(21f, 18f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        vector("Refresh") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 12f)
                arcTo(8f, 8f, 0f, true, true, 17.6f, 6.3f)
                moveTo(20f, 4f); lineTo(20f, 8f); lineTo(16f, 8f)
            }
        }
    }

    val Undo: ImageVector by lazy {
        vector("Undo") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 7f); lineTo(4f, 11f); lineTo(9f, 15f)
                moveTo(4f, 11f); lineTo(15f, 11f)
                arcTo(4f, 4f, 0f, false, true, 15f, 19f)
                lineTo(12f, 19f)
            }
        }
    }

    val Redo: ImageVector by lazy {
        vector("Redo") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 7f); lineTo(20f, 11f); lineTo(15f, 15f)
                moveTo(20f, 11f); lineTo(9f, 11f)
                arcTo(4f, 4f, 0f, false, false, 9f, 19f)
                lineTo(12f, 19f)
            }
        }
    }

    val NewFile: ImageVector by lazy {
        vector("NewFile") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14f, 2f); lineTo(6f, 2f); lineTo(6f, 22f); lineTo(18f, 22f); lineTo(18f, 6f); close()
                moveTo(14f, 2f); lineTo(14f, 6f); lineTo(18f, 6f)
                moveTo(12f, 11f); lineTo(12f, 17f)
                moveTo(9f, 14f); lineTo(15f, 14f)
            }
        }
    }

    val OpenFile: ImageVector by lazy {
        vector("OpenFile") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 7f); lineTo(3f, 19f); lineTo(21f, 19f); lineTo(21f, 9f); lineTo(12f, 9f); lineTo(10f, 7f); close()
            }
        }
    }

    val FolderNode: ImageVector by lazy {
        vector("FolderNode") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6.5f); lineTo(3f, 18.5f); lineTo(21f, 18.5f); lineTo(21f, 8.5f); lineTo(11.5f, 8.5f); lineTo(9.5f, 6.5f); close()
            }
        }
    }

    val NewFolder: ImageVector by lazy {
        vector("NewFolder") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6f); lineTo(3f, 19f); lineTo(21f, 19f); lineTo(21f, 8.5f); lineTo(11.5f, 8.5f); lineTo(9.5f, 6f); close()
                moveTo(12f, 11.5f); lineTo(12f, 16f)
                moveTo(9.75f, 13.75f); lineTo(14.25f, 13.75f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        vector("ChevronRight") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        vector("ChevronDown") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
            }
        }
    }

    val MoreVert: ImageVector by lazy {
        vector("MoreVert") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 5.2f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 7.8f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 5.2f); close()
                moveTo(12f, 10.7f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 13.3f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 10.7f); close()
                moveTo(12f, 16.2f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 18.8f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 16.2f); close()
            }
        }
    }

    val Search: ImageVector by lazy {
        vector("Search") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10.5f, 4.5f)
                arcTo(6f, 6f, 0f, true, false, 10.5f, 16.5f)
                arcTo(6f, 6f, 0f, true, false, 10.5f, 4.5f); close()
                moveTo(15f, 15f); lineTo(20f, 20f)
            }
        }
    }

    val SettingsGear: ImageVector by lazy {
        vector("SettingsGear") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 8.8f)
                arcTo(3.2f, 3.2f, 0f, true, false, 12f, 15.2f)
                arcTo(3.2f, 3.2f, 0f, true, false, 12f, 8.8f); close()
                moveTo(12f, 3f); lineTo(12f, 5.2f)
                moveTo(12f, 18.8f); lineTo(12f, 21f)
                moveTo(3f, 12f); lineTo(5.2f, 12f)
                moveTo(18.8f, 12f); lineTo(21f, 12f)
                moveTo(5.6f, 5.6f); lineTo(7.2f, 7.2f)
                moveTo(16.8f, 16.8f); lineTo(18.4f, 18.4f)
                moveTo(18.4f, 5.6f); lineTo(16.8f, 7.2f)
                moveTo(7.2f, 16.8f); lineTo(5.6f, 18.4f)
            }
        }
    }

    val MoveAxes: ImageVector by lazy {
        vector("MoveAxes") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f); lineTo(12f, 21f)
                moveTo(3f, 12f); lineTo(21f, 12f)
                moveTo(9.5f, 5.5f); lineTo(12f, 3f); lineTo(14.5f, 5.5f)
                moveTo(9.5f, 18.5f); lineTo(12f, 21f); lineTo(14.5f, 18.5f)
                moveTo(5.5f, 9.5f); lineTo(3f, 12f); lineTo(5.5f, 14.5f)
                moveTo(18.5f, 9.5f); lineTo(21f, 12f); lineTo(18.5f, 14.5f)
            }
        }
    }

    val SaveFile: ImageVector by lazy {
        vector("SaveFile") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 21f); lineTo(5f, 21f); lineTo(5f, 3f); lineTo(16f, 3f); lineTo(19f, 6f); close()
                moveTo(16f, 21f); lineTo(16f, 13f); lineTo(8f, 13f); lineTo(8f, 21f)
                moveTo(8f, 3f); lineTo(8f, 8f); lineTo(14f, 8f)
            }
        }
    }

    val CopyCode: ImageVector by lazy {
        vector("CopyCode") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 9f); lineTo(20f, 9f); lineTo(20f, 20f); lineTo(9f, 20f); close()
                moveTo(5f, 15f); lineTo(4f, 15f); lineTo(4f, 4f); lineTo(15f, 4f); lineTo(15f, 5f)
            }
        }
    }

    val Grid: ImageVector by lazy {
        vector("Grid") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(3f, 9f); lineTo(21f, 9f)
                moveTo(3f, 15f); lineTo(21f, 15f)
                moveTo(9f, 3f); lineTo(9f, 21f)
                moveTo(15f, 3f); lineTo(15f, 21f)
            }
        }
    }

    val SymmetryCenter: ImageVector by lazy {
        vector("SymmetryCenter") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 3f); lineTo(12f, 8.5f)
                moveTo(12f, 15.5f); lineTo(12f, 21f)
                moveTo(3f, 12f); lineTo(8.5f, 12f)
                moveTo(15.5f, 12f); lineTo(21f, 12f)
                moveTo(12f, 10f); lineTo(12f, 14f)
                moveTo(10f, 12f); lineTo(14f, 12f)
            }
        }
    }

    val ContrastBg: ImageVector by lazy {
        vector("ContrastBg") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f
            ) {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, false, 12f, 21f)
                arcTo(9f, 9f, 0f, true, false, 12f, 3f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, false, true, 12f, 21f)
                close()
            }
        }
    }

    val Layers: ImageVector by lazy {
        vector("Layers") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f); lineTo(3f, 8f); lineTo(12f, 13f); lineTo(21f, 8f); close()
                moveTo(3f, 12.5f); lineTo(12f, 17.5f); lineTo(21f, 12.5f)
                moveTo(3f, 17f); lineTo(12f, 22f); lineTo(21f, 17f)
            }
        }
    }

    val FormatCode: ImageVector by lazy {
        vector("FormatCode") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 6f); lineTo(20f, 6f)
                moveTo(8f, 10f); lineTo(20f, 10f)
                moveTo(8f, 14f); lineTo(16f, 14f)
                moveTo(4f, 18f); lineTo(20f, 18f)
            }
        }
    }

    val Eye: ImageVector by lazy {
        vector("Eye") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(2f, 12f); curveTo(5f, 7f, 8.5f, 5.5f, 12f, 5.5f)
                curveTo(15.5f, 5.5f, 19f, 7f, 22f, 12f)
                curveTo(19f, 17f, 15.5f, 18.5f, 12f, 18.5f)
                curveTo(8.5f, 18.5f, 5f, 17f, 2f, 12f); close()
                moveTo(12f, 9.5f)
                arcTo(2.5f, 2.5f, 0f, true, false, 12f, 14.5f)
                arcTo(2.5f, 2.5f, 0f, true, false, 12f, 9.5f); close()
            }
        }
    }

    val EyeOff: ImageVector by lazy {
        vector("EyeOff") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(3f, 3f); lineTo(21f, 21f)
                moveTo(4f, 12f); curveTo(6.5f, 8.2f, 9.2f, 6.5f, 12f, 6.5f)
                moveTo(20f, 12f); curveTo(17.5f, 15.8f, 14.8f, 17.5f, 12f, 17.5f)
            }
        }
    }

    val Duplicate: ImageVector by lazy {
        vector("Duplicate") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8f, 8f); lineTo(20f, 8f); lineTo(20f, 20f); lineTo(8f, 20f); close()
                moveTo(14f, 11.5f); lineTo(14f, 16.5f)
                moveTo(11.5f, 14f); lineTo(16.5f, 14f)
                moveTo(5f, 15f); lineTo(4f, 15f); lineTo(4f, 4f); lineTo(15f, 4f); lineTo(15f, 5f)
            }
        }
    }

    val ArrowUp: ImageVector by lazy {
        vector("ArrowUp") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 19f); lineTo(12f, 5f)
                moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f)
            }
        }
    }

    val ArrowDown: ImageVector by lazy {
        vector("ArrowDown") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(6f, 13f); lineTo(12f, 19f); lineTo(18f, 13f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        vector("Trash") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(9f, 7f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 7f)
                moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
                moveTo(10f, 11f); lineTo(10f, 16.5f)
                moveTo(14f, 11f); lineTo(14f, 16.5f)
            }
        }
    }

    val CodeBrackets: ImageVector by lazy {
        vector("CodeBrackets") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8f, 7f); lineTo(3f, 12f); lineTo(8f, 17f)
                moveTo(16f, 7f); lineTo(21f, 12f); lineTo(16f, 17f)
                moveTo(13.5f, 5.5f); lineTo(10.5f, 18.5f)
            }
        }
    }

    val CoordsCursor: ImageVector by lazy {
        vector("CoordsCursor") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 3f); lineTo(12f, 9f)
                moveTo(12f, 15f); lineTo(12f, 21f)
                moveTo(3f, 12f); lineTo(9f, 12f)
                moveTo(15f, 12f); lineTo(21f, 12f)
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 10.6f)
                arcTo(1.4f, 1.4f, 0f, true, false, 12f, 13.4f)
                arcTo(1.4f, 1.4f, 0f, true, false, 12f, 10.6f)
                close()
            }
        }
    }

    private inline fun vector(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()
}
