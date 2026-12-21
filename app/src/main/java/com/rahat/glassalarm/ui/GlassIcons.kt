package com.rahat.glassalarm.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object GlassIcons {
    val AlarmClock: ImageVector by lazy {
        ImageVector.Builder("AlarmClock", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 21f); quadTo(5f, 21f, 5f, 13f); quadTo(5f, 5f, 12f, 5f)
                quadTo(19f, 5f, 19f, 13f); quadTo(19f, 21f, 12f, 21f)
            }
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
                moveTo(5f, 3f); lineTo(2.5f, 5.5f)
                moveTo(19f, 3f); lineTo(21.5f, 5.5f)
                moveTo(12f, 9f); lineTo(12f, 13f); lineTo(15f, 14.5f)
            }
        }.build()
    }

    val MusicTone: ImageVector by lazy {
        ImageVector.Builder("MusicTone", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 18f); lineTo(9f, 5.5f); lineTo(20f, 3.5f); lineTo(20f, 16f)
            }
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f) {
                moveTo(9f, 18f); arcTo(3f, 2.5f, 0f, true, true, 3f, 18f); arcTo(3f, 2.5f, 0f, true, true, 9f, 18f)
                moveTo(20f, 16f); arcTo(3f, 2.5f, 0f, true, true, 14f, 16f); arcTo(3f, 2.5f, 0f, true, true, 20f, 16f)
            }
        }.build()
    }

    val SettingsGear: ImageVector by lazy {
        ImageVector.Builder("SettingsGear", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 15f); arcTo(3f, 3f, 0f, true, true, 12f, 9f); arcTo(3f, 3f, 0f, true, true, 12f, 15f)
                moveTo(19.4f, 15f); lineTo(21f, 16f); lineTo(19f, 19.5f); lineTo(17.2f, 18.8f)
                lineTo(15.2f, 20f); lineTo(14.8f, 22f); lineTo(9.2f, 22f); lineTo(8.8f, 20f)
                lineTo(6.8f, 18.8f); lineTo(5f, 19.5f); lineTo(3f, 16f); lineTo(4.6f, 15f)
                lineTo(4.6f, 9f); lineTo(3f, 8f); lineTo(5f, 4.5f); lineTo(6.8f, 5.2f)
                lineTo(8.8f, 4f); lineTo(9.2f, 2f); lineTo(14.8f, 2f); lineTo(15.2f, 4f)
                lineTo(17.2f, 5.2f); lineTo(19f, 4.5f); lineTo(21f, 8f); lineTo(19.4f, 9f); close()
            }
        }.build()
    }

    val Plus: ImageVector by lazy {
        ImageVector.Builder("Plus", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }.build()
    }

    val Check: ImageVector by lazy {
        ImageVector.Builder("Check", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 12.5f); lineTo(9.8f, 17.2f); lineTo(19f, 7.2f)
            }
        }.build()
    }

    val Play: ImageVector by lazy {
        ImageVector.Builder("Play", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.NonZero) {
                moveTo(8f, 5.5f); lineTo(19f, 12f); lineTo(8f, 18.5f); close()
            }
        }.build()
    }

    val Stop: ImageVector by lazy {
        ImageVector.Builder("Stop", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6.5f, 6.5f); lineTo(17.5f, 6.5f); lineTo(17.5f, 17.5f); lineTo(6.5f, 17.5f); close()
            }
        }.build()
    }

    val Bell: ImageVector by lazy {
        ImageVector.Builder("Bell", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(18f, 8f); arcTo(6f, 6f, 0f, false, false, 6f, 8f)
                curveTo(6f, 15f, 3f, 17f, 3f, 17f); lineTo(21f, 17f); curveTo(21f, 17f, 18f, 15f, 18f, 8f)
                moveTo(13.73f, 21f); arcTo(2f, 2f, 0f, false, true, 10.27f, 21f)
            }
        }.build()
    }

    val Trash: ImageVector by lazy {
        ImageVector.Builder("Trash", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 6f); lineTo(21f, 6f)
                moveTo(8f, 6f); lineTo(8f, 4f); lineTo(16f, 4f); lineTo(16f, 6f)
                moveTo(6f, 6f); lineTo(7f, 20f); lineTo(17f, 20f); lineTo(18f, 6f)
            }
        }.build()
    }

    val Close: ImageVector by lazy {
        ImageVector.Builder("Close", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(6f, 6f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(6f, 18f)
            }
        }.build()
    }

    val Moon: ImageVector by lazy {
        ImageVector.Builder("Moon", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(21f, 12.8f); arcTo(9f, 9f, 0f, true, true, 11.2f, 3f); arcTo(7f, 7f, 0f, false, false, 21f, 12.8f); close()
            }
        }.build()
    }

    val SnoozeClock: ImageVector by lazy {
        ImageVector.Builder("SnoozeClock", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 20f); arcTo(7f, 7f, 0f, true, true, 12f, 6f)
                arcTo(7f, 7f, 0f, true, true, 12f, 20f)
                moveTo(12f, 9f); lineTo(12f, 13f); lineTo(14.8f, 14.6f)
                moveTo(5f, 3f); lineTo(2.5f, 5.5f)
                moveTo(19f, 3f); lineTo(21.5f, 5.5f)
            }
        }.build()
    }

    val ChevronRight: ImageVector by lazy {
        ImageVector.Builder("ChevronRight", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 6f); lineTo(15.5f, 12f); lineTo(9f, 18f)
            }
        }.build()
    }
}
