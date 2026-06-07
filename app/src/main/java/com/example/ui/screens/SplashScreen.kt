package com.example.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Elegant theme-appropriate splash background colors
    val darkBgColor = Color(0xFF110F17)
    val secondaryBgColor = Color(0xFF1E172F)

    val backgroundGradient = Brush.verticalGradient(
        colors = listOf(darkBgColor, secondaryBgColor)
    )

    // Entry Animations
    val transitionState = rememberInfiniteTransition(label = "pulsing")
    val pulseScale by transitionState.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logoPulse"
    )

    var startAnimation by remember { mutableStateOf(false) }
    val entryAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(800, easing = EaseOutCubic),
        label = "entryAlpha"
    )
    val entryScale by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0.4f,
        animationSpec = tween(1000, easing = EaseOutCubic),
        label = "entryScale"
    )

    // Sweep angle of clock indicator
    val needleAngle by transitionState.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "needleSweep"
    )

    LaunchedEffect(Unit) {
        startAnimation = true
        // Allow user to appreciate the gorgeous logo splash before proceeding
        delay(2200)
        onSplashFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundGradient),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .scale(entryScale)
                .alpha(entryAlpha)
        ) {
            // Elegant Canvas-based Alarm/Clock Logo representing our branding
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .scale(pulseScale),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerOffset = center
                    val radius = size.minDimension / 2.5f

                    // 1. Draw alarm clock bells (Left and Right) on top
                    // Left bell
                    drawCircle(
                        color = Color(0xFFD0BCFF),
                        radius = radius * 0.35f,
                        center = centerOffset + androidx.compose.ui.geometry.Offset(-radius * 0.9f, -radius * 0.8f)
                    )
                    // Right bell
                    drawCircle(
                        color = Color(0xFFD0BCFF),
                        radius = radius * 0.35f,
                        center = centerOffset + androidx.compose.ui.geometry.Offset(radius * 0.9f, -radius * 0.8f)
                    )

                    // Bell lines connect to center clock
                    drawLine(
                        color = Color(0xFFE0E1DD),
                        start = centerOffset + androidx.compose.ui.geometry.Offset(-radius * 0.5f, -radius * 0.5f),
                        end = centerOffset + androidx.compose.ui.geometry.Offset(-radius * 0.8f, -radius * 0.8f),
                        strokeWidth = 6f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color(0xFFE0E1DD),
                        start = centerOffset + androidx.compose.ui.geometry.Offset(radius * 0.5f, -radius * 0.5f),
                        end = centerOffset + androidx.compose.ui.geometry.Offset(radius * 0.8f, -radius * 0.8f),
                        strokeWidth = 6f,
                        cap = StrokeCap.Round
                    )

                    // 2. Main Dial Outer Outer Boundary (Glowing blue/cyan ring)
                    drawCircle(
                        color = Color(0xFF00B0FF),
                        radius = radius,
                        style = Stroke(width = 8f),
                        center = centerOffset
                    )

                    // 3. Inner tick lines
                    for (i in 0 until 12) {
                        val angle = (i * 30f) * (Math.PI / 180f)
                        val startVal = radius * 0.85f
                        val endVal = radius * 0.95f
                        drawLine(
                            color = Color(0x66FFEE90),
                            start = centerOffset + androidx.compose.ui.geometry.Offset(
                                (startVal * Math.cos(angle)).toFloat(),
                                (startVal * Math.sin(angle)).toFloat()
                            ),
                            end = centerOffset + androidx.compose.ui.geometry.Offset(
                                (endVal * Math.cos(angle)).toFloat(),
                                (endVal * Math.sin(angle)).toFloat()
                            ),
                            strokeWidth = 4f
                        )
                    }

                    // 4. Sweeping Orange Seconds hand
                    val rad = (needleAngle - 90f) * (Math.PI / 180f)
                    drawLine(
                        color = Color(0xFFFF007F),
                        start = centerOffset,
                        end = centerOffset + androidx.compose.ui.geometry.Offset(
                            (radius * 0.8f * Math.cos(rad)).toFloat(),
                            (radius * 0.8f * Math.sin(rad)).toFloat()
                        ),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )

                    // 5. Solid hour and minute hands static for logo representation
                    val hourRad = (-30f) * (Math.PI / 180f)
                    drawLine(
                        color = Color.White,
                        start = centerOffset,
                        end = centerOffset + androidx.compose.ui.geometry.Offset(
                            (radius * 0.55f * Math.cos(hourRad)).toFloat(),
                            (radius * 0.55f * Math.sin(hourRad)).toFloat()
                        ),
                        strokeWidth = 8f,
                        cap = StrokeCap.Round
                    )

                    val minRad = (50f) * (Math.PI / 180f)
                    drawLine(
                        color = Color.White,
                        start = centerOffset,
                        end = centerOffset + androidx.compose.ui.geometry.Offset(
                            (radius * 0.7f * Math.cos(minRad)).toFloat(),
                            (radius * 0.7f * Math.sin(minRad)).toFloat()
                        ),
                        strokeWidth = 6f,
                        cap = StrokeCap.Round
                    )

                    // 6. Accent clock hub center pin
                    drawCircle(
                        color = Color.White,
                        radius = 8f,
                        center = centerOffset
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Subtitle Brand Name & Tagline
            Text(
                text = "AlarmX",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = 4.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Precision Timekeeping & Alarms",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.5.sp
            )
        }
    }
}
