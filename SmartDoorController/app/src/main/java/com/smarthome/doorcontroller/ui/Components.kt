package com.smarthome.doorcontroller.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smarthome.doorcontroller.DoorState
import com.smarthome.doorcontroller.MessageKind
import com.smarthome.doorcontroller.Protocol
import com.smarthome.doorcontroller.UiMessage

/** Scrollable page body shared by all three screens. */
@Composable
fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
fun ScreenHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = SmartColors.TextPrimary,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SmartColors.TextMuted,
        )
    }
}

@Composable
fun SmartCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = SmartColors.Navy700,
        border = BorderStroke(1.dp, SmartColors.Outline),
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.padding(20.dp), content = content)
    }
}

@Composable
fun StatusPill(text: String, color: Color, pulsing: Boolean = false) {
    val tint by animateColorAsState(color, tween(400), label = "pillColor")
    val transition = rememberInfiniteTransition(label = "pillPulse")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "pillAlpha",
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = if (pulsing) pulse else 1f)),
        )
        Spacer(Modifier.width(8.dp))
        Text(text = text, color = tint, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AppButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = true,
    color: Color = SmartColors.Blue,
    loading: Boolean = false,
) {
    val shape = RoundedCornerShape(16.dp)
    val content: @Composable RowScope.() -> Unit = {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = LocalContentColor.current,
            )
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, maxLines = 1)
    }
    if (filled) {
        Button(
            onClick = onClick,
            modifier = modifier.height(54.dp),
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = color,
                contentColor = Color.White,
                disabledContainerColor = SmartColors.Navy600,
                disabledContentColor = SmartColors.TextMuted,
            ),
            content = content,
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.height(54.dp),
            enabled = enabled,
            shape = shape,
            border = BorderStroke(1.5.dp, if (enabled) color else SmartColors.Outline),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = color,
                disabledContentColor = SmartColors.TextMuted,
            ),
            content = content,
        )
    }
}

@Composable
fun PinField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Next,
    error: String? = null,
) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        label = { Text(label) },
        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
        supportingText = if (error != null) {
            { Text(error) }
        } else null,
        isError = error != null,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onNext = { focusManager.moveFocus(FocusDirection.Down) },
            onDone = { focusManager.clearFocus() },
        ),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = SmartColors.Blue,
            unfocusedBorderColor = SmartColors.Outline,
            focusedLabelColor = SmartColors.Cyan,
            unfocusedLabelColor = SmartColors.TextMuted,
            focusedLeadingIconColor = SmartColors.Cyan,
            unfocusedLeadingIconColor = SmartColors.TextMuted,
            cursorColor = SmartColors.Cyan,
            focusedContainerColor = SmartColors.Navy800,
            unfocusedContainerColor = SmartColors.Navy800,
            disabledContainerColor = SmartColors.Navy800,
        ),
    )
}

@Composable
fun MessageBanner(message: UiMessage?, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = message,
        modifier = modifier.fillMaxWidth(),
        transitionSpec = {
            (fadeIn(tween(250)) + slideInVertically { it / 3 }) togetherWith fadeOut(tween(150))
        },
        label = "banner",
    ) { current ->
        if (current == null) {
            Spacer(Modifier.height(0.dp))
        } else {
            val color = when (current.kind) {
                MessageKind.SUCCESS -> SmartColors.Green
                MessageKind.ERROR -> SmartColors.Red
                MessageKind.WARNING -> SmartColors.Amber
                MessageKind.INFO -> SmartColors.Cyan
            }
            val icon = when (current.kind) {
                MessageKind.SUCCESS -> Icons.Rounded.CheckCircle
                MessageKind.ERROR -> Icons.Rounded.Error
                MessageKind.WARNING -> Icons.Rounded.Warning
                MessageKind.INFO -> Icons.Rounded.Info
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(color.copy(alpha = 0.14f))
                    .padding(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = current.text,
                    color = SmartColors.TextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/**
 * The big door indicator: an icon inside a ring. While the door is unlocked the ring drains over
 * the 30 second automatic-lock period.
 */
@Composable
fun StatusOrb(door: DoorState, countdownMillis: Long?, modifier: Modifier = Modifier) {
    val accent by animateColorAsState(
        targetValue = when (door) {
            DoorState.LOCKED -> SmartColors.Green
            DoorState.UNLOCKED -> SmartColors.Amber
            DoorState.UNKNOWN -> SmartColors.TextMuted
        },
        animationSpec = tween(500),
        label = "orbColor",
    )
    val progress = countdownMillis?.let { (it / (Protocol.AUTO_LOCK_SECONDS * 1000f)).coerceIn(0f, 1f) } ?: 1f
    val animatedProgress by animateFloatAsState(progress, tween(120, easing = LinearEasing), label = "orbProgress")
    val scale by animateFloatAsState(
        targetValue = if (door == DoorState.UNLOCKED) 1f else 0.96f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "orbScale",
    )
    val secondsLeft = countdownMillis?.let { ((it + 999) / 1000).toInt() }

    Box(
        modifier = modifier
            .size(210.dp)
            .scale(scale),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = accent.copy(alpha = 0.18f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Box(
            modifier = Modifier
                .size(158.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.06f)))
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedContent(
                    targetState = door,
                    transitionSpec = {
                        (fadeIn(tween(300)) + scaleIn(initialScale = 0.7f)) togetherWith
                            (fadeOut(tween(200)) + scaleOut(targetScale = 0.7f))
                    },
                    label = "orbIcon",
                ) { d ->
                    Icon(
                        imageVector = when (d) {
                            DoorState.LOCKED -> Icons.Rounded.Lock
                            DoorState.UNLOCKED -> Icons.Rounded.LockOpen
                            DoorState.UNKNOWN -> Icons.Rounded.Shield
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(64.dp),
                    )
                }
                if (secondsLeft != null) {
                    Text(
                        text = "${secondsLeft}s",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                }
            }
        }
    }
}
