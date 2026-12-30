package com.xicilus.questmate.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import kotlin.math.abs

/*
 * The nav and slider look, modelled on LiquidBottomTabs from AndroidLiquidGlass
 * (https://github.com/Kyant0/AndroidLiquidGlass), Copyright 2025 Kyant, Apache License 2.0.
 */

/** Set to false and rebuild to get the old solid accent pill and the old interval slider back. */
const val GLASS_PILL = false

/** The selected label and icon: the accent, pushed lighter or darker so it reads on the glass. */
@Composable
fun pillInk(): Color =
    if (LocalExtra.current.isDark) lerp(BrandPurple, Color.White, 0.55f)
    else lerp(BrandPurple, Color.Black, 0.2f)

/** The pill's size right now: swollen while held, stretched along the way it is moving. */
private fun SlidingPill.sizeNow(base: Size, vertical: Boolean): Size {
    val pointer = held
    val speed = if (pointer != null) abs(at - trail.value) * 0.5f else abs(position.velocity) / 40f
    val moving = speed * lift.value.coerceIn(0f, 1f)
    val along = 1f / (1f - (moving * 0.75f).coerceAtMost(0.2f))
    val across = 1f - (moving * 0.25f).coerceAtMost(0.2f)
    return Size(
        base.width * swellX.value * (if (vertical) across else along),
        base.height * swellY.value * (if (vertical) along else across)
    )
}

/** A faint shade at rest; a clear bubble with a lit rim while held or moving. */
fun DrawScope.drawGlassPill(slider: SlidingPill, centre: Offset, base: Size, dark: Boolean, vertical: Boolean = false) {
    val up = slider.lift.value.coerceIn(0f, 1f)
    val pill = slider.sizeNow(base, vertical)
    val topLeft = Offset(centre.x - pill.width / 2f, centre.y - pill.height / 2f)
    val radius = pill.minDimension / 2f
    val shade = if (dark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.16f)
    drawRoundRect(shade.copy(alpha = shade.alpha * (1f - up)), topLeft, pill, CornerRadius(radius))
    if (up > 0.01f) {
        drawRoundRect(Color.Black.copy(alpha = 0.03f * up), topLeft, pill, CornerRadius(radius))
        if (!dark) {
            drawRoundRect(Color.Black.copy(alpha = 0.14f * up), topLeft, pill, CornerRadius(radius), style = Stroke(1.dp.toPx()))
        }
        translate(topLeft.x, topLeft.y) {
            drawRoundRect(
                brush = rimBrush(pill, radius),
                size = pill,
                cornerRadius = CornerRadius(radius),
                style = Stroke(1.5.dp.toPx()),
                alpha = up
            )
        }
    }
}

// Magnifies what is under the bubble and bends it near the edge, with a little colour fringe.
private val BubbleEffect: RuntimeEffect? by lazy {
    runCatching {
        RuntimeEffect.makeForShader(
            """
            uniform shader content;
            uniform float2 centre;
            uniform float2 ext;
            uniform float depth;
            uniform float up;

            half4 main(float2 p) {
                float2 d = p - centre;
                float r = min(ext.x, ext.y);
                float2 q = abs(d) - (ext - float2(r));
                float dist = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
                if (dist >= 0.0) return content.eval(p);
                float edge = clamp(1.0 + dist / depth, 0.0, 1.0);
                float scale = (1.0 + 0.3 * edge * edge * up) / (1.0 + 0.2 * up);
                float fringe = 0.04 * edge * up;
                half4 mid = content.eval(centre + d * scale);
                half4 red = content.eval(centre + d * (scale + fringe));
                half4 blue = content.eval(centre + d * (scale - fringe));
                return half4(red.r, mid.g, blue.b, max(mid.a, max(red.a, blue.a)));
            }
            """.trimIndent()
        )
    }.getOrNull()
}

/**
 * Bends the content under the held pill. Put it after the modifier that draws the pill, so only
 * the icons and labels are bent. [centreOf] and [baseOf] get the content's size in pixels.
 */
fun Modifier.pillLens(
    slider: SlidingPill,
    vertical: Boolean,
    centreOf: Density.(Size) -> Offset,
    baseOf: Density.(Size) -> Size
): Modifier = graphicsLayer {
    val up = slider.lift.value.coerceIn(0f, 1f)
    val effect = BubbleEffect
    renderEffect = if (!GLASS_PILL || up < 0.01f || effect == null) null else {
        val centre = centreOf(size)
        val pill = slider.sizeNow(baseOf(size), vertical)
        val builder = RuntimeShaderBuilder(effect)
        builder.uniform("centre", centre.x, centre.y)
        builder.uniform("ext", pill.width / 2f, pill.height / 2f)
        builder.uniform("depth", 12.dp.toPx())
        builder.uniform("up", up)
        ImageFilter.makeRuntimeShader(builder, "content", null).asComposeRenderEffect()
    }
}
