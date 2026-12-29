package com.xicilus.questmate.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.xicilus.questmate.data.ThemeMode

private val RowHeight = 44.dp
private val MenuPadding = 6.dp

/** Bottom-left corner of the menu sits on the bottom-left of its button, so it grows out of it. */
private object CoverAnchor : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ) = IntOffset(anchorBounds.left, anchorBounds.bottom - popupContentSize.height)
}

/**
 * The theme menu: springs out of the button, with a white highlight that glides after the pointer.
 * [anchorPosition] and [anchorSize] describe the button in the window, for the glass behind it.
 */
@Composable
fun ThemeMenu(
    open: Boolean,
    selected: ThemeMode,
    anchorPosition: Offset,
    anchorSize: IntSize,
    onDismiss: () -> Unit,
    onSelect: (ThemeMode) -> Unit
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(open) {
        if (open) progress.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 380f))
        else progress.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 700f))
    }
    val visible by remember { derivedStateOf { progress.value > 0.02f } }
    if (!open && !visible) return

    val cs = MaterialTheme.colorScheme
    val dark = LocalExtra.current.isDark
    val glass = LocalGlass.current
    val density = LocalDensity.current
    val anchorWidth = with(density) { anchorSize.width.toDp() }
    val anchorHeight = with(density) { anchorSize.height.toDp() }
    val fullWidth = if (anchorWidth > 220.dp) anchorWidth else 220.dp
    val fullHeight = RowHeight * ThemeMode.entries.size + MenuPadding * 2

    val t = progress.value.coerceAtLeast(0f)
    val width = lerp(anchorWidth, fullWidth, t)
    val height = lerp(anchorHeight, fullHeight, t)
    val shape = RoundedCornerShape(22.dp)
    val rim = if (glass == null || glass.outline) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.25f)))
    } else {
        Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
    }
    val origin = with(density) { Offset(anchorPosition.x, anchorPosition.y + anchorSize.height - height.toPx()) }

    Popup(
        popupPositionProvider = CoverAnchor,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Box(
            Modifier
                .size(width, height)
                .liquid(shape, stretch = false)
                .shadow(18.dp, shape, clip = false)
                .clip(shape)
                .background(if (glass != null) Color.Transparent else cs.surfaceContainerHigh)
                .border(1.dp, rim, shape)
        ) {
            GlassBackdrop(Modifier.matchParentSize(), 22.dp, origin)
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .wrapContentSize(Alignment.BottomStart, unbounded = true)
                    .size(fullWidth, fullHeight)
                    .alpha(t.coerceAtMost(1f))
                    .padding(MenuPadding)
            ) {
                MenuRows(selected, dark, onSelect)
            }
        }
    }
}

@Composable
private fun MenuRows(selected: ThemeMode, dark: Boolean, onSelect: (ThemeMode) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val entries: List<Triple<ThemeMode, String, ImageVector>> = listOf(
        Triple(ThemeMode.DARK, "Dark Theme", AppIcons.Moon),
        Triple(ThemeMode.LIGHT, "Light Theme", AppIcons.Sun),
        Triple(ThemeMode.SYSTEM, "System Theme", AppIcons.Monitor)
    )
    var hovered by remember { mutableStateOf<Int?>(null) }
    var last by remember { mutableStateOf(entries.indexOfFirst { it.first == selected }.coerceAtLeast(0)) }

    val highlightY by animateDpAsState(RowHeight * last, spring(dampingRatio = 0.5f, stiffness = 450f), label = "menuHighlightY")
    val highlightAlpha by animateFloatAsState(if (hovered != null) 1f else 0f, spring(stiffness = 500f), label = "menuHighlightAlpha")

    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }
    fun rowAt(y: Float) = (y / rowPx).toInt().coerceIn(0, entries.lastIndex)

    Box(
        Modifier.fillMaxSize().holdToSlide(
            onDrag = { at, _ -> hovered = rowAt(at.y); last = rowAt(at.y) },
            onDrop = { at, _ -> ClickSound.play(); onSelect(entries[rowAt(at.y)].first) },
            onCancel = { hovered = null }
        ).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val y = event.changes.firstOrNull()?.position?.y ?: continue
                    if (event.type == PointerEventType.Exit) {
                        hovered = null
                    } else {
                        val row = (y / RowHeight.toPx()).toInt().coerceIn(0, entries.lastIndex)
                        hovered = row
                        last = row
                    }
                }
            }
        }
    ) {
        // The white pill that follows the pointer.
        Box(
            Modifier
                .offset(y = highlightY)
                .fillMaxWidth()
                .height(RowHeight)
                .alpha(highlightAlpha.coerceIn(0f, 1f))
                .clip(PillShape)
                .background(Color.White.copy(alpha = if (dark) 0.16f else 0.75f))
        )
        Column {
            entries.forEach { (mode, label, icon) ->
                val active = mode == selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(RowHeight)
                        .clip(PillShape)
                        .clickable(role = Role.Button) { onSelect(mode) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = null, tint = if (active) BrandPurple else cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        color = if (active) BrandPurple else cs.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                    if (active) Icon(AppIcons.Check, contentDescription = null, tint = BrandPurple, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
