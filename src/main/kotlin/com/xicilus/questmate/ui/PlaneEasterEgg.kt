package com.xicilus.questmate.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private const val FlightMillis = 2000

/** The blue disc of the logo. */
internal val LogoBlue = Color(0xFF5663F0)

/** How wide the plane is compared with the logo disc. */
internal const val LogoPlaneFill = 0.56f

/** Middle of the sidebar logo in the window, set by the logo itself. */
internal var logoCentre = Offset.Zero

// Traced from the plane artwork: x and y pairs on a 100 x 100 box centred on zero.
private val PlaneOutline = floatArrayOf(
    -5.6f,-48.8f,-9.2f,-46.6f,-12.4f,-42.5f,-49.0f,30.6f,-50.0f,34.2f,-50.0f,37.8f,-49.2f,41.0f,-47.5f,44.1f,-45.0f,46.7f,-41.5f,48.8f,
    -38.0f,49.8f,-32.3f,49.4f,-7.8f,39.3f,-3.6f,38.2f,-0.3f,38.0f,4.0f,38.4f,7.5f,39.3f,32.2f,49.4f,37.9f,49.8f,41.4f,48.8f,
    45.0f,46.6f,47.2f,44.2f,48.9f,41.3f,49.9f,37.5f,49.9f,34.5f,49.2f,31.4f,11.1f,-44.2f,8.1f,-47.3f,3.8f,-49.4f,-0.1f,-49.9f
)
private val PlaneHole = floatArrayOf(
    -1.7f,-35.0f,1.5f,-35.0f,3.8f,-32.9f,35.4f,30.4f,35.1f,33.2f,32.9f,35.4f,31.3f,35.9f,29.5f,35.6f,7.0f,26.3f,1.9f,-5.2f,
    1.5f,-6.2f,0.1f,-7.0f,-1.4f,-6.6f,-2.1f,-5.6f,-7.1f,26.1f,-30.2f,35.7f,-31.5f,35.9f,-33.6f,35.2f,-35.4f,33.1f,-35.4f,29.7f,
    -3.9f,-33.1f
)

/** The plane, [width] pixels wide and centred on zero. */
internal fun planePath(width: Float): Path = Path().apply {
    fillType = PathFillType.EvenOdd
    val unit = width / 100f
    for (points in listOf(PlaneOutline, PlaneHole)) {
        moveTo(points[0] * unit, points[1] * unit)
        for (i in 2 until points.size step 2) lineTo(points[i] * unit, points[i + 1] * unit)
        close()
    }
}

private fun smooth(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * c * (c * (c * 6f - 15f) + 10f)
}

/** The plane flies out of the logo, circles the window once and flies back in. */
@Composable
fun PlaneFlight(runs: Int) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(runs) {
        if (runs == 0) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(FlightMillis, easing = LinearEasing))
        progress.snapTo(0f)
    }
    val accent = BrandPurple

    // A Canvas takes no clicks, so the app stays usable while the plane is flying.
    Canvas(Modifier.fillMaxSize()) {
        val t = progress.value
        if (t <= 0f || t >= 1f) return@Canvas
        val home = logoCentre

        // 0 while sitting in the logo, 1 while fully out. Eases in and out so there is no jolt.
        fun out(at: Float) = smooth(minOf(at, 1f - at) / 0.3f)
        fun place(at: Float): Offset {
            val angle = Math.PI.toFloat() * (10f / 9f) + at * 2f * Math.PI.toFloat()
            val orbit = center + Offset(cos(angle) * size.width * 0.38f, sin(angle) * size.height * 0.34f)
            return home + (orbit - home) * out(at)
        }

        val away = out(t)
        val here = place(t)
        val ahead = place(t + 0.004f)

        // The logo keeps its disc; only the white plane leaves it.
        drawCircle(LogoBlue, 21.dp.toPx(), home)

        for (i in 1..14) {
            val past = t - i * 0.008f
            if (past > 0f) drawCircle(accent.copy(alpha = 0.5f * (1f - i / 15f) * away), 4.dp.toPx() * away, place(past))
        }

        // Exactly logo-sized at home, three times that in flight.
        val inLogo = 42.dp.toPx() * LogoPlaneFill
        val shape = planePath(inLogo * 3f)
        val scale = 1f / 3f + 2f / 3f * away
        // Upright in the logo, then nose first along the path.
        var heading = Math.toDegrees(atan2(ahead.y - here.y, ahead.x - here.x).toDouble()).toFloat() + 90f
        if (heading > 180f) heading -= 360f
        heading *= smooth(minOf(t, 1f - t) / 0.12f)

        withTransform({
            translate(here.x, here.y)
            rotate(heading, Offset.Zero)
            scale(scale, scale, Offset.Zero)
        }) {
            drawPath(shape, accent.copy(alpha = away), style = Stroke(8.dp.toPx(), join = StrokeJoin.Round))
            drawPath(shape, Color.White)
        }
    }
}
