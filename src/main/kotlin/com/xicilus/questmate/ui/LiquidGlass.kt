package com.xicilus.questmate.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/*
 * The refraction and highlight shaders below are adapted from AndroidLiquidGlass
 * (https://github.com/Kyant0/AndroidLiquidGlass), Copyright 2025 Kyant,
 * Apache License 2.0. Changes: one corner radius, three-sample dispersion,
 * saturation boost folded into the lens shader.
 */

/** What sits behind the panels, so each glass panel can redraw its own slice of it. */
data class GlassSource(
    /** Read while drawing, so a moving background only redraws the glass. */
    val image: State<ImageBitmap?>?,
    val gradient: List<Color>?,
    val base: Color,
    val dim: Float,
    val rootSize: IntSize,
    val dark: Boolean,
    val outline: Boolean,
    /** Tint removed: the usual blur and bending, with no dim or shine and an adjustable shade. */
    val blurOnly: Boolean = false,
    /** How dark (or light) clear glass is shaded, 0 to 1. */
    val clearTint: Float = 0.16f,
    /** Skips the blur, leaving only the bending. */
    val noBlur: Boolean = false
)

val LocalGlass = staticCompositionLocalOf<GlassSource?> { null }

/** Corner radius of glass cards. Apple's glass is rounder than the flat cards. */
val GlassCorner = 22.dp

/** How strongly the gradient colours show while liquid glass is on. */
const val GlassGradientMix = 0.45f

@Composable
fun glassShape(normal: Shape): Shape =
    if (LocalGlass.current != null) RoundedCornerShape(GlassCorner) else normal

private const val RoundedRectSdf = """
float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 corner = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(corner, 0.0)) - radius;
    float inside = min(max(corner.x, corner.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 corner = abs(coord) - (halfSize - float2(radius));
    if (corner.x >= 0.0 || corner.y >= 0.0) {
        return sign(coord) * normalize(max(corner, 0.0));
    }
    float gradX = step(corner.y, corner.x);
    return sign(coord) * float2(gradX, 1.0 - gradX);
}
"""

private const val LensShader = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float depth;
uniform float amount;
$RoundedRectSdf
float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 saturate15(half4 c) {
    float l = dot(c.rgb, half3(0.213, 0.715, 0.072));
    return half4(clamp(mix(half3(l), c.rgb, 1.5), 0.0, 1.0), c.a);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centered = coord - halfSize;
    float sd = sdRoundedRect(centered, halfSize, radius);
    if (-sd >= depth) {
        return saturate15(content.eval(coord));
    }
    sd = min(sd, 0.0);
    float d = circleMap(1.0 - -sd / depth) * -amount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centered, halfSize, gradRadius) + normalize(centered + float2(0.001)));
    float2 bent = coord + d * grad;
    float2 spread = d * grad * 0.12 * ((centered.x * centered.y) / (halfSize.x * halfSize.y));
    half4 color = content.eval(bent);
    color.r = content.eval(bent + spread).r;
    color.b = content.eval(bent - spread).b;
    return saturate15(color);
}
"""

/** The lit rim: brightest where the edge faces the light (top left and bottom right). */
private const val RimShader = """
uniform float2 size;
uniform float radius;
$RoundedRectSdf
half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centered = coord - halfSize;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centered, halfSize, gradRadius);
    float d = dot(grad, float2(0.7071, 0.7071));
    float intensity = 0.12 + 0.78 * pow(abs(d), 2.0);
    return half4(intensity);
}
"""

private val LensEffect: RuntimeEffect? by lazy { runCatching { RuntimeEffect.makeForShader(LensShader) }.getOrNull() }
private val RimEffect: RuntimeEffect? by lazy { runCatching { RuntimeEffect.makeForShader(RimShader) }.getOrNull() }

/** The edge refraction on its own, for small controls such as the switch thumb. */
fun lensFilter(size: Size, radius: Float, depth: Float, amount: Float): ImageFilter? {
    val effect = LensEffect ?: return null
    val builder = RuntimeShaderBuilder(effect)
    builder.uniform("size", size.width, size.height)
    builder.uniform("radius", radius)
    builder.uniform("depth", depth)
    builder.uniform("amount", amount)
    return ImageFilter.makeRuntimeShader(builder, "content", null)
}

fun rimBrush(size: Size, radius: Float): Brush {
    val effect = RimEffect ?: return SolidColor(Color.White.copy(alpha = 0.3f))
    val builder = RuntimeShaderBuilder(effect)
    builder.uniform("size", size.width, size.height)
    builder.uniform("radius", radius)
    return ShaderBrush(builder.makeShader())
}

/** Put this first inside a panel, sized to the panel. Draws nothing unless liquid glass is on. */
@Composable
fun GlassBackdrop(modifier: Modifier, corner: Dp, origin: Offset? = null) {
    val source = LocalGlass.current ?: return
    var position by remember { mutableStateOf(Offset.Zero) }
    Box(modifier.onGloballyPositioned { position = it.positionInRoot() }) {
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                clip = true
                // The blur stays unless "Remove blur" is on.
                val sigma = 4.dp.toPx()
                val blur = if (source.noBlur) null else ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
                val effect = LensEffect
                val filter = if (effect == null || size.width < 1f || size.height < 1f) blur else {
                    val half = size.minDimension / 2f
                    val builder = RuntimeShaderBuilder(effect)
                    builder.uniform("size", size.width, size.height)
                    builder.uniform("radius", minOf(corner.toPx(), half))
                    builder.uniform("depth", minOf(24.dp.toPx(), half))
                    builder.uniform("amount", minOf(48.dp.toPx(), half))
                    ImageFilter.makeRuntimeShader(builder, "content", blur)
                }
                renderEffect = filter?.asComposeRenderEffect()
            }
        ) {
            val root = Size(source.rootSize.width.toFloat(), source.rootSize.height.toFloat())
            // A popup measures from its own corner, so it passes its place in the window instead.
            val at = origin ?: position
            translate(-at.x, -at.y) {
                drawRect(source.base, size = root)
                val image = source.image?.value
                if (image != null) {
                    // Same centre crop as the real background, so the two line up.
                    val scale = maxOf(root.width / image.width, root.height / image.height)
                    withTransform({
                        translate((root.width - image.width * scale) / 2f, (root.height - image.height * scale) / 2f)
                        scale(scale, scale, Offset.Zero)
                    }) { drawImage(image) }
                    // Neutral black: dimming with the theme's background colour turns the glass purple.
                    if (!source.blurOnly) drawRect(Color.Black.copy(alpha = source.dim), size = root)
                } else if (source.gradient != null) {
                    drawRect(
                        Brush.linearGradient(
                            source.gradient.map { lerp(source.base, it, GlassGradientMix) },
                            start = Offset.Zero,
                            end = Offset(root.width, root.height)
                        ),
                        size = root
                    )
                }
            }
        }
        // Tint for legibility, then the lit rim unless the outline is switched off.
        Canvas(Modifier.fillMaxSize()) {
            val px = minOf(corner.toPx(), size.minDimension / 2f)
            val tint = if (source.dark) Color.Black.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.22f)
            // With the tint removed the user chooses how much shade stays.
            val soft = (if (source.dark) Color.Black else Color.White).copy(alpha = source.clearTint)
            drawRoundRect(if (source.blurOnly) soft else tint, cornerRadius = CornerRadius(px))
            if (!source.dark && !source.blurOnly) {
                // A soft shine across the top, so the pane reads as glass.
                drawRoundRect(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                        endY = minOf(size.height * 0.5f, 90.dp.toPx())
                    ),
                    cornerRadius = CornerRadius(px)
                )
            }
            if (!source.outline) return@Canvas
            if (!source.dark) {
                // Added light cannot show on a pale pane, so light mode paints its rim instead:
                // a thin shadow line outside and a bright edge just inside it.
                val line = 1.dp.toPx()
                drawRoundRect(
                    Color.Black.copy(alpha = 0.18f),
                    topLeft = Offset(line / 2f, line / 2f),
                    size = Size(size.width - line, size.height - line),
                    cornerRadius = CornerRadius((px - line / 2f).coerceAtLeast(0f)),
                    style = Stroke(line)
                )
                val edge = 1.8.dp.toPx()
                val inset = line + edge / 2f
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(Color.White, Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.85f)),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    ),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2f, size.height - inset * 2f),
                    cornerRadius = CornerRadius((px - inset).coerceAtLeast(0f)),
                    style = Stroke(edge)
                )
                return@Canvas
            }
            val width = 1.4.dp.toPx()
            drawRoundRect(
                brush = rimBrush(size, px),
                topLeft = Offset(width / 2f, width / 2f),
                size = Size(size.width - width, size.height - width),
                cornerRadius = CornerRadius(px - width / 2f),
                style = Stroke(width),
                blendMode = BlendMode.Plus,
                alpha = 0.65f
            )
        }
    }
}
