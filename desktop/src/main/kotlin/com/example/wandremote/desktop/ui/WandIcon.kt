package com.example.wandremote.desktop.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.Painter

/** The WandRemote icon (same artwork as the Android launcher icon): a wand with a sparkle on indigo. */
object WandIconPainter : Painter() {
    override val intrinsicSize = Size(256f, 256f)

    private fun poly(vararg p: Float): Path = Path().apply {
        moveTo(p[0], p[1])
        for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1])
        close()
    }

    private fun sparkle(cx: Float, cy: Float, r: Float, inner: Float): Path =
        poly(cx, cy - r, cx + inner, cy - inner, cx + r, cy, cx + inner, cy + inner,
            cx, cy + r, cx - inner, cy + inner, cx - r, cy, cx - inner, cy - inner)

    override fun DrawScope.onDraw() {
        val s = size.minDimension / 108f
        scale(s, s, pivot = Offset.Zero) {
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF4B49B5), Color(0xFF322F85)), 0f, 108f),
                size = Size(108f, 108f),
                cornerRadius = CornerRadius(24f, 24f),
            )
            // Artwork is drawn for the Android safe zone (21..87); enlarge it for the desktop icon.
            scale(1.3f, 1.3f, pivot = Offset(54f, 54f)) {
                drawPath(poly(34.4f, 80.4f, 29.6f, 75.6f, 53.6f, 51.6f, 58.4f, 56.4f), Color(0xFF17154D))
                drawPath(poly(53.6f, 51.6f, 58.4f, 56.4f, 65.4f, 49.4f, 60.6f, 44.6f), Color.White)
                drawPath(sparkle(69f, 39f, 15f, 4.2f), Color(0xFFFFD54F))
                drawPath(sparkle(40f, 38f, 6f, 1.5f), Color.White)
                drawPath(sparkle(80f, 70f, 5f, 1.2f), Color.White)
            }
        }
    }
}
