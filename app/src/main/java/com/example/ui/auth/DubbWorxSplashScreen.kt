package com.example.ui.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberLight
import com.example.ui.theme.StudioObsidian
import kotlinx.coroutines.delay

@Composable
fun DubbWorxSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scaleAnim = remember { Animatable(0.84f) }
    val alphaAnim = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        alphaAnim.animateTo(1f, animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing))
        scaleAnim.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
        delay(1300L)
        onFinished()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF241B0B),
                        StudioObsidian,
                        Color(0xFF07060A)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
            .testTag("dubbworx_splash_screen")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .scale(scaleAnim.value)
                .alpha(alphaAnim.value)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 240.dp, height = 188.dp)
                    .testTag("dubbworx_crown_logo")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                StudioAmber.copy(alpha = 0.28f),
                                StudioAmber.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.5f),
                            radius = size.width * 0.5f
                        ),
                        radius = size.width * 0.5f,
                        center = Offset(size.width * 0.5f, size.height * 0.5f)
                    )
                }

                // Soft dark offset drop shadow of the exact user DuBB WorX logo
                Image(
                    painter = painterResource(id = R.drawable.logo_dubbworx),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(Color.Black.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .size(width = 216.dp, height = 166.dp)
                        .padding(start = 5.dp, top = 6.dp)
                )

                Image(
                    painter = painterResource(id = R.drawable.logo_dubbworx),
                    contentDescription = "DuBB WorX 3-point crown logo",
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(StudioAmber),
                    modifier = Modifier.size(width = 216.dp, height = 166.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "CREATED AND PROVIDED BY",
                style = MaterialTheme.typography.labelMedium,
                color = StudioAmberLight.copy(alpha = 0.85f),
                letterSpacing = 2.6.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "DuBB WorX",
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Black,
                color = StudioAmber,
                letterSpacing = 1.6.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "SAMPLECRATE STUDIO AUDIO",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
                letterSpacing = 2.2.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
