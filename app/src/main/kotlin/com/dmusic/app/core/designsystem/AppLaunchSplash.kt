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

/**
 * Branded cold-launch animated intro for D'Music:
 * - Animated acoustic ripple + tile entrance
 * - 3 harmonic equalizer bars springing into harmony
 * - Signature 'D' sound-arc drawing smoothly along its Bezier path
 * - Wordmark & wave underline reveal, then crisp crossfade into Home (~1.35s, tap to skip)
 */
@Composable
fun DMusicLaunchSplash(
    logoStyle: LogoStyle,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val accent = visuals.accent
    val bgColor = if (visuals.isLight) visuals.background else visuals.preset.bgSolid
    val textColor = visuals.text
    val expoOut = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }

    val containerAlpha = remember { Animatable(1f) }
    val containerScale = remember { Animatable(1f) }
    val tileScale = remember { Animatable(0.76f) }
    val tileAlpha = remember { Animatable(0f) }
    val bar1 = remember { Animatable(0f) }
    val bar2 = remember { Animatable(0f) }
    val bar3 = remember { Animatable(0f) }
    val arcProgress = remember { Animatable(0f) }
    val ringProgress = remember { Animatable(0f) }
    val wordAlpha = remember { Animatable(0f) }
    val wordOffsetY = remember { Animatable(18f) }
    val underlineProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { tileAlpha.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
        launch { tileScale.animateTo(1f, tween(420, easing = expoOut)) }
        launch { ringProgress.animateTo(1f, tween(780, easing = expoOut)) }

        launch {
            delay(110)
            bar1.animateTo(1f, tween(340, easing = expoOut))
        }
        launch {
            delay(180)
            bar2.animateTo(1f, tween(380, easing = expoOut))
        }
        launch {
            delay(240)
            bar3.animateTo(1f, tween(340, easing = expoOut))
        }
        launch {
            delay(270)
            arcProgress.animateTo(1f, tween(420, easing = expoOut))
        }
        launch {
            delay(430)
            launch { wordAlpha.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
            launch { wordOffsetY.animateTo(0f, tween(420, easing = expoOut)) }
        }
        launch {
            delay(560)
            underlineProgress.animateTo(1f, tween(360, easing = expoOut))
        }

        delay(1120)
        launch { containerScale.animateTo(1.04f, tween(260, easing = FastOutSlowInEasing)) }
        containerAlpha.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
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
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.size(152.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = tileAlpha.value
                        },
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = size.minDimension * 0.49f
                    val rp = ringProgress.value
                    if (rp in 0.01f..0.99f) {
                        val ringAlpha = (1f - rp) * 0.34f
                        drawCircle(
                            color = accent.copy(alpha = ringAlpha),
                            radius = size.minDimension * 0.28f + (maxR - size.minDimension * 0.28f) * rp,
                            center = Offset(cx, cy),
                            style = Stroke(width = 2.dp.toPx() * (1f - rp * 0.5f)),
                        )
                    }
                }

                Canvas(
                    modifier = Modifier
                        .size(88.dp)
                        .graphicsLayer {
                            alpha = tileAlpha.value
                            scaleX = tileScale.value
                            scaleY = tileScale.value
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

                    // 3 staggered harmonic soundwave bars
                    val barW = w * 0.088f
                    val bars = listOf(
                        Triple(0.26f, 0.24f, bar1.value),
                        Triple(0.40f, 0.48f, bar2.value),
                        Triple(0.54f, 0.34f, bar3.value),
                    )
                    bars.forEach { (xFrac, hFrac, anim) ->
                        if (anim > 0.01f) {
                            val bh = h * hFrac * anim
                            drawRoundRect(
                                color = markColor,
                                topLeft = Offset(w * xFrac - barW / 2f, center.y - bh / 2f),
                                size = Size(barW, bh),
                                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                            )
                        }
                    }

                    // Progressive Bezier sweep for signature 'D' sound arc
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
            }

            Spacer(Modifier.height(10.dp))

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
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp,
                )
                Spacer(Modifier.height(8.dp))
                Canvas(modifier = Modifier.size(width = 48.dp, height = 3.dp)) {
                    val lineW = size.width * underlineProgress.value
                    if (lineW > 1f) {
                        val startX = (size.width - lineW) / 2f
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(startX, 0f),
                            size = Size(lineW, size.height),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                    }
                }
            }
        }
    }
}
