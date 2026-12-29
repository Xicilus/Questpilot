package com.xicilus.questmate.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.isPrimaryPressed
import kotlin.math.roundToInt
import kotlin.math.pow
import kotlin.math.sign
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh
import kotlinx.coroutines.launch

/*
 * The pointer glow and the pull-to-stretch maths follow InteractiveHighlight and LiquidButton
 * from AndroidLiquidGlass (https://github.com/Kyant0/AndroidLiquidGlass),
 * Copyright 2025 Kyant, Apache License 2.0. Adapted for a mouse.
 */

/** The "Liquid glass" setting. When it is off, nothing stretches, swells or turns into a lens. */
val LocalLiquidOn = staticCompositionLocalOf { true }

/** True while a slider or switch is held, so the panels around it stay still. */
object SlideHold {
    var active by mutableStateOf(false)
}

/**
 * Press, hold and slide across a row or column of tabs. The press counts at once, and letting go
 * picks whatever is under the pointer. It takes the pointer before the tabs do, so their own
 * click only serves the keyboard.
 */
@Composable
fun Modifier.holdToSlide(
    onDrag: (Offset, IntSize) -> Unit,
    onDrop: (Offset, IntSize) -> Unit,
    onCancel: () -> Unit
): Modifier {
    val drag by rememberUpdatedState(onDrag)
    val drop by rememberUpdatedState(onDrop)
    val cancel by rememberUpdatedState(onCancel)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            SlideHold.active = true
            var dropped = false
            try {
                drag(down.position, size)
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) {
                        dropped = true
                        drop(change.position, size)
                        break
                    }
                    drag(change.position, size)
                }
            } finally {
                SlideHold.active = false
                if (!dropped) cancel()
            }
        }
    }
}

/** The pill that marks the current tab. It moves like the switch thumb does. */
class SlidingPill(
    selected: Int,
    val position: Animatable<Float, AnimationVector1D>,
    /** Trails behind the pointer; the gap between them says how fast it is moving. */
    val trail: Animatable<Float, AnimationVector1D>,
    private val liquid: Boolean
) {
    /** Where the pointer holds the pill, counted in tabs, or null when let go. */
    var held by mutableStateOf<Float?>(null)

    /** Where the pill goes when let go. */
    var target by mutableStateOf(selected)

    /** Read this when drawing: while held it is the pointer itself, with no animation in between. */
    val at: Float get() = held?.let(::snap) ?: position.value

    /** A light pull towards the nearest tab: the pill lingers there, then catches up. */
    private fun snap(raw: Float): Float {
        val nearest = raw.roundToInt()
        val off = raw - nearest
        return nearest + sign(off) * 0.5f * (abs(off) * 2f).pow(1.6f)
    }

    /** Moves the held pill, with a click each time it reaches another tab. */
    fun hold(raw: Float) {
        if (raw.roundToInt() != (held?.roundToInt() ?: target)) ClickSound.play()
        held = raw
    }

    /** The tab the pill is over right now. */
    val over: Int get() = at.roundToInt()

    lateinit var lift: State<Float>
    lateinit var swellX: State<Float>
    lateinit var swellY: State<Float>

    fun release(on: Int) {
        target = on
        held = null
    }

    fun DrawScope.drawPill(centre: Offset, base: Size, color: Color, vertical: Boolean = false) {
        val up = lift.value.coerceIn(0f, 1f)
        // Stretch along the direction of travel.
        val pointer = held
        val speed = when {
            !liquid -> 0f
            pointer != null -> abs(at - trail.value) * 0.5f
            else -> abs(position.velocity) / 40f
        }
        val along = 1f / (1f - (speed * 0.75f).coerceAtMost(0.2f))
        val across = 1f - (speed * 0.25f).coerceAtMost(0.2f)
        val pill = Size(
            base.width * swellX.value * (if (vertical) across else along),
            base.height * swellY.value * (if (vertical) along else across)
        )
        val topLeft = Offset(centre.x - pill.width / 2f, centre.y - pill.height / 2f)
        val corner = pill.minDimension / 2f
        // Solid at rest, clearer with a lit rim while held or moving.
        drawRoundRect(color.copy(alpha = 1f - 0.5f * up), topLeft, pill, CornerRadius(corner))
        if (up > 0.01f) {
            translate(topLeft.x, topLeft.y) {
                drawRoundRect(
                    brush = rimBrush(pill, corner),
                    size = pill,
                    cornerRadius = CornerRadius(corner),
                    style = Stroke(1.5.dp.toPx()),
                    alpha = up
                )
            }
        }
    }
}

@Composable
fun rememberSlidingPill(selected: Int, swellTo: Size): SlidingPill {
    val liquid = LocalLiquidOn.current
    val slider = remember(liquid) {
        SlidingPill(selected, Animatable(selected.toFloat(), 0.001f), Animatable(selected.toFloat(), 0.001f), liquid)
    }
    LaunchedEffect(slider, selected) { slider.target = selected }
    LaunchedEffect(slider) {
        snapshotFlow { slider.held to slider.target }.collectLatest { (held, target) ->
            if (held != null) {
                val shown = slider.at
                slider.position.snapTo(shown)
                slider.trail.animateTo(shown, spring(1f, 600f, 0.001f))
            } else {
                val settle = spring(if (liquid) 0.7f else 1f, 500f, 0.001f)
                coroutineScope {
                    launch { slider.position.animateTo(target.toFloat(), settle) }
                    launch { slider.trail.animateTo(target.toFloat(), settle) }
                }
            }
        }
    }
    val moving by remember(slider) {
        derivedStateOf { slider.held != null || abs(slider.position.value - slider.position.targetValue) > 0.04f }
    }
    val up = liquid && moving
    slider.lift = animateFloatAsState(if (up) 1f else 0f, spring(1f, 1000f), label = "pillLift")
    slider.swellX = animateFloatAsState(if (up) swellTo.width else 1f, spring(0.6f, 250f), label = "pillSwellX")
    slider.swellY = animateFloatAsState(if (up) swellTo.height else 1f, spring(0.7f, 250f), label = "pillSwellY")
    return slider
}

/**
 * A light that trails the pointer (tinted with the accent colour, with the nearby edge lit up),
 * and, when [stretch] is on, growth on hover and an iOS-like stretch when held and pulled.
 * It only watches the pointer, so clicks still work. Put it before the background and clip modifiers.
 */
@Composable
fun Modifier.liquid(shape: Shape, enabled: Boolean = true, stretch: Boolean = true): Modifier {
    if (!LocalLiquidOn.current) return this
    val dark = LocalExtra.current.isDark
    val accent = BrandPurple
    val glowAt = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    var hovered by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    val pull = remember { Animatable(Offset.Zero, Offset.VectorConverter) }

    val press by animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(0.45f, 450f), label = "liquidPress")
    val hover by animateFloatAsState(if (hovered && enabled) 1f else 0f, spring(0.6f, 400f), label = "liquidHover")

    return this
        .pointerInput(enabled) {
            var start = Offset.Zero
            awaitPointerEventScope {
                while (true) {
                    // Main pass: a slider inside has already claimed the pointer by now.
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull() ?: continue
                    val at = change.position
                    // Jump to where the pointer comes in, then trail it smoothly.
                    val entering = !hovered
                    // The glow rests while something is being slid, to keep the slide smooth.
                    if (!SlideHold.active) scope.launch {
                        if (entering) glowAt.snapTo(at) else glowAt.animateTo(at, spring(0.75f, 600f))
                    }
                    hovered = event.type != PointerEventType.Exit
                    if (change.pressed && enabled && !SlideHold.active) {
                        if (!pressed) start = change.position
                        pressed = true
                        val offset = change.position - start
                        scope.launch { pull.snapTo(offset) }
                    } else if (pressed) {
                        pressed = false
                        // Let go: spring back with a wobble.
                        scope.launch { pull.animateTo(Offset.Zero, spring(0.4f, 320f)) }
                    }
                }
            }
        }
        .graphicsLayer {
            if (!stretch || size.width < 1f || size.height < 1f) return@graphicsLayer
            val longest = size.maxDimension
            val scale = 1f + (3.dp.toPx() * hover + 6.dp.toPx() * press) / longest
            val offset = pull.value
            val reach = size.minDimension
            translationX = reach * tanh(0.12f * offset.x / reach)
            translationY = reach * tanh(0.12f * offset.y / reach)

            val stretch = 10.dp.toPx() / longest
            val angle = atan2(offset.y, offset.x)
            val alongX = (abs(cos(angle) * offset.x) / longest).coerceAtMost(1f)
            val alongY = (abs(sin(angle) * offset.y) / longest).coerceAtMost(1f)
            scaleX = scale + stretch * alongX - stretch * 0.4f * alongY
            scaleY = scale + stretch * alongY * (size.width / size.height).coerceAtMost(2f) - stretch * 0.4f * alongX
        }
        .drawWithContent {
            drawContent()
            val light = hover.coerceIn(0f, 1f)
            val push = press.coerceIn(0f, 1f)
            if (light + push > 0.01f) {
                val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithContent)) }
                val centre = glowAt.value
                // The light spreads wider while held.
                val radius = (size.maxDimension * 0.6f).coerceIn(60.dp.toPx(), 190.dp.toPx()) * (1f + 0.35f * push)
                val blend = if (dark) BlendMode.Plus else BlendMode.SrcOver
                fun halo(color: Color, alpha: Float) = Brush.radialGradient(
                    listOf(color.copy(alpha = alpha.coerceIn(0f, 1f)), Color.Transparent),
                    center = centre,
                    radius = radius
                )
                clipPath(path) {
                    drawCircle(halo(accent, 0.16f * light + 0.12f * push), radius, centre, blendMode = blend)
                    drawCircle(halo(Color.White, 0.08f * light + 0.10f * push), radius, centre, blendMode = blend)
                    // Only the stretch of edge near the pointer catches the light.
                    drawPath(path, halo(if (dark) Color.White else accent, 0.75f * light), style = Stroke(2.5.dp.toPx()), blendMode = blend)
                }
            }
        }
}
