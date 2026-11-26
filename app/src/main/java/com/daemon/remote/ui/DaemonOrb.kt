package com.daemon.remote.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.daemon.remote.ui.theme.OrbCore
import com.daemon.remote.ui.theme.OrbEdge
import com.daemon.remote.ui.theme.OrbGlow
import com.daemon.remote.ui.theme.OrbMid
import com.daemon.remote.ui.theme.Snow
import kotlin.math.sin

@Composable
fun DaemonOrb(
    listening: Boolean,
    busy: Boolean,
    awake: Boolean,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "orb")
    val breathe by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (listening) 700 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe",
    )
    val swirl by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (listening) 4000 else 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "swirl",
    )
    val glowPulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow",
    )
    val eyeOpen by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 3400
                1f at 0
                1f at 2800
                0.12f at 2950
                1f at 3100
                1f at 3400
            },
            repeatMode = RepeatMode.Restart,
        ),
        label = "blink",
    )

    val active = listening || awake || busy
    val scale = if (active) breathe else 1f

    Box(
        modifier = modifier.size(260.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension * 0.32f * scale

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OrbGlow.copy(alpha = if (active) glowPulse else 0.28f),
                        Color.Transparent,
                    ),
                    center = c,
                    radius = r * 2.2f,
                ),
                radius = r * 2.1f,
                center = c,
            )

            rotate(swirl * 0.15f, c) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            OrbMid.copy(alpha = 0.55f),
                            Color.Transparent,
                        ),
                        center = Offset(c.x + r * 0.35f, c.y - r * 0.2f),
                        radius = r * 1.6f,
                    ),
                    radius = r * 1.55f,
                    center = c,
                )
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(OrbGlow, OrbMid, OrbCore, OrbEdge),
                    center = Offset(c.x - r * 0.15f, c.y - r * 0.25f),
                    radius = r * 1.35f,
                ),
                radius = r,
                center = c,
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Snow.copy(alpha = 0.45f), Color.Transparent),
                    center = Offset(c.x - r * 0.28f, c.y - r * 0.32f),
                    radius = r * 0.55f,
                ),
                radius = r * 0.5f,
                center = Offset(c.x - r * 0.22f, c.y - r * 0.28f),
            )

            val eyeH = (r * 0.42f * eyeOpen).coerceAtLeast(2f)
            val eyeW = r * 0.18f
            val eyeY = c.y - eyeH / 2f - r * 0.02f
            val gap = r * 0.28f
            val leftX = c.x - gap - eyeW / 2f
            val rightX = c.x + gap - eyeW / 2f
            val wobble = if (listening) (sin(swirl * 0.05) * r * 0.02).toFloat() else 0f

            drawRoundRect(
                color = Snow,
                topLeft = Offset(leftX, eyeY + wobble),
                size = Size(eyeW, eyeH),
                cornerRadius = CornerRadius(eyeW, eyeW),
            )
            drawRoundRect(
                color = Snow,
                topLeft = Offset(rightX, eyeY - wobble),
                size = Size(eyeW, eyeH),
                cornerRadius = CornerRadius(eyeW, eyeW),
            )
        }
    }
}
