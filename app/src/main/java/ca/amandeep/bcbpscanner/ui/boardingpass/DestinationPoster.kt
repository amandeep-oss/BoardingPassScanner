package ca.amandeep.bcbpscanner.ui.boardingpass

import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun destinationPoster(airport: String, store: PosterStore): ImageBitmap? {
    var image by remember(airport) { mutableStateOf(store.cached(airport)) }
    LaunchedEffect(airport) {
        if (image == null) image = store.request(airport).await()
    }
    return image
}

@Composable
internal fun DestinationPoster(
    artwork: ImageBitmap,
    airport: String,
    date: LocalDate?,
    motion: TicketTransition?,
    readyAtOpen: Boolean,
    stampSeed: Int,
) {
    // Zero is the start of the stamp approach. Keep the original timing on cache hits.
    val leadIn = if (readyAtOpen) CACHED_FADE - 90 else REVEAL_DURATION
    val fade = if (readyAtOpen) CACHED_FADE else LATE_FADE
    val fadeStart = if (readyAtOpen) -leadIn else -fade
    // Only log entries have a shared ticket transition. Their ink is already dry.
    val saved = motion != null
    var contacted by rememberSaveable(stampSeed) { mutableStateOf(false) }
    val view = LocalView.current
    val impression = remember(stampSeed) { Impression(stampSeed) }
    val elapsed = remember(stampSeed, leadIn) {
        Animatable(if (readyAtOpen && (saved || contacted)) STAMP_DURATION.toFloat() else -leadIn.toFloat())
    }
    // Stop remeasuring the ticket once only the stamp is moving.
    val visibleFraction by remember(elapsed) {
        derivedStateOf {
            if (readyAtOpen) 1f else revealEasing.transform(((elapsed.value + leadIn) / leadIn).coerceIn(0f, 1f))
        }
    }
    LaunchedEffect(elapsed) {
        if (elapsed.value >= STAMP_DURATION) return@LaunchedEffect
        val strike = date != null && !saved && !contacted
        val end = if (strike) STAMP_DURATION else fadeStart + fade
        val delay = when {
            !readyAtOpen -> 0
            motion == null -> 70
            else -> 140
        }
        elapsed.animateTo(
            end.toFloat(),
            tween(leadIn + end, delayMillis = delay, easing = LinearEasing),
        ) {
            if (strike && !contacted && value >= CONTACT) {
                contacted = true
                // With system animations disabled Compose jumps directly to the end.
                if (value < STAMP_DURATION) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }
    Box(
        Modifier.fillMaxWidth().clipToBounds()
            .layout { measurable, constraints ->
                val poster = measurable.measure(constraints)
                val height = (poster.height * visibleFraction).roundToInt()
                // Expose the bottom of the full-size illustration first, without scaling it.
                layout(poster.width, height) { poster.place(0, height - poster.height) }
            }
            .aspectRatio(POSTER_ASPECT_RATIO)
            .ticketDetail(motion)
            .graphicsLayer { alpha = ((elapsed.value - fadeStart) / fade).coerceIn(0f, 1f) },
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawImage(artwork, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        }
        // A missing date should never appear as today's date on a scanned pass.
        if (date != null) {
            val placement = Modifier.align(AbsoluteAlignment.TopRight).graphicsLayer {
                translationX = size.height * impression.dx
                translationY = size.height * impression.dy
            }
            Postmark(
                airport,
                date,
                elapsed,
                impression,
                alreadyStamped = saved,
                modifier = placement.fillMaxWidth(0.28f).aspectRatio(1.12f),
            )
            if (!saved) StampHead(elapsed, placement.fillMaxWidth(0.5f).aspectRatio(2f))
        }
    }
}

private val postmarkDate = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
private val stampInk = Color(0xFF142D48)

// Both stamp layers are 270 units high on the 1080 × 432 poster.
private const val STAMP_CENTER_Y = 121f / 270f
private const val STAMP_SCALE = 0.92f
private const val STAMP_RADIUS = 0.36f * STAMP_SCALE

private class Impression(val seed: Int) {
    private val random = Random(seed)
    val angle = -15f + random.nextFloat() * 6f
    val opacity = 0.90f + random.nextFloat() * 0.075f
    val dx = (random.nextFloat() - 0.5f) * 0.06f
    val dy = (random.nextFloat() - 0.5f) * 0.045f
    val wornAt = if (random.nextInt(3) == 0) random.nextFloat() * 360f else null
}

@Composable
private fun Postmark(
    airport: String,
    date: LocalDate,
    elapsed: Animatable<Float, *>,
    impression: Impression,
    alreadyStamped: Boolean,
    modifier: Modifier = Modifier,
) {
    val day = remember(date) { date.format(postmarkDate).uppercase(Locale.ENGLISH) }
    val lettering = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampInk.toArgb()
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    // The seal moves, but its ink stays fixed on the paper from the instant of contact.
    Box(modifier) {
        Canvas(
            Modifier.matchParentSize().graphicsLayer {
                alpha = if (alreadyStamped || elapsed.value >= CONTACT) impression.opacity else 0f
                rotationZ = impression.angle
                transformOrigin = TransformOrigin(0.45f, STAMP_CENTER_Y)
            },
        ) {
            val origin = Offset(size.width * 0.45f, size.height * STAMP_CENTER_Y)
            // Keep the lettering and ink weight independent of the ring padding.
            val unit = size.height * 0.36f
            val r = size.height * STAMP_RADIUS
            drawCircle(stampInk, r, origin, style = Stroke(unit * 0.052f))
            drawCircle(stampInk, r * 0.906f, origin, style = Stroke(unit * 0.023f))
            for (i in -1..1) {
                val x = origin.x + r * 0.99f
                val y = origin.y + i * r * 0.24f
                val wave = Path().apply {
                    moveTo(x, y)
                    relativeCubicTo(0.30f * r, 0.26f * r, 0.64f * r, -0.26f * r, 1.02f * r, 0f)
                }
                drawPath(wave, stampInk, style = Stroke(unit * 0.038f))
            }

            fun line(text: String, offset: Float, fontSize: Float) {
                lettering.textSize = unit * fontSize
                val baseline = origin.y + unit * offset - (lettering.ascent() + lettering.descent()) / 2
                drawContext.canvas.nativeCanvas.drawText(text, origin.x, baseline, lettering)
            }
            line(airport, -0.415f, 0.43f)
            line(day, 0f, 0.36f)
            line(date.year.toString(), 0.405f, 0.365f)

            // Break up the ink slightly without changing the grain between frames.
            val grain = Random(impression.seed)
            impression.wornAt?.let { start ->
                repeat(12) {
                    drawArc(
                        Color.Black,
                        start + grain.nextFloat() * 24f,
                        1f + grain.nextFloat() * 3f,
                        false,
                        origin - Offset(r, r),
                        Size(2f * r, 2f * r),
                        alpha = 0.38f,
                        style = Stroke(unit * 0.065f),
                        blendMode = BlendMode.DstOut,
                    )
                }
            }
            val spots = List(480) {
                origin + Offset(grain.nextFloat() * 2.8f - 1.1f, grain.nextFloat() * 2.2f - 1.1f) * r
            }
            drawPoints(spots, PointMode.Points, Color.Black, strokeWidth = r * 0.032f, alpha = 0.48f, blendMode = BlendMode.DstOut)
        }
    }
}

internal const val POSTER_ASPECT_RATIO = 2.5f
private const val CACHED_FADE = 480
private const val REVEAL_DURATION = 300
private const val LATE_FADE = 250
private val revealEasing = CubicBezierEasing(0.15f, 1f, 0.3f, 1f)
private const val CONTACT = 220
private const val RELEASE = CONTACT + 50
private const val STAMP_DURATION = RELEASE + 215
private const val MAX_TILT = 44f * PI.toFloat() / 180f

// Keep the approach readable, then accelerate into the paper. The return starts briskly.
private val approach = CubicBezierEasing(0.32f, 0.18f, 0.68f, 0.28f)
private val liftOff = CubicBezierEasing(0.24f, 0.55f, 0.55f, 0.92f)

private fun stampLift(time: Float) = when {
    time <= 0f -> 1f
    time < CONTACT -> 1f - approach.transform(time / CONTACT)
    time < RELEASE -> 0f
    else -> liftOff.transform(((time - RELEASE) / (STAMP_DURATION - RELEASE)).coerceAtMost(1f))
}

private fun stampOpacity(time: Float) = minOf(time / 65f, (STAMP_DURATION - time) / 110f).coerceIn(0f, 1f)

// Give the handle room to travel to the left. The seal is 15.4% of the poster width from the right.
@Composable
private fun StampHead(elapsed: Animatable<Float, *>, modifier: Modifier = Modifier) {
    val neck = remember { Path() }
    val pivot = TransformOrigin(0.692f, STAMP_CENTER_Y)
    Box(modifier) {
        Canvas(
            Modifier.matchParentSize().graphicsLayer {
                val lift = stampLift(elapsed.value)
                transformOrigin = pivot
                val radius = size.height * STAMP_RADIUS
                translationX = -radius * 0.63f * lift * lift
                translationY = radius * (0.05f + lift * 0.3f)
                scaleX = 1f + lift * 0.45f
                scaleY = scaleX
                alpha = (1f - lift) * stampOpacity(elapsed.value)
            },
        ) {
            val origin = Offset(size.width * pivot.pivotFractionX, size.height * pivot.pivotFractionY)
            val spread = size.height * 0.43f * STAMP_SCALE
            drawCircle(Brush.radialGradient(listOf(Color(0xAA251308), Color.Transparent), origin, spread), spread, origin)
        }
        Canvas(
            Modifier.matchParentSize().graphicsLayer {
                val lift = stampLift(elapsed.value)
                transformOrigin = pivot
                val radius = size.height * STAMP_RADIUS
                // Straight at contact, arcing away as the handle lifts.
                translationX = -radius * 0.82f * lift * lift
                translationY = radius * 0.11f * lift
                scaleX = 1f + lift * 0.16f
                scaleY = scaleX
                alpha = stampOpacity(elapsed.value)
            },
        ) {
            val time = elapsed.value
            if (time <= 0f || time >= STAMP_DURATION) return@Canvas
            // Tie the handle angle to the pad height so they land on the same frame.
            val lift = stampLift(time)
            val tilt = lift * (2f - lift)
            val r = size.height * 0.375f * STAMP_SCALE
            withTransform({
                translate(size.width * pivot.pivotFractionX, size.height * pivot.pivotFractionY)
                rotate(-67f, Offset.Zero)
                scale(r, r, Offset.Zero)
            }) {
                drawStamp(tilt * MAX_TILT, neck)
            }
        }
    }
}

// Project a tilted cylinder onto the poster. At zero tilt the circular pad
// covers the whole seal and the handle is viewed directly from above.
private fun DrawScope.drawStamp(angle: Float, neck: Path) {
    val rise = sin(angle)
    val depth = cos(angle)

    fun disc(height: Float, radius: Float, color: Color) {
        val halfHeight = radius * depth
        drawOval(color, Offset(-radius, -height * rise - halfHeight), Size(2f * radius, 2f * halfHeight))
    }

    disc(0f, 1f, Color(0xFF271C1B))
    disc(0.11f, 1f, Color(0xFF59352C))
    disc(0.19f, 1f, Color(0xFF49210F))
    drawRect(wood, Offset(-1f, -0.46f * rise), Size(2f, 0.27f * rise))
    drawOval(wood, Offset(-1f, -0.19f * rise - depth), Size(2f, 2f * depth))
    disc(0.46f, 1f, Color(0xFFE69F58))
    disc(0.47f, 0.95f, Color(0xFFAF5E2A))
    disc(0.48f, 0.89f, Color(0xFF88411F))
    disc(0.49f, 0.865f, Color(0xFFC77838))
    disc(0.50f, 0.48f, Color(0xFF6F3214))
    disc(0.54f, 0.42f, Color(0xFFE2A451))

    neck.apply {
        rewind()
        moveTo(-0.36f, -0.54f * rise)
        quadraticTo(-0.14f, -1.04f * rise, -0.49f, -1.62f * rise)
        lineTo(0.49f, -1.62f * rise)
        quadraticTo(0.14f, -1.04f * rise, 0.36f, -0.54f * rise)
        close()
    }
    drawPath(neck, wood)
    val knob = Offset(0f, -1.75f * rise)
    withTransform({ translate(knob.x, knob.y) }) {
        drawCircle(finish, 0.55f, Offset.Zero)
        drawCircle(Color(0x66FFF3CC), 0.078f, Offset(-0.24f, -0.18f))
    }
}

private val wood = Brush.horizontalGradient(
    listOf(Color(0xFF612707), Color(0xFFD98943), Color(0xFFA14A1B), Color(0xFF48200F)),
    -1f,
    1f,
)
private val finish = Brush.radialGradient(
    listOf(Color(0xFFFFBF74), Color(0xFFB85B23), Color(0xFF52200E)),
    Offset(-0.24f, -0.18f),
    0.91f,
)
