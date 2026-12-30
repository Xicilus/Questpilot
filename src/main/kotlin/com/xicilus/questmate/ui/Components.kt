package com.xicilus.questmate.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.core.Http
import com.xicilus.questmate.data.RunInterval
import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Every control is a full pill; only cards keep their own corners. */
val PillShape = RoundedCornerShape(50)

/** Discord blurple, used for the login loading mark. */
val DiscordBlurple = Color(0xFF5865F2)

/** Discord-ish gradient: blurple → violet → pink. */
val DiscordGradientColors = listOf(Color(0xFF5865F2), Color(0xFF8B5CF6), Color(0xFFEC4899))

private const val DISCORD_LOGO_PATH =
    "M216.856339,16.5966031 C200.285002,8.84328665 182.566144,3.2084988 164.041564,0 C161.766523,4.11318106 159.108624,9.64549908 157.276099,14.0464379 C137.583995,11.0849896 118.072967,11.0849896 98.7430163,14.0464379 C96.9108417,9.64549908 94.1925838,4.11318106 91.8971895,0 C73.3526068,3.2084988 55.6133949,8.86399117 39.0420583,16.6376612 C5.61752293,67.146514 -3.4433191,116.400813 1.08711069,164.955721 C23.2560196,181.510915 44.7403634,191.567697 65.8621325,198.148576 C71.0772151,190.971126 75.7283628,183.341335 79.7352139,175.300261 C72.104019,172.400575 64.7949724,168.822202 57.8887866,164.667963 C59.7209612,163.310589 61.5131304,161.891452 63.2445898,160.431257 C105.36741,180.133187 151.134928,180.133187 192.754523,160.431257 C194.506336,161.891452 196.298154,163.310589 198.110326,164.667963 C191.183787,168.842556 183.854737,172.420929 176.223542,175.320965 C180.230393,183.341335 184.861538,190.991831 190.096624,198.16893 C211.238746,191.588051 232.743023,181.531619 254.911949,164.955721 C260.227747,108.668201 245.831087,59.8662432 216.856339,16.5966031 Z M85.4738752,135.09489 C72.8290281,135.09489 62.4592217,123.290155 62.4592217,108.914901 C62.4592217,94.5396472 72.607595,82.7145587 85.4738752,82.7145587 C98.3405064,82.7145587 108.709962,94.5189427 108.488529,108.914901 C108.508531,123.290155 98.3405064,135.09489 85.4738752,135.09489 Z M170.525237,135.09489 C157.88039,135.09489 147.510584,123.290155 147.510584,108.914901 C147.510584,94.5396472 157.658606,82.7145587 170.525237,82.7145587 C183.391518,82.7145587 193.761324,94.5189427 193.539891,108.914901 C193.539891,123.290155 183.391518,135.09489 170.525237,135.09489 Z"

private fun discordLogoMark(fill: Brush): ImageVector = ImageVector.Builder(
    name = "DiscordLogoMark",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 256f,
    viewportHeight = 256f
).apply {
    addPath(pathData = PathParser().parsePathString(DISCORD_LOGO_PATH).toNodes(), fill = fill)
}.build()

/** The full Discord logo mark (from the SVG Repo Clyde logo), gradient-filled for splash moments. */
val DiscordLogoMark: ImageVector by lazy {
    discordLogoMark(
        Brush.linearGradient(
            DiscordGradientColors,
            start = Offset(0f, 0f),
            end = Offset(256f, 256f)
        )
    )
}


/** The QuestPilot brand mark: the plane on its blue disc. */
@Composable
fun QuestPilotMark(size: Dp, shape: Shape = PillShape) {
    @Suppress("NAME_SHADOWING") val shape: Shape = PillShape
    // Drawn from the same outline as the flying plane, so the two match exactly at any size.
    Canvas(Modifier.size(size).liquid(shape).clip(shape).background(LogoBlue)) {
        val plane = planePath(this.size.width * LogoPlaneFill)
        translate(center.x, center.y) { drawPath(plane, Color.White) }
    }
}

@Composable
fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))

@Composable
fun HSpace(w: Int) = Spacer(Modifier.width(w.dp))

/** Flat surface card with a hairline border — the workhorse container. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    padding: Dp = 20.dp,
    background: Brush? = null,
    borderColor: Color? = null,
    shape: Shape = RoundedCornerShape(14.dp),
    stretch: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val glass = LocalGlass.current != null
    val outline = glassShape(shape)
    Box(
        modifier
            .liquid(outline, stretch = stretch)
            .shadow(if (glass) 14.dp else 0.dp, outline, clip = false)
            .clip(outline)
            .then(
                if (background != null) Modifier.background(background)
                else Modifier.background(cs.surface)
            )
            // Glass draws its own whitish rim (or none, with the outline off), so no coloured hairline.
            .border(1.dp, if (glass) Color.Transparent else borderColor ?: cs.outlineVariant, outline)
    ) {
        GlassBackdrop(Modifier.matchParentSize(), GlassCorner)
        Column(Modifier.fillMaxWidth().padding(padding), content = content)
    }
}

/** Coloured status/label chip. */
@Composable
fun Pill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Row(
        modifier
            .liquid(PillShape)
            .clip(PillShape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.22f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun Dot(color: Color, size: Int = 10) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}

/** Pulsing status dot used for live/running states. */
@Composable
fun LiveDot(
    color: Color,
    pulsing: Boolean = true,
    modifier: Modifier = Modifier.size(12.dp)
) {
    if (!pulsing) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        }
        return
    }
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "liveDot")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "pulse"
    )
    Canvas(modifier) {
        val r = size.minDimension / 2f
        drawCircle(color = color.copy(alpha = (1f - pulse) * 0.45f), radius = r * (0.5f + pulse * 0.5f))
        drawCircle(color = color, radius = r * 0.34f)
    }
}

@Composable
fun IconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    shapeRadius: Dp = 14.dp,
    iconSize: Dp = size * 0.5f
) {
    Box(
        modifier
            .size(size)
            .liquid(CircleShape)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.12f))
            .border(1.dp, tint.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Compact metric tile (icon badge + value + label). */
@Composable
fun StatTile(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val cs = MaterialTheme.colorScheme
    Row(
        // Not clickable, so no hover pill.
        modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IconBadge(icon, color, size = 36.dp, shapeRadius = 11.dp, iconSize = 18.dp)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            val valueStyle = MaterialTheme.typography.headlineMedium
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Narrow tiles (compact window / long values like "Every 7d") shrink slightly
                // instead of truncating the headline number.
                val fitted = when {
                    maxWidth < 80.dp -> valueStyle.copy(fontSize = 16.sp, lineHeight = 20.sp)
                    maxWidth < 94.dp -> valueStyle.copy(fontSize = 18.sp, lineHeight = 23.sp)
                    else -> valueStyle
                }
                Text(
                    value,
                    style = fitted,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Animated circular progress ring with gradient sweep and centred percentage. */
@Composable
fun ProgressRing(
    fraction: Float,
    label: String,
    track: Color,
    color: Color,
    modifier: Modifier = Modifier.size(128.dp),
    strokeWidth: Dp = 10.dp,
    caption: String? = null,
    accentColor: Color = BrandViolet
) {
    val f by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "ring"
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = strokeWidth.toPx()
            val arcSize = Size(size.width - w, size.height - w)
            val topLeft = Offset(w / 2, w / 2)
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(w, cap = StrokeCap.Round)
            )
            if (f > 0.004f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(w, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                label,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (caption != null) {
                Text(
                    caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Rounded gradient progress bar with smooth fill animation. */
@Composable
fun QuestLinearProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    color: Color = BrandPurple,
    accentColor: Color = BrandViolet,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant
) {
    val f by animateFloatAsState(
        progress.coerceIn(0f, 1f),
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "questBar"
    )
    Canvas(modifier.height(height)) {
        val h = size.height
        val radius = CornerRadius(h / 2f, h / 2f)
        drawRoundRect(color = trackColor, cornerRadius = radius)
        if (f > 0.004f) {
            val fillWidth = minOf(size.width, maxOf(size.width * f, h))
            drawRoundRect(
                color = color,
                topLeft = Offset.Zero,
                size = Size(fillWidth, h),
                cornerRadius = radius
            )
        }
    }
}

/** Primary call-to-action: purple gradient pill with press/hover feedback. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    height: Dp = 46.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp),
    fontSize: TextUnit = 14.sp
) {
    @Suppress("NAME_SHADOWING") val shape: Shape = PillShape
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val brush = if (enabled) {
        SolidColor(BrandPurple)
    } else {
        SolidColor(cs.surfaceVariant)
    }
    Box(
        modifier
            .height(height)
            .liquid(shape, enabled)
            .clip(shape)
            .background(brush)
            .hoverable(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (enabled) Color.White else cs.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text,
                color = if (enabled) Color.White else cs.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                fontSize = fontSize,
                maxLines = 1
            )
            if (trailingIcon != null) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    trailingIcon,
                    contentDescription = null,
                    tint = if (enabled) Color.White else cs.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

/** Secondary tinted / outlined button. */
@Composable
fun SoftButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    height: Dp = 44.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    fontSize: TextUnit = 14.sp
) {
    @Suppress("NAME_SHADOWING") val shape: Shape = PillShape
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    // Coloured buttons (their border shares the text colour) are filled solid; grey ones stay quiet.
    val filled = borderColor.copy(alpha = 1f) == tint.copy(alpha = 1f)
    val bg by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            filled && !enabled -> tint.copy(alpha = 0.40f)
            filled && hovered -> androidx.compose.ui.graphics.lerp(tint, Color.White, 0.12f)
            filled -> tint
            !enabled -> containerColor.copy(alpha = containerColor.alpha * 0.55f)
            hovered -> containerColor.copy(alpha = minOf(1f, containerColor.alpha + 0.08f))
            else -> containerColor
        },
        animationSpec = tween(160),
        label = "softButtonBg"
    )
    val label = if (filled) Color.White else tint
    val fg = if (enabled) label else label.copy(alpha = if (filled) 0.7f else 0.45f)
    Box(
        modifier
            .height(height)
            .liquid(shape, enabled)
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .border(1.dp, borderColor.copy(alpha = if (enabled) borderColor.alpha else borderColor.alpha * 0.5f), shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text,
                color = fg,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                fontSize = fontSize,
                maxLines = 1
            )
            if (trailingIcon != null) {
                Spacer(Modifier.width(5.dp))
                Icon(trailingIcon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            }
        }
    }
}

/** Square icon button with hover highlight. */
@Composable
fun SoftIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 38.dp,
    iconSize: Dp = 19.dp,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    shape: Shape = RoundedCornerShape(12.dp),
    containerColor: Color? = null
) {
    @Suppress("NAME_SHADOWING") val shape: Shape = PillShape
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            containerColor != null -> containerColor
            hovered && enabled -> cs.onSurface.copy(alpha = 0.08f)
            else -> Color.Transparent
        },
        animationSpec = tween(150),
        label = "iconButtonBg"
    )
    Box(
        modifier
            .size(size)
            .liquid(shape, enabled)
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = tint.copy(alpha = if (enabled) 1f else 0.4f),
            modifier = Modifier.size(iconSize)
        )
    }
}

/** Text link with an arrow, e.g. "View All →". */
@Composable
fun LinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = BrandPurple,
    icon: ImageVector = AppIcons.ArrowRight
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val alpha by animateFloatAsState(if (hovered) 1f else 0.88f, tween(150), label = "linkAlpha")
    Row(
        modifier
            .liquid(PillShape)
            .clip(PillShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            color = color.copy(alpha = alpha),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Spacer(Modifier.width(4.dp))
        Icon(icon, contentDescription = null, tint = color.copy(alpha = alpha), modifier = Modifier.size(14.dp))
    }
}

/** Equal-width segmented control with an animated purple selection. */
@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    icons: Map<T, ImageVector> = emptyMap()
) {
    val cs = MaterialTheme.colorScheme
    // One purple pill that follows the pointer while held, and bounces into place on release.
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val slider = rememberSlidingPill(selectedIndex, Size(1.08f, 1.3f))
    val lit by remember(slider) { derivedStateOf { slider.over } }
    val currentOptions by rememberUpdatedState(options)
    val dark = LocalExtra.current.isDark
    fun indexAt(x: Float, width: Int) =
        (x / width * currentOptions.size - 0.5f).coerceIn(0f, (currentOptions.size - 1).toFloat())
    Row(
        modifier
            // No stretch or clip here: only the pill moves, and it may swell past the track.
            .background(cs.surfaceVariant, PillShape)
            .border(1.dp, cs.outlineVariant, PillShape)
            .padding(4.dp)
            .holdToSlide(
                onDrag = { at, area -> slider.hold(indexAt(at.x, area.width)) },
                onDrop = { at, area ->
                    val on = indexAt(at.x, area.width).roundToInt()
                    slider.release(on)
                    onSelect(currentOptions[on].first)
                },
                onCancel = { slider.held = null }
            )
            .drawBehind {
                val gap = 4.dp.toPx()
                val width = (size.width - gap * (options.size - 1)) / options.size
                val centre = Offset(slider.at * (width + gap) + width / 2f, size.height / 2f)
                if (GLASS_PILL) drawGlassPill(slider, centre, Size(width, size.height), dark)
                else with(slider) { drawPill(centre, Size(width, size.height), BrandPurple) }
            }
            .pillLens(
                slider,
                vertical = false,
                centreOf = {
                    val gap = 4.dp.toPx()
                    val width = (it.width - gap * (currentOptions.size - 1)) / currentOptions.size
                    Offset(slider.at * (width + gap) + width / 2f, it.height / 2f)
                },
                baseOf = {
                    val gap = 4.dp.toPx()
                    Size((it.width - gap * (currentOptions.size - 1)) / currentOptions.size, it.height)
                }
            ),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, (value, label) ->
            val active = index == lit
            val fg by androidx.compose.animation.animateColorAsState(
                targetValue = if (active) (if (GLASS_PILL) pillInk() else Color.White) else cs.onSurfaceVariant,
                animationSpec = tween(200),
                label = "segmentFg"
            )
            Row(
                Modifier
                    .weight(1f)
                    .clickable(interactionSource = null, indication = null, role = Role.Tab) { onSelect(value) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                val icon = icons[value]
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    label,
                    color = fg,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

private val avatarCache = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

/** Fetches a remote avatar (Discord CDN) once per URL; null while loading or on failure. */
@Composable
private fun rememberRemoteAvatar(url: String?): ImageBitmap? {
    var bmp by remember(url) { mutableStateOf(url?.let { avatarCache[it] }) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) { bmp = null; return@LaunchedEffect }
        // Already downloaded this session: switching tabs shows it at once.
        if (bmp != null) return@LaunchedEffect
        bmp = withContext(Dispatchers.IO) {
            runCatching {
                Http.client.newCall(Request.Builder().url(url).build()).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val bytes = res.body?.bytes() ?: return@use null
                    ImageIO.read(ByteArrayInputStream(bytes))?.toComposeImageBitmap()
                }
            }.getOrNull()
        }
        bmp?.let { avatarCache[url] = it }
    }
    return bmp
}

/** Avatar with the account's Discord picture, falling back to the initial on a tinted disc. */
@Composable
fun AccountAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    highlighted: Boolean = true,
    avatarUrl: String? = null
) {
    val cs = MaterialTheme.colorScheme
    val brush = if (highlighted) {
        SolidColor(BrandPurple)
    } else {
        SolidColor(cs.surfaceVariant)
    }
    val avatar = rememberRemoteAvatar(avatarUrl)
    Box(
        modifier
            .size(size)
            .liquid(CircleShape)
            .clip(CircleShape)
            .background(brush)
            .border(1.5.dp, if (highlighted) Color.White.copy(alpha = 0.22f) else cs.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (avatar != null) {
            Image(
                bitmap = avatar,
                contentDescription = name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                name.take(1).uppercase().ifEmpty { "?" },
                color = if (highlighted) Color.White else cs.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.36f).sp
            )
        }
    }
}

/** Icon + title (+ optional subtitle) row for settings-style cards. */
@Composable
internal fun CardHeader(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = BrandPurple,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint, size = 36.dp, shapeRadius = 11.dp, iconSize = 18.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Spacer(Modifier.height(1.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** Screen-level title row. */
@Composable
internal fun PageHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/** Label/value row with an animated purple switch. */
@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    icon: ImageVector? = null,
    iconTint: Color = BrandPurple,
    onChange: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            // No outline or highlight of its own: it would double up with the card's edge.
            .clickable(interactionSource = null, indication = null) { onChange(!checked) }
            .padding(vertical = 9.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IconBadge(icon, iconTint, size = 36.dp, shapeRadius = 11.dp, iconSize = 17.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        QuestSwitch(checked = checked, onCheckedChange = onChange)
    }
}

/** App background: flat color, or the user's custom image dimmed just enough to stay readable. */
@Composable
fun QuestBackdrop(
    imagePath: String? = null,
    modifier: Modifier = Modifier,
    gradient: List<Color>? = null,
    glass: Boolean = false,
    frames: androidx.compose.runtime.State<ImageBitmap?>? = null
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val source = frames ?: rememberBackground(imagePath)
    val hasImage by remember(source) { derivedStateOf { source.value != null } }
    Box(modifier.fillMaxSize().background(cs.background)) {
        if (hasImage) {
            // Drawn on a canvas so each new video frame only redraws, without recomposing.
            Canvas(Modifier.fillMaxSize()) {
                val bitmap = source.value ?: return@Canvas
                val scale = maxOf(size.width / bitmap.width, size.height / bitmap.height)
                val width = (bitmap.width * scale).roundToInt()
                val height = (bitmap.height * scale).roundToInt()
                clipRect {
                    drawImage(
                        bitmap,
                        dstOffset = androidx.compose.ui.unit.IntOffset((size.width.roundToInt() - width) / 2, (size.height.roundToInt() - height) / 2),
                        dstSize = androidx.compose.ui.unit.IntSize(width, height)
                    )
                }
            }
            // Scrim keeps cards and text legible over busy wallpapers.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        // With glass in dark mode the dim is neutral black, to match the panels.
                        if (glass && extra.isDark) Color.Black.copy(alpha = 0.22f)
                        else cs.background.copy(alpha = if (glass) 0f else if (extra.isDark) 0.45f else 0.50f)
                    )
            )
        } else if (gradient != null) {
            // Blended into the base colour so text stays readable.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(gradient.map { androidx.compose.ui.graphics.lerp(cs.background, it, if (glass) GlassGradientMix else 0.25f) }))
            )
        }
    }
}

// ── Small formatting helpers shared by the screens ─────────────────────────────

internal fun relativeTime(at: Long): String {
    val diff = System.currentTimeMillis() - at
    val minutes = diff / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 60 * 24 -> "${(minutes / 60)}h ago"
        minutes < 60 * 24 * 7 -> "${(minutes / (60 * 24))}d ago"
        else -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
            .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(at))
    }
}

internal fun formatClock(seconds: Double): String {
    val s = seconds.toInt().coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

internal fun parseOrbs(reward: String?): Int {
    if (reward.isNullOrBlank()) return 0
    val match = Regex("(\\d[\\d,]*)\\s*orb", RegexOption.IGNORE_CASE).find(reward) ?: return 0
    return match.groupValues[1].replace(",", "").toIntOrNull() ?: 0
}

internal fun questStatusLabel(status: String): String = when (status.uppercase()) {
    "WAITING" -> "Waiting"
    "STARTING" -> "Starting"
    "WATCHING" -> "Watching"
    "PLAYING" -> "Playing"
    "COMPLETED" -> "Completed"
    "FAILED" -> "Failed"
    "SKIPPED" -> "Skipped"
    else -> status.lowercase().replaceFirstChar { it.uppercase() }
}
