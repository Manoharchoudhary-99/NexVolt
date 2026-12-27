package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ForestCanopy
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val IntroEaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val DeepVoidGreen = Color(0xFF06160F)
private val MidCanopyGreen = Color(0xFF0E3424)
private val GlowMint = Color(0xFF5CFFB0)

private data class SparkSeed(
    val xFrac: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val speed: Float,
    val alpha: Float,
)

/**
 * Full-screen opening intro animation shown strictly once on app launch (~5.0s).
 * Combines a sweeping EV speedometer/charge arc gauge, animated energy route path,
 * smooth odometer range readout, ambient floating sparks, and a tap-to-skip pill.
 */
@Composable
fun NexVoltIntroOverlay(
    onFinished: () -> Unit,
    totalDurationMs: Long = 5000L,
) {
    val logoScale = remember { Animatable(0.58f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(24f) }
    val gaugeProgress = remember { Animatable(0f) }
    val routeProgress = remember { Animatable(0f) }
    val taglineAlpha = remember { Animatable(0f) }
    val footerProgress = remember { Animatable(0f) }

    val sparks = remember {
        listOf(
            SparkSeed(0.12f, 0.25f, 2.5f, 0.85f, 0.36f),
            SparkSeed(0.22f, 0.72f, 3.2f, 1.05f, 0.28f),
            SparkSeed(0.36f, 0.14f, 2.0f, 0.70f, 0.42f),
            SparkSeed(0.49f, 0.88f, 2.8f, 1.15f, 0.25f),
            SparkSeed(0.64f, 0.35f, 3.5f, 0.90f, 0.32f),
            SparkSeed(0.76f, 0.62f, 2.2f, 1.25f, 0.45f),
            SparkSeed(0.87f, 0.20f, 2.6f, 0.80f, 0.30f),
            SparkSeed(0.91f, 0.78f, 2.0f, 1.10f, 0.38f),
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "intro_ambient")
    val ambientDrift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spark_drift",
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.84f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_ring",
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.50f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_alpha",
    )

    LaunchedEffect(Unit) {
        // Footer linear bar runs across the full intro duration
        launch {
            footerProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = totalDurationMs.toInt(), easing = LinearEasing),
            )
        }
        // Beat 1: Emblem spring reveal + wordmark glide up
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            )
        }
        launch {
            delay(180L)
            launch {
                titleAlpha.animateTo(1f, tween(durationMillis = 620, easing = IntroEaseOut))
            }
            launch {
                titleOffsetY.animateTo(0f, tween(durationMillis = 680, easing = IntroEaseOut))
            }
        }
        // Beat 1–2: Sweeping speedometer / battery arc gauge
        launch {
            delay(260L)
            gaugeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2500, easing = IntroEaseOut),
            )
        }
        // Beat 2: Animated EV energy route path & tagline
        launch {
            delay(1450L)
            taglineAlpha.animateTo(1f, tween(durationMillis = 560, easing = IntroEaseOut))
        }
        launch {
            delay(1500L)
            routeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            )
        }

        delay(totalDurationMs)
        onFinished()
    }

    val chargePercent = (gaugeProgress.value * 100f).roundToInt().coerceIn(0, 100)
    val rangeKm = (gaugeProgress.value * 312f).roundToInt().coerceIn(0, 312)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepVoidGreen, ForestDeep, MidCanopyGreen, ForestDeep)
                )
            ),
    ) {
        // Ambient radial spotlight & rising micro sparks
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.42f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ElectricGreen.copy(alpha = 0.22f),
                        ForestCanopy.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = size.minDimension * 0.62f,
                ),
                center = center,
                radius = size.minDimension * 0.62f,
            )

            // Subtle ambient floating sparks
            sparks.forEach { sp ->
                val progress = (ambientDrift * sp.speed + sp.yOffset) % 1f
                val x = sp.xFrac * size.width + sin(progress * 2f * PI.toFloat()) * 14.dp.toPx()
                val y = size.height * (1.05f - progress * 1.15f)
                val fade = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
                drawCircle(
                    color = GlowMint.copy(alpha = sp.alpha * fade),
                    radius = sp.radiusDp.dp.toPx(),
                    center = Offset(x, y),
                )
            }
        }

        // Top-right Skip pill for instant entry
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                onClick = onFinished,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .minimumInteractiveComponentSize()
                    .testTag("intro_skip_button"),
            ) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = OnDarkPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }

        // Main Center Showcase
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Sweeping EV Speedometer / Charge Gauge with Emblem
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(236.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 10.dp.toPx()
                    val pad = 22.dp.toPx()
                    val arcDiameter = size.minDimension - pad * 2f
                    val topLeft = Offset(pad, pad)
                    val arcSize = Size(arcDiameter, arcDiameter)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val tickOuter = arcDiameter / 2f + 13.dp.toPx()
                    val tickInner = arcDiameter / 2f + 7.dp.toPx()

                    // Outer expanding electric ripple
                    drawCircle(
                        color = ElectricGreen.copy(alpha = pulseAlpha),
                        radius = (arcDiameter / 2f + 4.dp.toPx()) * pulseScale,
                        style = Stroke(width = 2.5.dp.toPx()),
                        center = center,
                    )

                    // Subtle odometer tick marks around 240° sweep
                    val startAngle = 150f
                    val totalSweep = 240f
                    val tickCount = 24
                    for (i in 0..tickCount) {
                        val frac = i.toFloat() / tickCount
                        val angleRad = (startAngle + totalSweep * frac) * (PI / 180.0)
                        val lit = frac <= gaugeProgress.value
                        val startPt = Offset(
                            x = center.x + (cos(angleRad) * tickInner).toFloat(),
                            y = center.y + (sin(angleRad) * tickInner).toFloat(),
                        )
                        val endPt = Offset(
                            x = center.x + (cos(angleRad) * tickOuter).toFloat(),
                            y = center.y + (sin(angleRad) * tickOuter).toFloat(),
                        )
                        drawLine(
                            color = if (lit) ElectricGreen.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.14f),
                            start = startPt,
                            end = endPt,
                            strokeWidth = if (i % 6 == 0) 3.dp.toPx() else 1.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Background track arc
                    drawArc(
                        color = Color.White.copy(alpha = 0.10f),
                        startAngle = startAngle,
                        sweepAngle = totalSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )

                    // Soft halo under active arc
                    val activeSweep = totalSweep * gaugeProgress.value
                    if (activeSweep > 1f) {
                        drawArc(
                            color = ElectricGreen.copy(alpha = 0.28f),
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW + 10.dp.toPx(), cap = StrokeCap.Round),
                        )

                        // Glowing foreground energy arc
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(Color(0xFF0E9F57), ElectricGreen, GlowMint, ElectricGreen),
                                center = center,
                            ),
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        )

                        // Leading bright tip orb
                        val tipRad = (startAngle + activeSweep) * (PI / 180.0)
                        val tipPos = Offset(
                            x = center.x + (cos(tipRad) * arcDiameter / 2f).toFloat(),
                            y = center.y + (sin(tipRad) * arcDiameter / 2f).toFloat(),
                        )
                        drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = tipPos)
                    }
                }

                // Pulsing center emblem
                Surface(
                    color = ForestCanopy,
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, ElectricGreen.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .size(112.dp)
                        .scale(logoScale.value),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_nexvolt_logo_clean),
                            contentDescription = "NexVolt",
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape),
                        )
                    }
                }

                // Smooth ticking odometer readout anchored in bottom gap of the 240° arc
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                        .alpha(titleAlpha.value),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "$chargePercent%",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = ElectricGreen,
                    )
                    Text(
                        text = "·  $rangeKm km",
                        style = MaterialTheme.typography.labelLarge,
                        color = OnDarkMuted,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Brand Title & Subtle Tagline
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleOffsetY.value
                },
            ) {
                Text(
                    text = "NexVolt",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 40.sp,
                        letterSpacing = (-0.8).sp,
                    ),
                    fontWeight = FontWeight.Bold,
                    color = OnDarkPrimary,
                )
                Text(
                    text = "Powering every km in Pune",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnDarkMuted,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(32.dp))

            // Animated EV Route Line Connecting 3 Minimal Charging Nodes
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(taglineAlpha.value),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    val p0 = Offset(w * 0.08f, h * 0.65f)
                    val pMid = Offset(w * 0.50f, h * 0.25f)
                    val pEnd = Offset(w * 0.92f, h * 0.56f)

                    val fullPath = Path().apply {
                        moveTo(p0.x, p0.y)
                        cubicTo(w * 0.24f, h * 0.12f, w * 0.34f, h * 0.22f, pMid.x, pMid.y)
                        cubicTo(w * 0.68f, h * 0.28f, w * 0.78f, h * 0.85f, pEnd.x, pEnd.y)
                    }

                    // Dim track
                    drawPath(
                        path = fullPath,
                        color = Color.White.copy(alpha = 0.14f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )

                    // Animated glowing route segment
                    val measure = PathMeasure().apply { setPath(fullPath, false) }
                    val drawnPath = Path()
                    val stopDist = measure.length * routeProgress.value.coerceIn(0f, 1f)
                    measure.getSegment(0f, stopDist, drawnPath, true)

                    if (stopDist > 1f) {
                        drawPath(
                            path = drawnPath,
                            color = ElectricGreen.copy(alpha = 0.30f),
                            style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawPath(
                            path = drawnPath,
                            brush = Brush.horizontalGradient(listOf(Color(0xFF0E9F57), ElectricGreen, GlowMint)),
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                        val head = measure.getPosition(stopDist)
                        drawCircle(color = ElectricGreen.copy(alpha = 0.4f), radius = 9.dp.toPx(), center = head)
                        drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = head)
                    }

                    // Static waypoint dots lighting up as the pulse passes them
                    val nodeChecks = listOf(p0 to 0.02f, pMid to 0.50f, pEnd to 0.96f)
                    nodeChecks.forEach { (pt, threshold) ->
                        val active = routeProgress.value >= threshold
                        drawCircle(
                            color = if (active) ElectricGreen else Color.White.copy(alpha = 0.25f),
                            radius = if (active) 5.5.dp.toPx() else 4.dp.toPx(),
                            center = pt,
                        )
                        drawCircle(
                            color = DeepVoidGreen,
                            radius = 2.4.dp.toPx(),
                            center = pt,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "GPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = OnDarkMuted,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                    Text(
                        text = "Fast Charge",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricGreen,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Arrive",
                        style = MaterialTheme.typography.labelSmall,
                        color = OnDarkMuted,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
            }
        }

        // Sleek bottom progress bar showing remaining intro time
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 42.dp, vertical = 28.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(footerProgress.value.coerceIn(0f, 1f))
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(Color(0xFF0E9F57), ElectricGreen, GlowMint))),
                )
            }
        }
    }
}
