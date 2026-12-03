package com.lithiumr2.svgeditor.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object EditorIcons {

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

    val ContrastBg: ImageVector by lazy {
        vector("ContrastBg") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                fillType = PathFillType.EvenOdd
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
