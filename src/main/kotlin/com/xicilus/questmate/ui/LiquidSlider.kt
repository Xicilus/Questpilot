package com.xicilus.questmate.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val ThumbWidth = 40.dp
private val ThumbHeight = 24.dp
private val SliderHeight = 36.dp
private val TrackHeight = 6.dp

/**
 * Modelled on LiquidSlider from AndroidLiquidGlass (https://github.com/Kyant0/AndroidLiquidGlass),
 * Copyright 2025 Kyant, Apache License 2.0. Rewritten to draw with Skia instead of using the library.
 *
 * A white thumb that turns into a clear lens and swells while held, bending the track seen
 * through it. Pressing the track jumps there; dragging the thumb moves it from where it is.
 * Sized with onSizeChanged, so it also works where a parent asks for intrinsic heights.
 */
@Composable
fun QuestSlider(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    modifier: Modifier = Modifier
) {
    val dark = LocalExtra.current.isDark
    val liquid = LocalLiquidOn.current
    // The accent chosen in Settings.
    val fill = BrandPurple
    val rest = if (dark) Color(0xFF787880).copy(alpha = 0.36f) else Color(0xFF787878).copy(alpha = 0.2f)
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    var width by remember { mutableStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val fraction = ((value - range.first).toFloat() / (range.last - range.first)).coerceIn(0f, 1f)
    // What is drawn follows the value on a stiff spring; its speed stretches the thumb.
    val position = remember { Animatable(fraction, 0.001f) }
    LaunchedEffect(fraction) { position.animateTo(fraction, spring(1f, 1000f, 0.001f)) }

    val up = held && liquid
    val lift by animateFloatAsState(if (up) 1f else 0f, spring(1f, 1000f), label = "sliderLift")
    val swellX by animateFloatAsState(if (up) 1.5f else 1f, spring(0.6f, 250f), label = "sliderSwellX")
    val swellY by animateFloatAsState(if (up) 1.5f else 1f, spring(0.7f, 250f), label = "sliderSwellY")
    val capsule = RoundedCornerShape(50)

    // The thumb may hang a quarter of its width past either end of the track.
    fun thumbLeft(total: Float, thumb: Float) =
        (total * position.value - thumb / 2f).coerceIn(-thumb / 4f, maxOf(-thumb / 4f, total - thumb * 3f / 4f))

    fun stretch(speed: Float, amount: Float) = (speed * amount).coerceIn(-0.2f, 0.2f)

    // The track, in the coordinates of the whole slider.
    fun DrawScope.track(total: Float) {
        val h = TrackHeight.toPx()
        val top = (SliderHeight.toPx() - h) / 2f
        drawRoundRect(rest, Offset(0f, top), Size(total, h), CornerRadius(h / 2f))
        drawRoundRect(fill, Offset(0f, top), Size(total * position.value.coerceIn(0f, 1f), h), CornerRadius(h / 2f))
    }

    Box(
        modifier
            .height(SliderHeight)
            .onSizeChanged { width = it.width }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat())
                setProgress { target ->
                    change(target.roundToInt().coerceIn(range.first, range.last))
                    true
                }
            }
            .pointerInput(range) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var sent = current
                    val span = (range.last - range.first).toFloat()
                    val start = (current - range.first) / span
                    val onThumb = down.position.x - thumbLeft(size.width.toFloat(), ThumbWidth.toPx()) in 0f..ThumbWidth.toPx()
                    // How far the pointer is from the value it is moving, so grabbing the thumb does not jump.
                    val grab = if (onThumb) down.position.x - start * size.width else 0f
                    fun moveTo(x: Float) {
                        if (size.width <= 0) return
                        val at = ((x - grab) / size.width).coerceIn(0f, 1f)
                        val next = range.first + (at * (range.last - range.first)).roundToInt()
                        if (next != sent) {
                            sent = next
                            change(next)
                        }
                    }
                    // Taking the pointer keeps the page from scrolling and the card from stretching.
                    down.consume()
                    held = true
                    SlideHold.active = true
                    try {
                        moveTo(down.position.x)
                        while (true) {
                            val event = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            event.consume()
                            if (!event.pressed) break
                            moveTo(event.position.x)
                        }
                    } finally {
                        held = false
                        SlideHold.active = false
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (lift < 0.01f) {
                track(size.width)
            } else {
                // Leave the track out under the clear thumb, which draws its own bent copy.
                val speed = position.velocity / 10f
                val w = ThumbWidth.toPx() * swellX / (1f - stretch(speed, 0.75f))
                val h = ThumbHeight.toPx() * swellY * (1f - stretch(speed, 0.25f))
                val centre = thumbLeft(size.width, ThumbWidth.toPx()) + ThumbWidth.toPx() / 2f
                val hole = Path().apply {
                    addRoundRect(
                        RoundRect(
                            centre - w / 2f, (size.height - h) / 2f, centre + w / 2f, (size.height + h) / 2f,
                            CornerRadius(h / 2f)
                        )
                    )
                }
                clipPath(hole, ClipOp.Difference) { track(size.width) }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(thumbLeft(width.toFloat(), ThumbWidth.toPx()).roundToInt(), 6.dp.roundToPx()) }
                .size(ThumbWidth, ThumbHeight)
                .graphicsLayer {
                    val speed = if (liquid) position.velocity / 10f else 0f
                    scaleX = swellX / (1f - stretch(speed, 0.75f))
                    scaleY = swellY * (1f - stretch(speed, 0.25f))
                }
                .shadow(
                    4.dp, capsule, clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.15f), spotColor = Color.Black.copy(alpha = 0.15f)
                )
                .clip(capsule)
        ) {
            // The track as seen through the thumb, bent at the edges.
            Canvas(
                Modifier.fillMaxSize().graphicsLayer {
                    clip = true
                    renderEffect = if (lift < 0.01f) null else {
                        lensFilter(size, size.height / 2f, 10.dp.toPx() * lift, 14.dp.toPx() * lift)?.asComposeRenderEffect()
                    }
                }
            ) {
                val left = thumbLeft(width.toFloat(), ThumbWidth.toPx())
                val grow = lift.coerceIn(0f, 1f)
                // The track seen in the lens starts flat and narrow, and opens up as the thumb lifts.
                scale(2f / 3f + grow / 3f, grow, center) {
                    translate(-left, -6.dp.toPx()) { track(width.toFloat()) }
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.height / 2f
                drawRoundRect(Color.White.copy(alpha = (1f - lift).coerceIn(0f, 1f)), cornerRadius = CornerRadius(radius))
                if (lift > 0.01f) {
                    // A soft shadow just inside the glass.
                    drawRoundRect(
                        Color.Black.copy(alpha = 0.08f * lift.coerceIn(0f, 1f)),
                        cornerRadius = CornerRadius(radius),
                        style = Stroke(4.dp.toPx())
                    )
                    // Added light cannot show on a pale card, so light mode gets a thin edge too.
                    if (!dark) {
                        drawRoundRect(
                            Color.Black.copy(alpha = 0.12f * lift.coerceIn(0f, 1f)),
                            cornerRadius = CornerRadius(radius),
                            style = Stroke(1.dp.toPx())
                        )
                    }
                    drawRoundRect(
                        brush = rimBrush(size, radius),
                        cornerRadius = CornerRadius(radius),
                        style = Stroke(1.5.dp.toPx()),
                        blendMode = BlendMode.Plus,
                        alpha = lift.coerceIn(0f, 1f)
                    )
                }
            }
        }
    }
}

/** The mark at each end of the tint slider: two overlapping panes, clear or filled. */
@Composable
fun TintMark(filled: Boolean, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val pane = Size(14.dp.toPx(), 14.dp.toPx())
        val corner = CornerRadius(4.dp.toPx())
        val line = Stroke(1.5.dp.toPx())
        val front = Offset(5.dp.toPx(), 5.dp.toPx())
        drawRoundRect(color, Offset(1.dp.toPx(), 1.dp.toPx()), pane, corner, style = line)
        if (filled) drawRoundRect(color, front, pane, corner)
        drawRoundRect(color, front, pane, corner, style = line)
    }
}
