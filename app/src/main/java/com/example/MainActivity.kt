package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.example.data.remote.configureAppCheck
import com.example.ui.components.NexVoltIntroOverlay
import com.example.ui.navigation.NexVoltAppContent
import com.example.ui.theme.NexVoltTheme

private val SmoothRevealEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            NexVoltTheme(darkCockpit = false) {
                var showIntro by rememberSaveable { mutableStateOf(true) }

                val appScale by animateFloatAsState(
                    targetValue = if (showIntro) 0.96f else 1f,
                    animationSpec = tween(durationMillis = 560, easing = SmoothRevealEasing),
                    label = "app_reveal_scale",
                )
                val appAlpha by animateFloatAsState(
                    targetValue = if (showIntro) 0.25f else 1f,
                    animationSpec = tween(durationMillis = 520, easing = SmoothRevealEasing),
                    label = "app_reveal_alpha",
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = appScale
                                scaleY = appScale
                                alpha = appAlpha
                            }
                    ) {
                        NexVoltAppContent()
                    }

                    AnimatedVisibility(
                        visible = showIntro,
                        exit = fadeOut(
                            animationSpec = tween(durationMillis = 480, easing = SmoothRevealEasing)
                        ) + scaleOut(
                            targetScale = 1.06f,
                            animationSpec = tween(durationMillis = 520, easing = SmoothRevealEasing)
                        ),
                    ) {
                        NexVoltIntroOverlay(
                            onFinished = { showIntro = false },
                            totalDurationMs = 5000L,
                        )
                    }
                }
            }
        }
    }
}
