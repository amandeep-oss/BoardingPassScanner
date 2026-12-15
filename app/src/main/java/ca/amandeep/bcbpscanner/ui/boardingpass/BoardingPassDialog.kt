package ca.amandeep.bcbpscanner.ui.boardingpass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import ca.amandeep.bcbpscanner.R
import kotlinx.coroutines.launch

// The header reports the difference between its visible and reserved height.
internal val posterAnchor = HorizontalAlignmentLine(::minOf)
internal val ticketShape = RoundedCornerShape(32.dp)
internal val ticketSize = Modifier.safeDrawingPadding().padding(vertical = 16.dp)
    .widthIn(max = 520.dp).fillMaxWidth(0.92f)
    .layout { measurable, constraints ->
        val ticket = measurable.measure(constraints)
        val anchor = ticket[posterAnchor].takeUnless { it == AlignmentLine.Unspecified } ?: 0
        // Reserve transparent space outside the surface, keeping its bottom edge fixed.
        // If the catalog itself arrived late, grow above the already centered pass.
        val space = (constraints.maxHeight - ticket.height).coerceAtLeast(0)
        val above = (-anchor).coerceIn(0, space)
        val below = anchor.coerceIn(0, space)
        layout(ticket.width, ticket.height + above + below) { ticket.place(0, above) }
    }

@Composable
internal fun BoardingPassDialog(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    var closing by remember { mutableStateOf(false) }
    val finishDismiss by rememberUpdatedState(onDismiss)
    val landing = remember { Animatable(0f) }
    val opacity = remember { Animatable(0f) }
    val departure = remember { Animatable(0f) }

    Dialog(
        onDismissRequest = { closing = true },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as DialogWindowProvider).window
        LaunchedEffect(window) {
            window.setDimAmount(0f)
            window.setWindowAnimations(0)
        }
        LaunchedEffect(closing) {
            if (closing) {
                launch { opacity.animateTo(0f, tween(220, easing = FastOutLinearInEasing)) }
                departure.animateTo(1f, tween(230, easing = FastOutLinearInEasing))
                finishDismiss()
            } else {
                launch { opacity.animateTo(1f, tween(160, easing = LinearOutSlowInEasing)) }
                landing.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 300f))
            }
        }

        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.matchParentSize()
                    .drawBehind { drawRect(Color.Black.copy(alpha = 0.42f * opacity.value)) }
                    .pointerInput(Unit) { detectTapGestures { closing = true } },
            )
            Surface(
                modifier = ticketSize
                    .ticketDrag { closing = true }
                    .graphicsLayer {
                        val distance = 1f - landing.value
                        alpha = opacity.value
                        scaleX = 1f - 0.045f * distance - 0.025f * departure.value
                        scaleY = scaleX
                        translationY = 76.dp.toPx() * distance + 110.dp.toPx() * departure.value
                        rotationZ = -2.8f * distance + 2f * departure.value
                        shape = ticketShape
                        shadowElevation = 8.dp.toPx() + 12.dp.toPx() * distance
                    },
                shape = ticketShape,
                color = colorResource(R.color.boarding_pass_sheet),
                contentColor = colorResource(R.color.boarding_pass_ink),
                content = content,
            )
        }
    }
}

@Composable
internal fun Modifier.ticketDrag(tilt: Float = 1.5f, onDismiss: () -> Unit): Modifier {
    val threshold = with(LocalDensity.current) { 88.dp.toPx() }
    val requestDismiss by rememberUpdatedState(onDismiss)
    var pull by remember { mutableFloatStateOf(0f) }
    // Let tall tickets scroll normally until the user pulls down past the top.
    val drag = remember(threshold) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull == 0f || available.y >= 0f) return Offset.Zero
                val delta = available.y.coerceAtLeast(-pull)
                pull += delta
                return Offset(0f, delta)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                pull += available.y
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull == 0f) return Velocity.Zero
                if (pull >= threshold) {
                    requestDismiss()
                } else {
                    try {
                        animate(
                            initialValue = pull,
                            targetValue = 0f,
                            initialVelocity = available.y.coerceIn(-threshold * 4, threshold * 2),
                            animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
                        ) { value, _ -> pull = value }
                    } finally {
                        pull = 0f
                    }
                }
                return Velocity(0f, available.y)
            }
        }
    }
    return graphicsLayer {
        translationY = pull
        rotationZ = (pull / threshold).coerceIn(-0.5f, 1.8f) * tilt
    }.nestedScroll(drag).semantics {
        dismiss {
            requestDismiss()
            true
        }
    }
}
