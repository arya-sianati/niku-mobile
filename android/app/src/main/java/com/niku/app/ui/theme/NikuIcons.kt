package com.niku.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom 24dp Material-aligned vector icons supplementing androidx.compose.material:material-icons-core
 * without introducing external icon-pack dependencies.
 */
object NikuIcons {

    val Book: ImageVector by lazy {
        vector("Book") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 19.5f)
                arcTo(2.5f, 2.5f, 0f, false, true, 6.5f, 17f)
                horizontalLineTo(20f)
                moveTo(6.5f, 2f)
                horizontalLineTo(20f)
                verticalLineTo(22f)
                horizontalLineTo(6.5f)
                arcTo(2.5f, 2.5f, 0f, false, true, 4f, 19.5f)
                verticalLineTo(4.5f)
                arcTo(2.5f, 2.5f, 0f, false, true, 6.5f, 2f)
                close()
            }
        }
    }

    val Checklist: ImageVector by lazy {
        vector("Checklist") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 7f)
                lineTo(5f, 9f)
                lineTo(9f, 5f)
                moveTo(12f, 7f)
                horizontalLineTo(21f)
                moveTo(3f, 14f)
                lineTo(5f, 16f)
                lineTo(9f, 12f)
                moveTo(12f, 14f)
                horizontalLineTo(21f)
                moveTo(12f, 20f)
                horizontalLineTo(21f)
                moveTo(4f, 20f)
                horizontalLineTo(7f)
            }
        }
    }

    val Clock: ImageVector by lazy {
        vector("Clock") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 22f)
                arcTo(10f, 10f, 0f, true, false, 12f, 2f)
                arcTo(10f, 10f, 0f, true, false, 12f, 22f)
                close()
                moveTo(12f, 6f)
                verticalLineTo(12f)
                lineTo(16f, 14f)
            }
        }
    }

    val RadioUnchecked: ImageVector by lazy {
        vector("RadioUnchecked") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f
            ) {
                moveTo(12f, 21f)
                arcTo(9f, 9f, 0f, true, false, 12f, 3f)
                arcTo(9f, 9f, 0f, true, false, 12f, 21f)
                close()
            }
        }
    }

    val StarOutline: ImageVector by lazy {
        vector("StarOutline") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                lineTo(14.8f, 8.7f)
                lineTo(21f, 9.6f)
                lineTo(16.5f, 14f)
                lineTo(17.6f, 20.2f)
                lineTo(12f, 17.3f)
                lineTo(6.4f, 20.2f)
                lineTo(7.5f, 14f)
                lineTo(3f, 9.6f)
                lineTo(9.2f, 8.7f)
                close()
            }
        }
    }

    val Document: ImageVector by lazy {
        vector("Document") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14f, 2f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 4f, 4f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, false, 6f, 22f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 20f)
                verticalLineTo(8f)
                close()
                moveTo(14f, 2f)
                verticalLineTo(8f)
                horizontalLineTo(20f)
                moveTo(8f, 13f)
                horizontalLineTo(16f)
                moveTo(8f, 17f)
                horizontalLineTo(13f)
            }
        }
    }

    val Moon: ImageVector by lazy {
        vector("Moon") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21f, 12.79f)
                arcTo(9f, 9f, 0f, true, true, 11.21f, 3f)
                arcTo(7f, 7f, 0f, false, false, 21f, 12.79f)
                close()
            }
        }
    }

    val Palette: ImageVector by lazy {
        vector("Palette") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                arcTo(10f, 10f, 0f, true, false, 12f, 22f)
                arcTo(2f, 2f, 0f, false, false, 14f, 20f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 16f, 17f)
                horizontalLineTo(18f)
                arcTo(4f, 4f, 0f, false, false, 22f, 13f)
                arcTo(10f, 10f, 0f, false, false, 12f, 2f)
                close()
            }
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.NonZero) {
                moveTo(8f, 10f)
                arcTo(1.2f, 1.2f, 0f, true, false, 8f, 7.6f)
                arcTo(1.2f, 1.2f, 0f, true, false, 8f, 10f)
                moveTo(12f, 7.5f)
                arcTo(1.2f, 1.2f, 0f, true, false, 12f, 5.1f)
                arcTo(1.2f, 1.2f, 0f, true, false, 12f, 7.5f)
                moveTo(16.5f, 10f)
                arcTo(1.2f, 1.2f, 0f, true, false, 16.5f, 7.6f)
                arcTo(1.2f, 1.2f, 0f, true, false, 16.5f, 10f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        vector("Shield") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 22f)
                reflectiveCurveTo(20f, 18f, 20f, 12f)
                verticalLineTo(5f)
                lineTo(12f, 2f)
                lineTo(4f, 5f)
                verticalLineTo(12f)
                curveTo(4f, 18f, 12f, 22f, 12f, 22f)
                close()
            }
        }
    }

    val Storage: ImageVector by lazy {
        vector("Storage") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 6f)
                curveTo(4f, 4.3f, 7.6f, 3f, 12f, 3f)
                reflectiveCurveTo(20f, 4.3f, 20f, 6f)
                verticalLineTo(18f)
                curveTo(20f, 19.7f, 16.4f, 21f, 12f, 21f)
                reflectiveCurveTo(4f, 19.7f, 4f, 18f)
                close()
                moveTo(4f, 12f)
                curveTo(4f, 13.7f, 7.6f, 15f, 12f, 15f)
                reflectiveCurveTo(20f, 13.7f, 20f, 12f)
                moveTo(4f, 6f)
                curveTo(4f, 7.7f, 7.6f, 9f, 12f, 9f)
                reflectiveCurveTo(20f, 7.7f, 20f, 6f)
            }
        }
    }

    val FilterSliders: ImageVector by lazy {
        vector("FilterSliders") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 6f)
                horizontalLineTo(20f)
                moveTo(7f, 12f)
                horizontalLineTo(17f)
                moveTo(10f, 18f)
                horizontalLineTo(14f)
            }
        }
    }

    val Bell: ImageVector by lazy {
        vector("Bell") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(18f, 8f)
                arcTo(6f, 6f, 0f, false, false, 6f, 8f)
                curveTo(6f, 15f, 3f, 17f, 3f, 17f)
                horizontalLineTo(21f)
                reflectiveCurveTo(18f, 15f, 18f, 8f)
                moveTo(13.73f, 21f)
                arcTo(2f, 2f, 0f, false, true, 10.27f, 21f)
            }
        }
    }

    private fun vector(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }
}
