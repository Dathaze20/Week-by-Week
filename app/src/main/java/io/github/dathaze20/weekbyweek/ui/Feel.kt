package io.github.dathaze20.weekbyweek.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * One line that shrinks until it fits, for tabs, dates and big numbers. Longer text should wrap instead.
 * From Family HQ. It starts over when the space changes, so turning the phone never leaves it small.
 */
@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = look.ink, maxLines: Int = 1, align: TextAlign? = null, minScale: Float = 0.5f) {
    var scale by remember(text, style) { mutableFloatStateOf(1f) }
    var ready by remember(text, style) { mutableStateOf(false) }
    Text(
        text, modifier.drawWithContent { if (ready) drawContent() }, color,
        style = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale),
        maxLines = maxLines, softWrap = maxLines > 1, textAlign = align,
        overflow = if (scale <= minScale) TextOverflow.Ellipsis else TextOverflow.Clip,
        onTextLayout = { if (it.hasVisualOverflow && scale > minScale) scale = (scale * 0.92f).coerceAtLeast(minScale) else ready = true },
    )
}

/** Taps you can feel, from Family HQ and PocketPad. Silent when turned off in settings. */
class Haptics(context: Context, var on: Boolean = true) {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)

    fun tap() = play(VibrationEffect.EFFECT_CLICK, 22, 200)
    fun tick() = play(VibrationEffect.EFFECT_TICK, 10, 110)
    fun success() {
        if (!on) return
        val times = longArrayOf(0, 18, 70, 32)
        vibrator?.let { it.vibrate(if (it.hasAmplitudeControl()) VibrationEffect.createWaveform(times, intArrayOf(0, 140, 0, 255), -1) else VibrationEffect.createWaveform(times, -1)) }
    }

    private fun play(effect: Int, ms: Long, strength: Int) {
        if (!on) return
        vibrator?.vibrate(if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(effect) else VibrationEffect.createOneShot(ms, strength))
    }
}

val LocalHaptics = staticCompositionLocalOf<Haptics?> { null }

private class Bit(val angle: Float, val speed: Float, val spin: Float, val color: Color, val w: Float, val h: Float)

/** A short burst after a shot is logged. [tick] changes to fire it. Android's "remove animations" setting skips it. */
@Composable
fun Celebration(tick: Int) {
    if (tick == 0) return
    val l = look
    val t = remember { Animatable(1f) }
    val bits = remember(tick) {
        val r = Random(tick)
        val colors = listOf(l.line1, l.line2, Color(0xFFFFC94D), l.brand)
        List(44) { Bit(-1.571f - 1.1f + r.nextFloat() * 2.2f, 0.5f + r.nextFloat(), r.nextFloat() * 720f - 360f, colors[it % colors.size], 8f + r.nextFloat() * 8f, 5f + r.nextFloat() * 5f) }
    }
    LaunchedEffect(tick) { t.snapTo(0f); t.animateTo(1f, tween(1200, easing = LinearEasing)) }
    Canvas(Modifier.fillMaxSize()) {
        val p = t.value
        if (p >= 1f) return@Canvas
        bits.forEach { b ->
            val d = size.minDimension * 0.6f * b.speed * p
            val at = Offset(size.width / 2 + cos(b.angle) * d, size.height * 0.8f + sin(b.angle) * d + size.height * 0.45f * p * p)
            rotate(b.spin * p, at) { drawRect(b.color.copy(alpha = 1f - p), Offset(at.x - b.w, at.y - b.h), Size(b.w * density / 1.6f, b.h * density / 1.6f)) }
        }
    }
}
