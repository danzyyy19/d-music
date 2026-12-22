package com.dmusic.app.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dmusic.app.core.vault.LogoStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Silky 60/120fps fluid cold-launch intro for D'Music:
 * - Soft luminous ambient aura bloom behind the emblem
 * - Smooth single-motion emblem glide + gentle acoustic breathing across 3 harmonic wave bars
 * - Fluid Bezier 'D' sound-arc draw with zero stutter
 * - Overlapping editorial wordmark & localized tagline reveal, followed by a gentle scale-fade out
 */
@Composable
fun DMusicLaunchSplash(
    logoStyle: LogoStyle,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val strings = LocalAppStrings.current
    val accent = visuals.accent
    val bgColor = if (visuals.isLight) visuals.background else visuals.preset.bgSolid
    val textColor = visuals.text

    val silkyOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val expoOut = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }

    val containerAlpha = remember { Animatable(1f) }
    val containerScale = remember { Animatable(1f) }
    val auraAlpha = remember { Animatable(0f) }
    val auraScale = remember { Animatable(0.70f) }
    val tileAlpha = remember { Animatable(0f) }
    val tileScale = remember { Animatable(0.84f) }
    val tileOffsetY = remember { Animatable(14f) }
    val wavePhase = remember { Animatable(0f) }
    val arcProgress = remember { Animatable(0f) }
    val wordAlpha = remember { Animatable(0f) }
    val wordOffsetY = remember { Animatable(12f) }
    val subAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        // Phase 1: Soft ambient glow + silky emblem lift
        launch { auraAlpha.animateTo(1f, tween(520, easing = silkyOut)) }
        launch { auraScale.animateTo(1f, tween(680, easing = expoOut)) }
        launch { tileAlpha.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
        launch { tileScale.animateTo(1f, tween(520, easing = expoOut)) }
        launch { tileOffsetY.animateTo(0f, tween(520, easing = expoOut)) }

        // Phase 2: Continuous smooth harmonic wave sweep (0 -> 1 drives all 3 bars organically!)
        launch {
            delay(70)
            wavePhase.animateTo(1f, tween(760, easing = silkyOut))
        }
        launch {
            delay(180)
            arcProgress.animateTo(1f, tween(480, easing = expoOut))
        }

        // Phase 3: Overlapping crisp wordmark + subtle tagline fade
        launch {
            delay(320)
            launch { wordAlpha.animateTo(1f, tween(380, easing = silkyOut)) }
            launch { wordOffsetY.animateTo(0f, tween(440, easing = expoOut)) }
        }
        launch {
            delay(460)
            subAlpha.animateTo(1f, tween(340, easing = silkyOut))
        }

        // Hold briefly, then silky crossfade into Home
        delay(1080)
        launch { containerScale.animateTo(1.035f, tween(300, easing = silkyOut)) }
        containerAlpha.animateTo(0f, tween(300, easing = silkyOut))
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = containerAlpha.value
                scaleX = containerScale.value
                scaleY = containerScale.value
            }
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Soft ambient radial glow breathing behind logo
        Canvas(
            modifier = Modifier
                .size(280.dp)
                .graphicsLayer {
                    alpha = auraAlpha.value
                    scaleX = auraScale.value
                    scaleY = auraScale.value
                },
        ) {
            val radius = size.minDimension * 0.5f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        accent.copy(alpha = if (visuals.isLight) 0.16f else 0.24f),
                        accent.copy(alpha = if (visuals.isLight) 0.05f else 0.08f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(88.dp)
                    .graphicsLayer {
                        alpha = tileAlpha.value
                        scaleX = tileScale.value
                        scaleY = tileScale.value
                        translationY = tileOffsetY.value
                    },
            ) {
                val w = size.width
                val h = size.height
                val r = minOf(w, h) / 2f
                val center = Offset(w / 2f, h / 2f)

                val markColor: Color = when (logoStyle) {
                    LogoStyle.Wave -> {
                        drawRoundRect(
                            brush = Brush.linearGradient(listOf(Color(0xFFEB334F), Color(0xFFC9213C))),
                            cornerRadius = CornerRadius(r * 0.56f, r * 0.56f),
                        )
                        Color.White
                    }
                    LogoStyle.VinylEmblem -> {
                        drawCircle(color = Color(0xFF17161C), radius = r, center = center)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.14f),
                            radius = r * 0.92f,
                            center = center,
                            style = Stroke(width = r * 0.055f),
                        )
                        drawCircle(
                            color = accent.copy(alpha = 0.88f),
                            radius = r * 0.82f,
                            center = center,
                            style = Stroke(width = r * 0.05f),
                        )
                        Color.White
                    }
                    LogoStyle.MinimalMono -> {
                        drawRoundRect(
                            color = accent.copy(alpha = 0.14f),
                            cornerRadius = CornerRadius(r * 0.56f, r * 0.56f),
                        )
                        drawRoundRect(
                            color = accent.copy(alpha = 0.78f),
                            cornerRadius = CornerRadius(r * 0.56f, r * 0.56f),
                            style = Stroke(width = r * 0.075f),
                        )
                        accent
                    }
                }

                // 3 harmonic bars rising with an organic musical wave breath (zero robotic stagger!)
                val p = wavePhase.value
                val barW = w * 0.088f
                val specs = listOf(
                    Triple(0.26f, 0.24f, 0.00f),
                    Triple(0.40f, 0.48f, 0.12f),
                    Triple(0.54f, 0.34f, 0.24f),
                )
                specs.forEach { (xFrac, targetHFrac, offset) ->
                    val localT = ((p - offset) / (1f - offset)).coerceIn(0f, 1f)
                    if (localT > 0.01f) {
                        val breath = 1f + 0.12f * sin(localT * PI.toFloat())
                        val bh = h * targetHFrac * localT * breath
                        drawRoundRect(
                            color = markColor,
                            topLeft = Offset(w * xFrac - barW / 2f, center.y - bh / 2f),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                        )
                    }
                }

                // Silky Bezier 'D' sound-arc sweep
                val ap = arcProgress.value
                if (ap > 0.01f) {
                    val fullArc = Path().apply {
                        moveTo(w * 0.63f, center.y - h * 0.23f)
                        cubicTo(
                            w * 0.84f, center.y - h * 0.23f,
                            w * 0.86f, center.y + h * 0.23f,
                            w * 0.63f, center.y + h * 0.23f,
                        )
                    }
                    val measure = PathMeasure()
                    measure.setPath(fullArc, false)
                    val partial = Path()
                    measure.getSegment(0f, measure.length * ap, partial, true)
                    drawPath(
                        path = partial,
                        color = markColor,
                        style = Stroke(width = w * 0.095f, cap = StrokeCap.Round),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = wordAlpha.value
                    translationY = wordOffsetY.value
                },
            ) {
                Text(
                    text = "D'Music",
                    color = textColor,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.splashTagline,
                    color = visuals.textDim.copy(alpha = subAlpha.value * 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.2.sp,
                )
            }
        }
    }
}
