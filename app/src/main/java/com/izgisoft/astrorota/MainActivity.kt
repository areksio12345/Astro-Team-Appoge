package com.izgisoft.astrorota

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.izgisoft.astrorota.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                AstroRotaApp()
            }
        }
    }
}

@Composable
fun AstroRotaApp() {
    var currentScreen by remember { mutableStateOf(0) }

    AnimatedContent(
        targetState = currentScreen,
        transitionSpec = {
            fadeIn(animationSpec = tween(1500, easing = LinearOutSlowInEasing)) togetherWith
                    fadeOut(animationSpec = tween(1500, easing = FastOutLinearInEasing))
        },
        label = ""
    ) { targetScreen ->
        when (targetScreen) {
            0 -> SplashScreen {
                currentScreen = 1
            }
            1 -> MapOperationScreen()
        }
    }
}

@Composable
fun SplashScreen(onStartClicked: () -> Unit) {
    var startAnimation by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(200)
        startAnimation = true
    }

    val entranceAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = ""
    )

    val contentAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 800, delayMillis = 600, easing = LinearOutSlowInEasing),
        label = ""
    )

    val buttonAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 800, delayMillis = 1200),
        label = ""
    )

    val buttonOffsetY by animateDpAsState(
        targetValue = if (startAnimation) 0.dp else 50.dp,
        animationSpec = tween(durationMillis = 800, delayMillis = 1200, easing = FastOutSlowInEasing),
        label = ""
    )

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFF4ECD6),
            Color(0xFF310A31)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .alpha(entranceAlpha),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CanvasSettingsIcon()
            CanvasLanguageIcon()
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.alpha(entranceAlpha),
                contentAlignment = Alignment.Center
            ) {
                AstroRotaCombinedIcon()
            }

            Spacer(modifier = Modifier.height(30.dp))

            Text(
                text = "AstroRota",
                fontSize = 48.sp,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 4.sp,
                modifier = Modifier.alpha(contentAlpha)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "UYDU DESTEKLİ GÜVENLİ YOL ANALİZİ",
                fontSize = 12.sp,
                color = Color(0xFFF9FAFB),
                fontWeight = FontWeight.Light,
                letterSpacing = 4.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = 40.dp)
                    .alpha(contentAlpha)
            )

            Spacer(modifier = Modifier.height(100.dp))

            Box(
                modifier = Modifier
                    .alpha(buttonAlpha)
                    .offset(y = buttonOffsetY)
            ) {
                AstroButton(text = "SİSTEME GİRİŞ YAP", onClick = onStartClicked)
            }
        }
    }
}

@Composable
fun CanvasSettingsIcon() {
    val iconColor = Color(0xFF310A31)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable { },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val width = size.width
            val height = size.height

            drawCircle(color = iconColor, radius = width * 0.15f, center = center)

            val gearPath = Path().apply {
                moveTo(width * 0.5f, height * 0.05f)
                lineTo(width * 0.62f, height * 0.2f)
                lineTo(width * 0.82f, height * 0.12f)
                lineTo(width * 0.9f, height * 0.3f)
                lineTo(width * 0.75f, height * 0.42f)
                lineTo(width * 0.88f, height * 0.62f)
                lineTo(width * 0.78f, height * 0.82f)
                lineTo(width * 0.58f, height * 0.72f)
                lineTo(width * 0.42f, height * 0.88f)
                lineTo(width * 0.22f, height * 0.78f)
                lineTo(width * 0.32f, height * 0.58f)
                lineTo(width * 0.12f, height * 0.48f)
                lineTo(width * 0.22f, height * 0.28f)
                lineTo(width * 0.42f, height * 0.38f)
                lineTo(width * 0.5f, height * 0.18f)
                close()
            }
            drawPath(path = gearPath, color = iconColor, style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))

            drawLine(color = iconColor, strokeWidth = 3f, start = center.copy(y = height * 0.85f, x = width * 0.4f), end = center.copy(y = height * 0.85f, x = width * 0.6f))
            drawCircle(color = iconColor, radius = 2f, center = center.copy(y = height * 0.85f, x = width * 0.5f))
        }
    }
}

@Composable
fun CanvasLanguageIcon() {
    val iconColor = Color(0xFF310A31)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable { },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(26.dp)) {
            val width = size.width
            val height = size.height

            drawCircle(color = iconColor, style = Stroke(width = 3f), radius = width * 0.45f, center = center)

            drawPath(
                path = Path().apply {
                    moveTo(width * 0.5f, height * 0.05f)
                    cubicTo(width * 0.1f, height * 0.25f, width * 0.1f, height * 0.75f, width * 0.5f, height * 0.95f)
                    cubicTo(width * 0.8f, height * 0.75f, width * 0.8f, height * 0.25f, width * 0.5f, height * 0.05f)
                },
                color = iconColor,
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )

            drawLine(color = iconColor, strokeWidth = 3f, start = center.copy(x = width * 0.05f), end = center.copy(x = width * 0.95f))

            val arrowPath = Path().apply {
                moveTo(width * 0.1f, height * 0.5f)
                lineTo(width * 0.1f, height * 0.3f)
                cubicTo(width * 0.1f, height * 0.1f, width * 0.4f, height * 0.1f, width * 0.4f, height * 0.3f)
            }
            drawPath(path = arrowPath, color = iconColor, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
        }
    }
}

@Composable
fun AstroRotaCombinedIcon() {
    val infiniteTransition = rememberInfiniteTransition(label = "")

    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = ""
    )

    Canvas(
        modifier = Modifier
            .size(150.dp)
            .padding(10.dp)
    ) {
        val width = size.width
        val height = size.height

        val letterColor = Color(0xFFBAE6FD)
        val routeColor = Color(0xFFFF4500)
        val pulseColor = Color(0xFF22D3EE)
        val strokeWidth = 12f

        val arPath = Path().apply {
            moveTo(width * 0.25f, height * 0.8f)
            lineTo(width * 0.45f, height * 0.15f)

            moveTo(width * 0.45f, height * 0.15f)
            cubicTo(width * 0.85f, height * 0.15f, width * 0.85f, height * 0.5f, width * 0.45f, height * 0.5f)

            moveTo(width * 0.45f, height * 0.5f)
            lineTo(width * 0.75f, height * 0.8f)
        }

        drawPath(
            path = arPath,
            color = letterColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val pulsePath = Path().apply {
            moveTo(0f, height * 0.65f)
            cubicTo(width * 0.1f, height * 0.55f, width * 0.2f, height * 0.75f, width * 0.3f, height * 0.65f)
            lineTo(width * 0.38f, height * 0.1f)
            lineTo(width * 0.52f, height * 0.95f)
            lineTo(width * 0.6f, height * 0.65f)
            cubicTo(width * 0.7f, height * 0.55f, width * 0.8f, height * 0.75f, width * 0.9f, height * 0.65f)
            lineTo(width, height * 0.65f)
        }

        drawPath(
            path = pulsePath,
            color = pulseColor.copy(alpha = pulseAlpha),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val routePath = Path().apply {
            moveTo(width * 0.1f, height * 0.1f)
            cubicTo(width * 0.05f, height * 0.4f, width * 0.95f, height * 0.6f, width * 0.9f, height * 0.9f)
        }

        drawPath(
            path = routePath,
            color = routeColor,
            style = Stroke(width = strokeWidth / 2, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        drawCircle(color = routeColor, radius = 10f, center = center.copy(x = width * 0.1f, y = height * 0.1f))
        drawCircle(color = routeColor, radius = 10f, center = center.copy(x = width * 0.9f, y = height * 0.9f))
    }
}

@Composable
fun AstroButton(text: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val animatedColor by animateColorAsState(
        targetValue = if (isPressed) Color(0xFFADD8E6) else Color(0xFF87CEEB),
        animationSpec = tween(durationMillis = 150),
        label = ""
    )

    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = animatedColor,
            contentColor = Color(0xFF0F172A)
        ),
        modifier = Modifier
            .width(220.dp)
            .height(50.dp),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 8.dp,
            pressedElevation = 2.dp
        )
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.5.sp
        )
    }
}