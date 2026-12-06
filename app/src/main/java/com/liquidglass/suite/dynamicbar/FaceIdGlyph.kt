package com.liquidglass.suite.dynamicbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import kotlin.math.sin

/** Timeline of the Face ID unlock animation (see [FaceIdUnlock]). */
object FaceIdPhases {
    const val TOTAL_MS = 1_050

    enum class Phase { Scanning, Processing, Done }

    private const val SCAN_END = 0.42f

    /** Just before the scan ends: [CameraRing] loops up to here while waiting. */
    const val SCAN_FRACTION = SCAN_END - 0.001f
    private const val PROCESS_END = 0.66f

    fun phase(t: Float): Phase = when {
        t < SCAN_END -> Phase.Scanning
        t < PROCESS_END -> Phase.Processing
        else -> Phase.Done
    }

    /** 0..1 progress inside the phase that [t] (0..1 over the whole animation) is in. */
    fun local(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return when (phase(c)) {
            Phase.Scanning -> c / SCAN_END
            Phase.Processing -> (c - SCAN_END) / (PROCESS_END - SCAN_END)
            Phase.Done -> (c - PROCESS_END) / (1f - PROCESS_END)
        }.coerceIn(0f, 1f)
    }
}

/**
 * The iPhone Face ID sequence in the island when the phone unlocks: the face
 * glyph with a scan line sweeping over it, its corners spinning into a ring
 * while it "processes", then a green tick that draws itself.
 */
@Composable
fun FaceIdUnlock(size: Dp, modifier: Modifier = Modifier, color: Color = Color.White) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(1f, tween(FaceIdPhases.TOTAL_MS, easing = LinearEasing))
    }
    val tickPath = remember { Path() }
    Canvas(modifier.size(size)) {
        val t = time.value
        val k = FaceIdPhases.local(t)
        when (FaceIdPhases.phase(t)) {
            FaceIdPhases.Phase.Scanning -> drawFace(color, k)
            FaceIdPhases.Phase.Processing -> drawRing(color, k)
            FaceIdPhases.Phase.Done -> drawTick(FaceIdGreen, k, tickPath)
        }
    }
}

/** The face glyph with the scan line going up and down, while waiting for the unlock. */
@Composable
fun FaceIdScanning(size: Dp, modifier: Modifier = Modifier, color: Color = Color.White) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "faceScan")
    val k by transition.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(1_100, easing = LinearEasing)),
        label = "faceScanK",
    )
    Canvas(modifier.size(size)) { drawFace(color, k) }
}

internal val FaceIdGreen = Color(0xFF34C759)

private fun DrawScope.drawFace(color: Color, k: Float) {
    val w = size.width
    val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val arm = w * 0.26f
    val inset = w * 0.06f
    // Four corner brackets.
    listOf(
        Triple(Offset(inset, inset), 1f, 1f),
        Triple(Offset(w - inset, inset), -1f, 1f),
        Triple(Offset(inset, w - inset), 1f, -1f),
        Triple(Offset(w - inset, w - inset), -1f, -1f),
    ).forEach { (corner, dx, dy) ->
        drawLine(color, corner, corner + Offset(arm * dx, 0f), stroke.width, StrokeCap.Round)
        drawLine(color, corner, corner + Offset(0f, arm * dy), stroke.width, StrokeCap.Round)
    }
    // Eyes, nose, smile.
    drawLine(color, Offset(w * 0.36f, w * 0.38f), Offset(w * 0.36f, w * 0.46f), stroke.width, StrokeCap.Round)
    drawLine(color, Offset(w * 0.64f, w * 0.38f), Offset(w * 0.64f, w * 0.46f), stroke.width, StrokeCap.Round)
    drawLine(color, Offset(w * 0.5f, w * 0.38f), Offset(w * 0.5f, w * 0.56f), stroke.width * 0.9f, StrokeCap.Round)
    drawArc(
        color, 20f, 140f, false,
        topLeft = Offset(w * 0.34f, w * 0.48f), size = Size(w * 0.32f, w * 0.2f), style = stroke,
    )
    // The scan line sweeping down and back up.
    val y = inset + (w - inset * 2) * (0.5f - 0.5f * kotlin.math.cos(k * 2f * Math.PI.toFloat()))
    drawLine(
        color.copy(alpha = 0.55f + 0.45f * sin(k * Math.PI.toFloat())),
        Offset(w * 0.12f, y), Offset(w * 0.88f, y), w * 0.05f, StrokeCap.Round,
    )
}

private fun DrawScope.drawRing(color: Color, k: Float) {
    val w = size.width
    val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round)
    rotate(k * 360f) {
        // Four arcs that close into a ring, like the corners rolling up.
        val gap = 60f * (1f - k)
        repeat(4) { i ->
            drawArc(
                color, i * 90f + gap / 2f, 90f - gap, false,
                topLeft = Offset(w * 0.12f, w * 0.12f), size = Size(w * 0.76f, w * 0.76f), style = stroke,
            )
        }
    }
}

private fun DrawScope.drawTick(color: Color, k: Float, path: Path, circle: Boolean = true) {
    val w = size.width
    if (circle) drawCircle(color, radius = w * 0.40f * (0.85f + 0.15f * k), style = Stroke(w * 0.08f))
    path.reset()
    path.moveTo(w * 0.30f, w * 0.52f)
    path.lineTo(w * 0.45f, w * 0.66f)
    path.lineTo(w * 0.71f, w * 0.38f)
    val measure = PathMeasure()
    measure.setPath(path, false)
    val partial = Path()
    measure.getSegment(0f, measure.length * k, partial, true)
    drawPath(partial, color, style = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * The end of the Face ID square, in three steps like iPhone: "processing" (a
 * ring with a bar spinning inside it), then the ring closes and a tick draws
 * itself inside: unlocked.
 */
@Composable
fun AuthDone(size: Dp, modifier: Modifier = Modifier, color: Color = Color.White) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(1f, tween(AUTH_DONE_MS, easing = LinearEasing))
    }
    val tickPath = remember { Path() }
    Canvas(modifier.size(size)) {
        val t = time.value
        if (t < AUTH_PROCESS_END) {
            drawProcessing(color, t / AUTH_PROCESS_END)
        } else {
            drawTick(color, ((t - AUTH_PROCESS_END) / (1f - AUTH_PROCESS_END)).coerceIn(0f, 1f), tickPath, circle = true)
        }
    }
}

/** A ring with a bar across it, turning: Face ID "processing". */
private fun DrawScope.drawProcessing(color: Color, k: Float) {
    val w = size.width
    val stroke = w * 0.08f
    val radius = w * 0.40f
    drawCircle(color, radius = radius, style = Stroke(stroke))
    rotate(-45f + k * 300f) {
        val c = Offset(w / 2f, w / 2f)
        drawLine(color, c - Offset(radius * 0.62f, 0f), c + Offset(radius * 0.62f, 0f), stroke, StrokeCap.Round)
    }
}

private const val AUTH_DONE_MS = 900
private const val AUTH_PROCESS_END = 0.45f

/** When the tick lands (for the success buzz). */
internal const val AUTH_TICK_DELAY_MS = 520L

/** Fingerprint ridges with a light sweeping up through them while it waits. */
@Composable
fun FingerprintScanning(size: Dp, modifier: Modifier = Modifier, color: Color = Color.White) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "fingerScan")
    val k by transition.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(1_200, easing = LinearEasing)),
        label = "fingerScanK",
    )
    Canvas(modifier.size(size)) { drawFingerprint(color, k) }
}

private fun DrawScope.drawFingerprint(color: Color, k: Float) {
    val w = size.width
    val center = Offset(w / 2f, w * 0.56f)
    val stroke = w * 0.06f
    val rings = 5
    for (i in 0 until rings) {
        val radius = w * (0.09f + i * 0.085f)
        // The highlight runs from the inside ring outwards.
        val lit = (1f - kotlin.math.abs(k * (rings + 1) - (i + 0.5f))).coerceIn(0f, 1f)
        val sweep = 230f - i * 12f
        drawArc(
            color.copy(alpha = 0.45f + 0.55f * lit),
            startAngle = 270f - sweep / 2f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
    drawLine(color, Offset(center.x, center.y - w * 0.02f), Offset(center.x, center.y + w * 0.16f), stroke, StrokeCap.Round)
}

/**
 * The small unlock: a ring that wraps the camera inside the island. Four arcs
 * spin round the lens (scanning), close into a ring, and the ring turns green.
 */
@Composable
fun CameraRing(size: Dp, scanning: Boolean, modifier: Modifier = Modifier) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(scanning) {
        if (scanning) {
            while (true) {
                time.snapTo(0f)
                time.animateTo(FaceIdPhases.SCAN_FRACTION, tween(900, easing = LinearEasing))
            }
        } else {
            time.animateTo(1f, tween(((1f - time.value) * FaceIdPhases.TOTAL_MS).toInt().coerceAtLeast(1), easing = LinearEasing))
        }
    }
    Canvas(modifier.size(size)) {
        val t = time.value
        val k = FaceIdPhases.local(t)
        val w = this.size.width
        val strokeWidth = w * 0.11f
        val inset = strokeWidth / 2f + w * 0.02f
        val box = Size(w - inset * 2, w - inset * 2)
        val origin = Offset(inset, inset)
        when (FaceIdPhases.phase(t)) {
            FaceIdPhases.Phase.Scanning -> rotate(k * 300f) {
                // Four short arcs, breathing like the Face ID corners.
                val sweep = 34f + 10f * sin(k * Math.PI.toFloat() * 2f)
                repeat(4) { i ->
                    drawArc(
                        Color.White.copy(alpha = 0.9f), i * 90f + 45f - sweep / 2f, sweep, false,
                        topLeft = origin, size = box, style = Stroke(strokeWidth, cap = StrokeCap.Round),
                    )
                }
            }
            FaceIdPhases.Phase.Processing -> rotate(300f + k * 120f) {
                val sweep = 34f + (90f - 34f) * k
                val color = lerpColor(Color.White, FaceIdGreen, k)
                repeat(4) { i ->
                    drawArc(
                        color, i * 90f + 45f - sweep / 2f, sweep, false,
                        topLeft = origin, size = box, style = Stroke(strokeWidth, cap = StrokeCap.Round),
                    )
                }
            }
            FaceIdPhases.Phase.Done -> {
                // Closed green ring with one soft pulse outwards.
                drawCircle(FaceIdGreen, radius = box.width / 2f, style = Stroke(strokeWidth))
                val pulse = (1f - k)
                drawCircle(
                    FaceIdGreen.copy(alpha = 0.45f * pulse),
                    radius = box.width / 2f + w * 0.12f * k,
                    style = Stroke(strokeWidth * 0.8f),
                )
            }
        }
    }
}

private fun lerpColor(a: Color, b: Color, f: Float): Color = Color(
    red = a.red + (b.red - a.red) * f,
    green = a.green + (b.green - a.green) * f,
    blue = a.blue + (b.blue - a.blue) * f,
    alpha = a.alpha + (b.alpha - a.alpha) * f,
)
