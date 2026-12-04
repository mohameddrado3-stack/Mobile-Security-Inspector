package com.msi.inspector.ui.brand

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msi.inspector.R
import kotlinx.coroutines.delay

@Composable
fun MsiBrandIntro(onFinished: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    val motion = rememberInfiniteTransition(label = "msi-intro-motion")
    val pulse by motion.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo-pulse"
    )
    val rotation by motion.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo-rotation"
    )
    val shimmer by motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "brand-shimmer"
    )

    LaunchedEffect(Unit) {
        visible = true
        delay(2300)
        onFinished()
    }

    val brandBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF00E5FF),
            Color.White,
            Color(0xFF3B82F6),
            Color(0xFF00E5FF)
        ),
        start = Offset(x = -260f + shimmer * 520f, y = 0f),
        end = Offset(x = 160f + shimmer * 520f, y = 80f)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A0E17), Color(0xFF131A2A), Color(0xFF0A0E17))
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(186.dp)
                .graphicsLayer { rotationZ = rotation },
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x4470E7D1), Color.Transparent)
                    ),
                    radius = size.minDimension * 0.49f
                )
                drawCircle(
                    color = Color(0x8870E7D1),
                    radius = size.minDimension * 0.45f,
                    style = Stroke(width = 1.4.dp.toPx())
                )
                drawCircle(
                    color = Color(0x6683BFFF),
                    radius = size.minDimension * 0.38f,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            Image(
                painter = painterResource(R.drawable.ic_msi_brand_mark),
                contentDescription = stringResource(R.string.brand_mark_description),
                modifier = Modifier
                    .size(112.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                    }
                    .shadow(22.dp, CircleShape)
                    .clip(CircleShape)
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(800)) + slideInVertically(
                animationSpec = tween(800, easing = FastOutSlowInEasing),
                initialOffsetY = { it / 4 }
            ),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.graphicsLayer { translationY = 142.dp.toPx() }
            ) {
                Text(
                    "DEV Mohamed Samir",
                    style = TextStyle(
                        brush = brandBrush,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )
                )
                Text(
                    "MOBILE SECURITY INSPECTOR",
                    color = Color(0xFF93A8BB),
                    fontSize = 10.sp,
                    letterSpacing = 2.2.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
