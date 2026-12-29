package com.xicilus.questmate.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val Choices = listOf("6470F3", "A558E8", "EB459E", "FF5F6D", "FF8008", "FFC837", "00F5A0", "00D4FF", "057DF5", "231B66")
private val Accents = listOf("7C5CFF", "5865F2", "2563EB", "0F766E", "15803D", "B45309", "C2410C", "DB2777", "DC2626")
private const val DefaultGradient = "6470F3,A558E8,EB459E"
private val Rainbow = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

private fun colorOf(hex: String) = Color(0xFF000000 or hex.toLong(16))
private fun hexOf(color: Color) = "%06X".format(color.toArgb() and 0xFFFFFF)

/** The three saved colours, or null when the gradient is off or the saved text is unreadable. */
fun gradientColors(saved: String?): List<Color>? =
    saved?.let { text -> runCatching { text.split(",").map(::colorOf) }.getOrNull() }?.takeIf { it.size == 3 }

/** Preset swatches plus a rainbow one that opens the colour wheel. */
@Composable
private fun SwatchRow(presets: List<String>, current: String, size: Int, name: String, onPick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var wheelOpen by remember { mutableStateOf(false) }
    val custom = current !in presets
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        presets.forEach { hex ->
            Box(
                Modifier.size(size.dp).clip(CircleShape).background(colorOf(hex))
                    .border(if (hex == current) 3.dp else 0.dp, if (hex == current) cs.onSurface else Color.Transparent, CircleShape)
                    .clickable(onClickLabel = "$name #$hex") { onPick(hex) }
            )
        }
        Box(
            Modifier.size(size.dp).clip(CircleShape).background(Brush.sweepGradient(Rainbow))
                .border(if (custom) 3.dp else 0.dp, if (custom) cs.onSurface else Color.Transparent, CircleShape)
                .clickable(onClickLabel = "$name: custom colour") { wheelOpen = true }
        )
    }
    if (wheelOpen) {
        ColorWheelDialog(current, onClose = { wheelOpen = false }) {
            onPick(it)
            wheelOpen = false
        }
    }
}

@Composable
private fun ColorWheelDialog(initial: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    val start = remember {
        val rgb = initial.toInt(16)
        java.awt.Color.RGBtoHSB(rgb shr 16 and 255, rgb shr 8 and 255, rgb and 255, null)
    }
    var hue by remember { mutableStateOf(start[0] * 360f) }
    var saturation by remember { mutableStateOf(start[1]) }
    var brightness by remember { mutableStateOf(start[2]) }
    var text by remember { mutableStateOf(initial) }

    fun sync() {
        text = hexOf(Color.hsv(hue, saturation, brightness))
    }
    fun pick(at: Offset, side: Float) {
        val radius = side / 2f
        val dx = at.x - radius
        val dy = at.y - radius
        hue = (Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 360f) % 360f
        saturation = (hypot(dx, dy) / radius).coerceIn(0f, 1f)
        sync()
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Custom colour") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(
                    Modifier.size(200.dp)
                        .pointerInput(Unit) { detectTapGestures { pick(it, size.width.toFloat()) } }
                        .pointerInput(Unit) { detectDragGestures { change, _ -> pick(change.position, size.width.toFloat()) } }
                ) {
                    val radius = size.minDimension / 2f
                    drawCircle(Brush.sweepGradient(Rainbow))
                    drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), radius = radius))
                    drawCircle(Color.Black.copy(alpha = 1f - brightness))
                    val angle = Math.toRadians(hue.toDouble())
                    val marker = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (radius * saturation)
                    drawCircle(Color.Black, 8.dp.toPx(), marker, style = Stroke(4.dp.toPx()))
                    drawCircle(Color.White, 8.dp.toPx(), marker, style = Stroke(2.dp.toPx()))
                }
                VSpace(12)
                Text("Brightness", style = MaterialTheme.typography.labelMedium)
                Slider(brightness, onValueChange = { brightness = it; sync() })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(Color.hsv(hue, saturation, brightness)))
                    HSpace(12)
                    OutlinedTextField(
                        value = text,
                        onValueChange = { typed ->
                            text = typed.removePrefix("#").filter { it.isDigit() || it.uppercaseChar() in 'A'..'F' }.take(6).uppercase()
                            if (text.length == 6) {
                                val rgb = text.toInt(16)
                                val hsb = java.awt.Color.RGBtoHSB(rgb shr 16 and 255, rgb shr 8 and 255, rgb and 255, null)
                                hue = hsb[0] * 360f
                                saturation = hsb[1]
                                brightness = hsb[2]
                            }
                        },
                        label = { Text("Hex") },
                        prefix = { Text("#") },
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(hexOf(Color.hsv(hue, saturation, brightness))) }) { Text("Use colour") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}

/** Accent colour swatches. Very pale custom colours make white button text hard to read. */
@Composable
fun AccentPicker(saved: String?, onChange: (String?) -> Unit) {
    Text("Accent colour", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    VSpace(8)
    SwatchRow(Accents, saved ?: Accents.first(), 24, "Accent") { onChange(it) }
}

/** On/off switch plus one row of swatches for each of the three colours. */
@Composable
fun GradientPicker(saved: String?, onChange: (String?) -> Unit) {
    ToggleRow(
        title = "3-colour gradient",
        subtitle = "Shown when no background image is set",
        checked = saved != null,
        onChange = { on -> onChange(if (on) DefaultGradient else null) }
    )
    if (saved == null) return
    val picked = saved.split(",")
    picked.forEachIndexed { slot, current ->
        VSpace(8)
        SwatchRow(Choices, current, 22, "Colour ${slot + 1}") { hex ->
            onChange(picked.toMutableList().also { it[slot] = hex }.joinToString(","))
        }
    }
}
