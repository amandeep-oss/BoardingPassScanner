package ca.amandeep.bcbpscanner.ui.boardingpass

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale

internal const val EXPANSION_DURATION = 410
private val ticketEasing = CubicBezierEasing(0.3f, 0.05f, 0.22f, 1f)

internal enum class TicketPart { Card, Logo, From, To, Plane, Flight }

internal class TicketTransition(
    val id: String,
    val shared: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
)

@Composable
internal fun Modifier.ticketPart(transition: TicketTransition?, part: TicketPart): Modifier {
    if (transition == null) return this
    return with(transition.shared) {
        val card = part == TicketPart.Card
        val logo = part == TicketPart.Logo
        sharedBounds(
            sharedContentState = rememberSharedContentState(transition.id to part),
            animatedVisibilityScope = transition.visibility,
            boundsTransform = { _, _ -> tween(EXPANSION_DURATION, easing = ticketEasing) },
            // Overlap the two opaque surfaces so the list cannot bleed through the moving ticket.
            enter = when {
                card -> fadeIn(tween(120))
                logo -> fadeIn(tween(135, delayMillis = 105))
                else -> fadeIn(tween(120, delayMillis = 80))
            },
            exit = when {
                card -> fadeOut(tween(100, delayMillis = 125))
                logo -> fadeOut(tween(110))
                else -> fadeOut(tween(120, delayMillis = 105))
            },
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                contentScale = if (card) ContentScale.FillBounds else ContentScale.Fit,
                // Anchor the square mark to the leading edge as the wide wordmark takes its place.
                alignment = if (logo) Alignment.CenterStart else Alignment.Center,
            ),
            zIndexInOverlay = if (card) 0f else 1f,
        )
    }
}

// Keep secondary text out of the part of the transition where the ticket changes aspect ratio.
@Composable
internal fun Modifier.ticketDetail(motion: TicketTransition?): Modifier {
    if (motion == null) return this
    return with(motion.visibility) {
        animateEnterExit(
            enter = fadeIn(tween(155, delayMillis = 175)),
            exit = fadeOut(tween(85)),
        )
    }
}
