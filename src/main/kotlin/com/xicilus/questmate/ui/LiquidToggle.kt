package com.xicilus.questmate.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/*
 * Switch modelled on LiquidToggle from AndroidLiquidGlass
 * (https://github.com/Kyant0/AndroidLiquidGlass), Copyright 2025 Kyant, Apache License 2.0.
 * Rewritten to draw with Skia directly instead of using the library.
 * The white thumb turns into a clear lens and swells while held or moving.
 */
@Composable
fun QuestSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val dark = LocalExtra.current.isDark
    val onColor = if (dark) Color(0xFF30D158) else Color(0xFF34C759)
    val offColor = if (dark) Color(0xFF787880).copy(alpha = 0.36f) else Color(0xFF787878).copy(alpha = 0.2f)
    val travel = with(LocalDensity.current) { 20.dp.toPx() }
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val position = remember { Animatable(if (checked) 1f else 0f, 0.001f) }
    val follow = spring<Float>(dampingRatio = 1f, stiffness = 1000f, visibilityThreshold = 0.001f)
    var dragging by remember { mutableStateOf(false) }
    var dragged by remember { mutableStateOf(0f) }
    val currentChecked by rememberUpdatedState(checked)
    LaunchedEffect(checked, dragging) {
        if (!dragging) position.animateTo(if (checked) 1f else 0f, follow)
    }

    val moving by remember { derivedStateOf { abs(position.value - position.targetValue) > 0.04f } }
    val liquid = LocalLiquidOn.current
    val held = liquid && enabled && (pressed || dragging || moving)
    // While a finger is on the switch, the card around it stays still.
    val touching = pressed || dragging
    DisposableEffect(touching) {
        if (touching) SlideHold.active = true
        onDispose { if (touching) SlideHold.active = false }
    }
    val lift by animateFloatAsState(if (held) 1f else 0f, spring(1f, 1000f), label = "toggleLift")
    val swellX by animateFloatAsState(if (held) 1.5f else 1f, spring(0.6f, 250f), label = "toggleSwellX")
    val swellY by animateFloatAsState(if (held) 1.5f else 1f, spring(0.7f, 250f), label = "toggleSwellY")
    val capsule = RoundedCornerShape(50)

    Box(
        modifier
            .size(64.dp, 28.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .draggable(
                state = rememberDraggableState { delta ->
                    dragged = (dragged + delta / travel).coerceIn(0f, 1f)
                    scope.launch { position.animateTo(dragged, follow) }
                },
                orientation = Orientation.Horizontal,
                enabled = enabled,
                onDragStarted = {
                    dragged = position.value
                    dragging = true
                },
                onDragStopped = {
                    val on = dragged >= 0.5f
                    if (on != currentChecked) onCheckedChange(on)
                    dragging = false
                }
            )
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
    ) {
        Box(Modifier.fillMaxSize().clip(capsule).drawBehind { drawRect(lerp(offColor, onColor, position.value)) })
        Box(
            Modifier
                .offset { IntOffset((2.dp.toPx() + travel * position.value).roundToInt(), 2.dp.roundToPx()) }
                .size(40.dp, 24.dp)
                .graphicsLayer {
                    // Stretch along the direction of travel.
                    val speed = if (liquid) position.velocity / 50f else 0f
                    scaleX = swellX / (1f - (speed * 0.75f).coerceIn(-0.2f, 0.2f))
                    scaleY = swellY * (1f - (speed * 0.25f).coerceIn(-0.2f, 0.2f))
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
                        lensFilter(size, size.height / 2f, 5.dp.toPx() * lift, 10.dp.toPx() * lift)?.asComposeRenderEffect()
                    }
                }
            ) {
                drawRoundRect(
                    lerp(offColor, onColor, position.value),
                    topLeft = Offset(-(2.dp.toPx() + travel * position.value), -2.dp.toPx()),
                    size = Size(64.dp.toPx(), 28.dp.toPx()),
                    cornerRadius = CornerRadius(14.dp.toPx())
                )
            }
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.height / 2f
                drawRoundRect(Color.White.copy(alpha = (1f - lift).coerceIn(0f, 1f)), cornerRadius = CornerRadius(radius))
                if (lift > 0.01f) {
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
