package ca.amandeep.bcbpscanner.ui.boardingpass

import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import ca.amandeep.bcbpscanner.R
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
    // A late poster expands the ticket, while a cached one already has its space.
    val stamped = motion != null || LocalInspectionMode.current
    val reveal = remember(readyAtOpen, stamped) { Animatable(if (readyAtOpen && stamped) 1f else 0f) }
    // Freeze the header bounds if the ticket starts closing during a download or reveal.
    val closing = motion?.visibility?.transition?.targetState == EnterExitState.PostExit
    LaunchedEffect(reveal, closing) {
        if (!closing && reveal.value < 1f) {
            reveal.animateTo(
                1f,
                tween(
                    durationMillis = if (readyAtOpen) CACHED_FADE else REVEAL_DURATION,
                    delayMillis = if (readyAtOpen) 70 else 0,
                    easing = LinearEasing,
                ),
            )
        }
    }
    val heightEasing = if (motion == null) revealEasing else savedRevealEasing
    val visibleFraction by remember(reveal, heightEasing) {
        derivedStateOf { if (readyAtOpen) 1f else heightEasing.transform(reveal.value) }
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
            .posterTransition(motion)
            .graphicsLayer {
                alpha = when {
                    readyAtOpen -> reveal.value
                    motion != null -> LinearOutSlowInEasing.transform(reveal.value)
                    else -> (1f - (1f - reveal.value) * REVEAL_DURATION / LATE_FADE).coerceIn(0f, 1f)
                }
            },
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawImage(artwork, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        }
        // A missing date should never appear as today's date on a scanned pass.
        if (date != null) {
            val impression = remember(stampSeed) { Impression(stampSeed) }
            val placement = Modifier.align(AbsoluteAlignment.TopRight).graphicsLayer {
                translationX = size.height * impression.dx
                translationY = size.height * impression.dy
            }
            // Only flight log entries have a shared ticket transition. Their ink is already dry.
            if (stamped) {
                Postmark(airport, date, impression, placement.fillMaxWidth(0.28f).aspectRatio(1.12f))
            } else {
                NewStamp(airport, date, impression, placement)
            }
        }
    }
}

// Bring the illustration in with the airline logo, before the smaller ticket text.
@Composable
private fun Modifier.posterTransition(motion: TicketTransition?): Modifier {
    if (motion == null) return this
    return with(motion.visibility) {
        animateEnterExit(
            enter = fadeIn(tween(230, delayMillis = 100)),
            exit = fadeOut(tween(155, delayMillis = 35)),
        )
    }
}

@Composable
private fun NewStamp(airport: String, date: LocalDate, impression: Impression, modifier: Modifier = Modifier) {
    // Restore a finished impression after recreation or paging away, never a second strike.
    var tapped by rememberSaveable(impression.seed) { mutableStateOf(false) }
    val elapsed = remember(impression) { Animatable(if (tapped) STAMP_DURATION.toFloat() else -HINT_FADE.toFloat()) }
    val view = LocalView.current
    LaunchedEffect(elapsed, tapped) {
        if (!tapped || elapsed.value >= STAMP_DURATION) return@LaunchedEffect
        var contacted = false
        elapsed.animateTo(STAMP_DURATION.toFloat(), tween(HINT_FADE + STAMP_DURATION, easing = LinearEasing)) {
            if (!contacted && value >= CONTACT) {
                contacted = true
                if (value < STAMP_DURATION) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }
    val showHint by remember(elapsed) { derivedStateOf { elapsed.value < 0f } }
    val finished by remember(elapsed) { derivedStateOf { elapsed.value >= STAMP_DURATION } }
    Box(modifier.fillMaxWidth(0.5f).aspectRatio(2f), contentAlignment = AbsoluteAlignment.TopRight) {
        val seal = Modifier.fillMaxWidth(0.56f).aspectRatio(1.12f)
        if (showHint) {
            StampHint(
                impression,
                enabled = !tapped,
                onTap = { tapped = true },
                modifier = seal.graphicsLayer { alpha = -elapsed.value / HINT_FADE },
            )
        }
        // Prepare both layers before the tap so contact only changes their drawing.
        Postmark(airport, date, impression, seal.graphicsLayer { alpha = if (elapsed.value >= CONTACT) 1f else 0f })
        if (!finished) StampHead(elapsed, Modifier.matchParentSize())
    }
}

@Composable
private fun StampHint(impression: Impression, enabled: Boolean, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(pulse) {
        repeat(2) {
            pulse.animateTo(1f, tween(1800))
            pulse.animateTo(0f, tween(1800))
        }
    }
    val label = stringResource(R.string.boarding_pass_tap_stamp)
    val lines = label.uppercase(LocalConfiguration.current.locales[0]).lines()
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampInk.toArgb()
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.04f
        }
    }
    Canvas(
        modifier.semantics { contentDescription = label.replace('\n', ' ') }
            .clickable(interactionSource = null, indication = null, enabled = enabled, role = Role.Button, onClick = onTap)
            .graphicsLayer {
                alpha = 0.62f + 0.18f * pulse.value
                rotationZ = impression.angle
                transformOrigin = TransformOrigin(0.45f, STAMP_CENTER_Y)
            },
    ) {
        val origin = Offset(size.width * 0.45f, size.height * STAMP_CENTER_Y)
        val r = size.height * STAMP_RADIUS
        val dash = PathEffect.dashPathEffect(floatArrayOf(r * 0.07f, r * 0.12f))
        drawCircle(stampInk, r, origin, style = Stroke(r * 0.038f, cap = StrokeCap.Round, pathEffect = dash))
        drawWaves(origin, r, stampInk.copy(alpha = 0.54f))
        val star = origin - Offset(0f, r * 0.56f)
        val ray = r * 0.13f
        val sparkle = Path().apply {
            moveTo(star.x, star.y - ray)
            quadraticTo(star.x, star.y, star.x + ray, star.y)
            quadraticTo(star.x, star.y, star.x, star.y + ray)
            quadraticTo(star.x, star.y, star.x - ray, star.y)
            quadraticTo(star.x, star.y, star.x, star.y - ray)
        }
        drawPath(sparkle, stampInk)
        lines.forEachIndexed { index, line ->
            paint.textSize = r * if (index == 0) 0.29f else 0.35f
            val baseline = origin.y + r * (index * 0.42f - 0.06f)
            drawContext.canvas.nativeCanvas.drawText(line, origin.x, baseline, paint)
        }
    }
}

private fun DrawScope.drawWaves(origin: Offset, r: Float, ink: Color) {
    for (i in -1..1) {
        val x = origin.x + r * 0.99f
        val y = origin.y + i * r * 0.24f
        val wave = Path().apply {
            moveTo(x, y)
            relativeCubicTo(0.30f * r, 0.26f * r, 0.64f * r, -0.26f * r, 1.02f * r, 0f)
        }
        drawPath(wave, ink, style = Stroke(r * 0.041f))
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
    impression: Impression,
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
                alpha = impression.opacity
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
            drawWaves(origin, r, stampInk)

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
private val savedRevealEasing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)
private val revealEasing = CubicBezierEasing(0.15f, 1f, 0.3f, 1f)
private const val HINT_FADE = 100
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
