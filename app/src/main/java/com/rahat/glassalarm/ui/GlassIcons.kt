package com.rahat.glassalarm.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object GlassIcons {
    private fun stroked(name: String, width: Float = 1.9f, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block
            )
        }.build()

    val AlarmClock: ImageVector by lazy {
        stroked("AlarmClock") {
            moveTo(12f, 5f); arcTo(8f, 8f, 0f, true, true, 11.99f, 5f); close()
            moveTo(12f, 9f); lineTo(12f, 13f); lineTo(15f, 14.5f)
            moveTo(5f, 3f); lineTo(2.5f, 5.5f)
            moveTo(19f, 3f); lineTo(21.5f, 5.5f)
        }
    }

    val MusicTone: ImageVector by lazy {
        stroked("MusicTone") {
            moveTo(9f, 18f); lineTo(9f, 5f); lineTo(20f, 3f); lineTo(20f, 16f)
            moveTo(6.5f, 15.5f); arcTo(2.5f, 2.5f, 0f, true, true, 6.49f, 15.5f); close()
            moveTo(17.5f, 13.5f); arcTo(2.5f, 2.5f, 0f, true, true, 17.49f, 13.5f); close()
        }
    }

    val SettingsGear: ImageVector by lazy {
        stroked("SettingsGear", 1.8f) {
            moveTo(12f, 9f); arcTo(3f, 3f, 0f, true, true, 11.99f, 9f); close()
            moveTo(19.4f, 15f)
            lineTo(20.9f, 13.7f); lineTo(20.9f, 10.3f); lineTo(19.4f, 9f)
            lineTo(19.8f, 7f); lineTo(17.4f, 4.6f); lineTo(15.4f, 5f)
            lineTo(13.7f, 3.1f); lineTo(10.3f, 3.1f); lineTo(8.6f, 5f)
            lineTo(6.6f, 4.6f); lineTo(4.2f, 7f); lineTo(4.6f, 9f)
            lineTo(3.1f, 10.3f); lineTo(3.1f, 13.7f); lineTo(4.6f, 15f)
            lineTo(4.2f, 17f); lineTo(6.6f, 19.4f); lineTo(8.6f, 19f)
            lineTo(10.3f, 20.9f); lineTo(13.7f, 20.9f); lineTo(15.4f, 19f)
            lineTo(17.4f, 19.4f); lineTo(19.8f, 17f); close()
        }
    }

    val Plus: ImageVector by lazy {
        stroked("Plus", 2.2f) {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    val Bell: ImageVector by lazy {
        stroked("Bell") {
            moveTo(18f, 16f); lineTo(18f, 11f)
            arcTo(6f, 6f, 0f, false, false, 6f, 11f)
            lineTo(6f, 16f); lineTo(4f, 18f); lineTo(20f, 18f); close()
            moveTo(10f, 21f); arcTo(2.2f, 2.2f, 0f, false, false, 14f, 21f)
        }
    }

    val Play: ImageVector by lazy {
        ImageVector.Builder("Play", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(7f, 5f); lineTo(19f, 12f); lineTo(7f, 19f); close()
            }
        }.build()
    }

    val StopSquare: ImageVector by lazy {
        ImageVector.Builder("StopSquare", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6.5f, 6.5f); lineTo(17.5f, 6.5f); lineTo(17.5f, 17.5f); lineTo(6.5f, 17.5f); close()
            }
        }.build()
    }

    val Check: ImageVector by lazy {
        stroked("Check", 2.4f) {
            moveTo(5f, 12.5f); lineTo(9.8f, 17.2f); lineTo(19f, 7f)
        }
    }

    val Trash: ImageVector by lazy {
        stroked("Trash", 1.85f) {
            moveTo(4f, 6.5f); lineTo(20f, 6.5f)
            moveTo(9f, 6.5f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 6.5f)
            moveTo(6f, 6.5f); lineTo(7f, 20f); lineTo(17f, 20f); lineTo(18f, 6.5f)
            moveTo(10f, 11f); lineTo(10f, 16.5f)
            moveTo(14f, 11f); lineTo(14f, 16.5f)
        }
    }

    val SnoozeClock: ImageVector by lazy {
        stroked("SnoozeClock", 1.85f) {
            moveTo(12f, 4f); arcTo(8f, 8f, 0f, true, true, 11.99f, 4f); close()
            moveTo(9f, 10f); lineTo(15f, 10f); lineTo(9f, 15f); lineTo(15f, 15f)
        }
    }
}
