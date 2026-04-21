package com.tracker.decoy

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun NimbusCharacter(
    score: Int,
    modifier: Modifier = Modifier.size(200.dp)
) {
    val infiniteTransition = rememberInfiniteTransition(label = "nimbus_float")
    
    // Floating animation
    val floatOffset by infiniteTransition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float"
    )

    // Breathing/Pulse animation
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    // Blinking animation
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay((2000..5000).random().toLong())
            isBlinking = true
            kotlinx.coroutines.delay(150)
            isBlinking = false
        }
    }

    val baseColor = when {
        score >= 80 -> Color(0xFFE0F7FA) // Excellent - Bright Cyan
        score >= 60 -> Color(0xFFFFF9C4) // Fair - Yellowish
        else -> Color(0xFFE1BEE7) // Poor - Purplish
    }
    
    val glowColor = baseColor.copy(alpha = 0.3f)

    Canvas(modifier = modifier.offset(y = floatOffset.dp)) {
        val centerX = size.width / 2
        val centerY = size.height / 2
        val baseRadius = size.width * 0.25f * pulseScale

        // Draw Glow
        drawCircle(
            color = glowColor,
            radius = baseRadius * 1.8f,
            center = Offset(centerX, centerY)
        )

        // Draw Cloud Body (simplified)
        drawCloudBody(centerX, centerY, baseRadius, baseColor)

        // Draw Eyes
        drawEyes(centerX, centerY, baseRadius, isBlinking, score)

        // Draw Mouth
        drawMouth(centerX, centerY, baseRadius, score)
    }
}

private fun DrawScope.drawCloudBody(x: Float, y: Float, radius: Float, color: Color) {
    // A cloud is just a cluster of circles
    drawCircle(color, radius, Offset(x, y))
    drawCircle(color, radius * 0.8f, Offset(x - radius, y + radius * 0.2f))
    drawCircle(color, radius * 0.8f, Offset(x + radius, y + radius * 0.2f))
    drawCircle(color, radius * 0.7f, Offset(x - radius * 0.5f, y - radius * 0.6f))
    drawCircle(color, radius * 0.7f, Offset(x + radius * 0.5f, y - radius * 0.6f))
}

private fun DrawScope.drawEyes(x: Float, y: Float, radius: Float, isBlinking: Boolean, score: Int) {
    val eyeColor = Color(0xFF2D3436)
    val eyeOffsetX = radius * 0.4f
    val eyeOffsetY = -radius * 0.1f
    val eyeRadius = radius * 0.12f

    if (isBlinking) {
        // Closed eyes (lines)
        drawLine(eyeColor, Offset(x - eyeOffsetX - eyeRadius, y + eyeOffsetY), Offset(x - eyeOffsetX + eyeRadius, y + eyeOffsetY), strokeWidth = 3f, cap = StrokeCap.Round)
        drawLine(eyeColor, Offset(x + eyeOffsetX - eyeRadius, y + eyeOffsetY), Offset(x + eyeOffsetX + eyeRadius, y + eyeOffsetY), strokeWidth = 3f, cap = StrokeCap.Round)
    } else {
        // Open eyes
        if (score < 40) {
            // Sad/Tired eyes (slanted)
            drawCircle(eyeColor, eyeRadius, Offset(x - eyeOffsetX, y + eyeOffsetY))
            drawCircle(eyeColor, eyeRadius, Offset(x + eyeOffsetX, y + eyeOffsetY))
        } else {
            drawCircle(eyeColor, eyeRadius, Offset(x - eyeOffsetX, y + eyeOffsetY))
            drawCircle(eyeColor, eyeRadius, Offset(x + eyeOffsetX, y + eyeOffsetY))
        }
    }
}

private fun DrawScope.drawMouth(x: Float, y: Float, radius: Float, score: Int) {
    val mouthColor = Color(0xFF2D3436).copy(alpha = 0.7f)
    val path = Path()
    
    when {
        score >= 80 -> {
            // Happy Smile
            path.moveTo(x - radius * 0.3f, y + radius * 0.3f)
            path.quadraticBezierTo(x, y + radius * 0.6f, x + radius * 0.3f, y + radius * 0.3f)
            drawPath(path, mouthColor, style = Stroke(width = 4f, cap = StrokeCap.Round))
        }
        score >= 60 -> {
            // Neutral
            drawLine(mouthColor, Offset(x - radius * 0.2f, y + radius * 0.4f), Offset(x + radius * 0.2f, y + radius * 0.4f), strokeWidth = 4f, cap = StrokeCap.Round)
        }
        else -> {
            // Sad
            path.moveTo(x - radius * 0.25f, y + radius * 0.5f)
            path.quadraticBezierTo(x, y + radius * 0.35f, x + radius * 0.25f, y + radius * 0.5f)
            drawPath(path, mouthColor, style = Stroke(width = 4f, cap = StrokeCap.Round))
        }
    }
}
