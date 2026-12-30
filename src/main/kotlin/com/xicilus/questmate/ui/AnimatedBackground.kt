package com.xicilus.questmate.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.xicilus.questmate.core.RunBus
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.ImageInfo

private val VideoTypes = setOf("mp4", "webm", "mkv", "mov", "avi", "m4v")

/** Frames closer together than this are skipped, which caps video at about 30 a second. */
private const val MinFrameGapMicros = 30_000L

/** Set while the window is hidden or minimized, so nothing is decoded for nobody. */
object BackgroundPlayback {
    @Volatile
    var paused = false
}

/**
 * The background at [path] as a picture that changes over time: a still image stays put,
 * an animated GIF or WebP and a video play in a loop. Videos are silent.
 */
@Composable
fun rememberBackground(path: String?, optimize: Boolean = true): State<ImageBitmap?> {
    val frame = remember(path, optimize) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path, optimize) {
        if (path == null) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            try {
                if (File(path).extension.lowercase() in VideoTypes) playVideo(path, frame, optimize) else playImage(path, frame, optimize)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                RunBus.log("Background couldn't be shown: ${e.message?.take(120)}")
            }
        }
    }
    return frame
}

/** Holds the last few frames and frees older ones, so native memory doesn't pile up. */
private class FrameRing {
    private val held = ArrayDeque<Bitmap>()

    fun make(width: Int, height: Int, pixels: ByteArray, rowBytes: Int, alpha: ColorAlphaType): ImageBitmap {
        val bitmap = Bitmap()
        bitmap.installPixels(ImageInfo(width, height, ColorType.BGRA_8888, alpha), pixels, rowBytes)
        held.addLast(bitmap)
        if (held.size > 4) held.removeFirst().close()
        return bitmap.asComposeImageBitmap()
    }
}

/** How much a [width] x [height] picture can shrink and still cover the biggest screen pixel for pixel. */
private fun screenScale(width: Int, height: Int): Float {
    val screens = runCatching {
        java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.displayMode }
    }.getOrNull()
    val screenWidth = screens?.maxOfOrNull { it.width } ?: 1920
    val screenHeight = screens?.maxOfOrNull { it.height } ?: 1080
    // Never enlarges: small pictures are left as they are.
    return maxOf(screenWidth.toFloat() / width, screenHeight.toFloat() / height).coerceAtMost(1f)
}

/** A wallpaper bigger than the screen costs speed and memory for detail nobody can see. */
private fun fitToScreen(image: org.jetbrains.skia.Image): org.jetbrains.skia.Image {
    val scale = screenScale(image.width, image.height)
    if (scale >= 1f) return image
    val width = (image.width * scale).toInt()
    val height = (image.height * scale).toInt()
    val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(width, height)
    surface.canvas.drawImageRect(
        image,
        org.jetbrains.skia.Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
        org.jetbrains.skia.Rect.makeWH(width.toFloat(), height.toFloat()),
        org.jetbrains.skia.SamplingMode.MITCHELL,
        null,
        true
    )
    return surface.makeImageSnapshot()
}

private suspend fun playImage(path: String, frame: MutableState<ImageBitmap?>, optimize: Boolean) {
    val bytes = File(path).readBytes()
    val codec = Codec.makeFromData(Data.makeFromBytes(bytes))
    if (codec.frameCount <= 1) {
        val image = org.jetbrains.skia.Image.makeFromEncoded(bytes)
        frame.value = (if (optimize) fitToScreen(image) else image).toComposeImageBitmap()
        return
    }
    val info = ImageInfo(codec.width, codec.height, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
    val canvas = Bitmap()
    canvas.allocPixels(info)
    val frames = codec.framesInfo
    val ring = FrameRing()
    var index = 0
    while (true) {
        while (BackgroundPlayback.paused) delay(300)
        val started = System.currentTimeMillis()
        // Building on the previous frame is much faster than decoding the chain again.
        val reused = index > 0 && frames[index].requiredFrame >= 0 &&
            runCatching { codec.readPixels(canvas, index, index - 1) }.isSuccess
        if (!reused) codec.readPixels(canvas, index)
        val pixels = canvas.readPixels(info, info.minRowBytes) ?: return
        frame.value = ring.make(info.width, info.height, pixels, info.minRowBytes, ColorAlphaType.PREMUL)
        // Like browsers, treat a missing or tiny delay as a tenth of a second.
        val wait = frames[index].duration.takeIf { it > 10 } ?: 100
        delay((wait - (System.currentTimeMillis() - started)).coerceAtLeast(5))
        index = (index + 1) % codec.frameCount
    }
}

private suspend fun playVideo(path: String, frame: MutableState<ImageBitmap?>, optimize: Boolean) {
    // Videos bigger than the screen are converted at screen size, which saves a lot of copying.
    val grabber = FFmpegFrameGrabber(path)
    try {
        grabber.pixelFormat = avutil.AV_PIX_FMT_BGRA
        // Decode on every processor core instead of one.
        grabber.setVideoOption("threads", "0")
        grabber.start()
        val scale = if (optimize) screenScale(grabber.imageWidth, grabber.imageHeight) else 1f
        if (scale < 1f) {
            val width = (grabber.imageWidth * scale).toInt() / 2 * 2
            val height = (grabber.imageHeight * scale).toInt() / 2 * 2
            grabber.stop()
            grabber.imageWidth = width
            grabber.imageHeight = height
            grabber.start()
        }

        // Only about 30 frames a second are shown, so a 60 fps video has every other frame
        // decoded but never converted to a picture.
        val spare = ((grabber.frameRate / 30.0 + 0.05).toInt() - 1).coerceIn(0, 3)
        fun pass() = grabber.grabFrame(false, true, false, false)

        val ring = FrameRing()
        var pixels = ByteArray(0)
        var clockStart = System.nanoTime()
        var firstStamp = -1L
        var lastStamp = -1L
        var read = 0
        while (true) {
            if (BackgroundPlayback.paused) {
                val pausedAt = System.nanoTime()
                while (BackgroundPlayback.paused) delay(300)
                clockStart += System.nanoTime() - pausedAt
            }
            val next = grabber.grabImage()
            if (next == null) {
                // End of the video: start over. Give up if nothing could be read at all.
                if (read == 0) return
                grabber.restart()
                clockStart = System.nanoTime()
                firstStamp = -1L
                lastStamp = -1L
                read = 0
                continue
            }
            read++
            val stamp = next.timestamp
            if (lastStamp >= 0 && stamp - lastStamp < MinFrameGapMicros) continue
            lastStamp = stamp
            if (firstStamp < 0) firstStamp = stamp
            val due = (stamp - firstStamp) - (System.nanoTime() - clockStart) / 1000
            val late = due < -80_000
            delay((due / 1000).coerceIn(1, 1000))
            val buffer = next.image[0] as ByteBuffer
            val rowBytes = next.imageStride
            // The bitmap takes its own copy, so one array serves every frame.
            if (pixels.size != rowBytes * next.imageHeight) pixels = ByteArray(rowBytes * next.imageHeight)
            buffer.position(0)
            buffer.get(pixels, 0, minOf(pixels.size, buffer.remaining()))
            frame.value = ring.make(next.imageWidth, next.imageHeight, pixels, rowBytes, ColorAlphaType.OPAQUE)
            // Skipped only now, because grabbing reuses the frame just read. When running behind,
            // one more is dropped so the video keeps its speed.
            repeat(spare + if (late) 1 else 0) { pass() }
        }
    } finally {
        runCatching { grabber.stop() }
        runCatching { grabber.release() }
    }
}
