package com.example.ui.splash

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.preferences.AppAnimationMode
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit
) {
    // 2-second splash screen presentation delay
    LaunchedEffect(Unit) {
        delay(2000)
        onSplashFinished()
    }

    val isDark = ThemeManager.isDarkTheme
    val animationMode = LocalPerformanceAppearance.current.effectiveAnimationMode

    val bgColor = if (isDark) Color(0xFF121622) else Color(0xFFF9F9FA)
    val cardBg = if (isDark) Color(0xFF1A2030) else Color(0xFFFFFFFF)
    val cardBorder = if (isDark) Color(0xFF2A3347) else Color(0xFFEEEEEF)
    val primaryOrange = Color(0xFFFF5A26)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Optical Spacer
            Spacer(modifier = Modifier.height(32.dp))

            // Centerpiece: Radial Glow + Tactile App Icon + Brand Typography
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                contentAlignment = Alignment.Center
            ) {
                // Subtle Coral-Orange Radial Glow (~6% opacity)
                Canvas(modifier = Modifier.size(256.dp)) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryOrange.copy(alpha = if (isDark) 0.12f else 0.06f),
                                Color.Transparent
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            // Animated soundwave bars
                            val heights = listOf(wave1.dp, wave2.dp, wave3.dp)
                            repeat(3) { index ->
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 2.dp)
                                        .width(5.dp)
                                        .height(heights[index])
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(StitchCyan)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                            center = Offset(size.width * 0.5f, size.height * 0.35f),
                            radius = size.width * 0.5f
                        )
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Tactile App Icon Container
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .shadow(
                                elevation = 8.dp,
                                shape = RoundedCornerShape(24.dp),
                                ambientColor = Color(0x11111214),
                                spotColor = Color(0x11111214)
                            )
                            .clip(RoundedCornerShape(24.dp))
                            .background(cardBg)
                            .border(
                                width = 1.dp,
                                color = cardBorder,
                                shape = RoundedCornerShape(24.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "EchoNotes Logo",
                            tint = primaryOrange,
                            modifier = Modifier.size(44.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Brand Title
                    Text(
                        text = "EchoNotes",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) StitchTextPrimary else Color(0xFF1A1C1D),
                        letterSpacing = (-0.6).sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Subtitle / Tagline
                    Text(
                        text = "Voice Intelligence & Real-Time Synthesis",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        color = if (isDark) StitchTextSecondary else Color(0xFF5F5E61)
                    )
                }
            }

            // Bottom Area: Minimal Coral-Orange Loading Indicator & Version Caption
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                PulsingDotsIndicator(
                    animationMode = animationMode,
                    dotColor = primaryOrange
                )

                Text(
                    text = "v1.3.0",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isDark) StitchTextSecondary.copy(alpha = 0.7f) else Color(0xFF5F5E61).copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun PulsingDotsIndicator(
    modifier: Modifier = Modifier,
    animationMode: AppAnimationMode = AppAnimationMode.NORMAL,
    dotColor: Color = Color(0xFFFF5A26)
) {
    val transition = if (animationMode == AppAnimationMode.OFF) null else rememberInfiniteTransition(label = "dots")

    val dot1Scale = if (transition != null) {
        val value by transition.animateFloat(
            initialValue = 0.75f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot1"
        )
        value
    } else 1f

    val dot2Scale = if (transition != null) {
        val value by transition.animateFloat(
            initialValue = 0.75f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, delayMillis = 200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot2"
        )
        value
    } else 1f

    val dot3Scale = if (transition != null) {
        val value by transition.animateFloat(
            initialValue = 0.75f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, delayMillis = 400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot3"
        )
        value
    } else 1f

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(dot1Scale, dot2Scale, dot3Scale).forEach { scale ->
            val alpha = ((scale - 0.75f) / 0.25f * 0.65f + 0.35f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                    }
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}
