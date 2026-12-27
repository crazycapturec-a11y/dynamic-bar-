package com.liquidglass.suite.ui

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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

object Glass {
    val Background = Color(0xFF05070F)
    val Text = Color(0xFFF6F8FF)
    val TextDim = Color(0xB8E1E7FF)
    val Cyan = Color(0xFF5CD8FF)
    val Violet = Color(0xFFAE8BFF)
    val Mint = Color(0xFF74F5C8)
    val Amber = Color(0xFFFFC46B)
    val Rose = Color(0xFFFF5D7C)
}

@Composable
fun LiquidGlassTheme(content: @Composable () -> Unit) {
    // Settings → Blur & Liquid Glass → iOS font. Read here so every screen,
    // including the island's overlay, follows the switch at once.
    val iosFont by GlassPrefs.iosFont.collectAsState()
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Glass.Cyan,
            secondary = Glass.Violet,
            background = Glass.Background,
            surface = Glass.Background,
            onBackground = Glass.Text,
            onSurface = Glass.Text,
        ),
        typography = appTypography(iosFont),
        content = content,
    )
}

/**
 * The core liquid glass surface: translucent fill, refracting rim, specular
 * top highlight and a soft ambient shadow. Rendered by hand so it works on
 * every API level instead of depending on a platform blur.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(30.dp),
    fill: Float = 0.10f,
    border: Float = 0.50f,
    elevation: Dp = 20.dp,
): Modifier {
    if (UiPrefs.simple) {
        return this
            .clip(shape)
            .background(Color.White.copy(alpha = fill.coerceIn(0f, 0.35f)))
            .border(1.dp, Color.White.copy(alpha = border.coerceIn(0f, 1f) * 0.55f), shape)
    }
    return this
    .shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = Color.Black.copy(alpha = 0.35f),
        spotColor = Color.Black.copy(alpha = 0.50f),
    )
    .clip(shape)
    .background(
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = fill * 1.75f),
            0.42f to Color.White.copy(alpha = fill * 0.75f),
            1f to Color.White.copy(alpha = fill * 0.28f),
        )
    )
    .border(
        width = 1.dp,
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = border),
            0.28f to Color.White.copy(alpha = border * 0.18f),
            0.62f to Color.White.copy(alpha = border * 0.10f),
            1f to Color.White.copy(alpha = border * 0.44f),
        ),
        shape = shape,
    )
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.10f),
                0.24f to Color.Transparent,
            ),
        )
    }
}

@Composable
fun LiquidBackground(modifier: Modifier = Modifier) {
    // Do not even start an infinite transition in Simple UI. Keeping the
    // transition alive while merely freezing its values still wakes the frame
    // clock on every screen.
    if (UiPrefs.simple) {
        LiquidBackgroundCanvas(modifier, 0f, 0f, 0f)
        return
    }
    val transition = rememberInfiniteTransition(label = "liquid-background")
    val a by transition.animateFloat(
        0f, 6.28318f,
        infiniteRepeatable(tween(26000, easing = LinearEasing), RepeatMode.Restart),
        label = "a",
    )
    val b by transition.animateFloat(
        0f, 6.28318f,
        infiniteRepeatable(tween(34000, easing = LinearEasing), RepeatMode.Restart),
        label = "b",
    )
    val c by transition.animateFloat(
        0f, 6.28318f,
        infiniteRepeatable(tween(21000, easing = LinearEasing), RepeatMode.Restart),
        label = "c",
    )
    LiquidBackgroundCanvas(modifier, a, b, c)
}

@Composable
private fun LiquidBackgroundCanvas(modifier: Modifier, a: Float, b: Float, c: Float) {
    Canvas(modifier.blur(72.dp)) {
        drawRect(Color(0xFF05070F))
        val w = size.width
        val h = size.height

        fun orb(cx: Float, cy: Float, radius: Float, color: Color) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color, Color.Transparent),
                    center = Offset(cx, cy),
                    radius = radius,
                ),
                radius = radius,
                center = Offset(cx, cy),
            )
        }

        orb(w * (0.22f + 0.09f * cos(a)), h * (0.20f + 0.05f * sin(a)), w * 0.80f, Color(0xCC1B57FF))
        orb(w * (0.88f + 0.07f * sin(b)), h * (0.12f + 0.04f * cos(b)), w * 0.66f, Color(0xCC9A44FF))
        orb(w * (0.52f + 0.10f * cos(c)), h * (0.74f + 0.05f * sin(c)), w * 0.92f, Color(0xB012BFA8))
        orb(w * (0.12f + 0.06f * cos(b)), h * (0.94f + 0.03f * sin(a)), w * 0.60f, Color(0xAAFF4E9B))
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(30.dp))
            .padding(horizontal = 18.dp, vertical = 18.dp),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.8.sp,
        color = Color.White.copy(alpha = 0.62f),
    )
}

@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AccessibleTextButton(
        label = text,
        modifier = modifier,
        selected = selected,
        role = Role.Tab,
        background = if (selected) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.07f),
        onClick = onClick,
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else Glass.TextDim,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun GlassPill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(text, color = Glass.TextDim, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.965f else 1f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "buttonScale",
    )

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = A11yTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                if (primary) {
                    Brush.horizontalGradient(listOf(Glass.Cyan, Glass.Violet))
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.09f))
                    )
                }
            )
            .border(1.dp, Color.White.copy(alpha = if (primary) 0.38f else 0.20f), CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = text,
                onClick = onClick,
            )
            .semantics {
                contentDescription = text
                role = Role.Button
            }
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary) Color(0xFF061220) else Glass.Text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp,
        )
    }
}

@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Toggle",
) {
    val position by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "switchPosition",
    )
    Box(
        modifier = modifier
            .width(52.dp)
            .defaultMinSize(minHeight = A11yTouchTarget)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClickLabel = label,
            ) { onCheckedChange(!checked) }
            .semantics {
                this.toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                role = Role.Switch
                contentDescription = label
            }
            .padding(vertical = (A11yTouchTarget - 31.dp) / 2),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(52.dp)
                .height(31.dp)
                .clip(CircleShape)
                .background(
                    if (checked) {
                        Brush.horizontalGradient(listOf(Glass.Cyan.copy(alpha = 0.9f), Glass.Violet.copy(alpha = 0.95f)))
                    } else {
                        Brush.horizontalGradient(
                            listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.10f))
                        )
                    }
                )
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                .padding(3.dp),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .size(25.dp)
                    .offset(x = 21.dp * position)
                    .clip(CircleShape)
                    .background(Color.White)
                    .shadow(4.dp, CircleShape),
            )
        }
    }
}

@Composable
fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    accent: Color = Glass.Cyan,
) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Glass.TextDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("${(value.coerceIn(0f, 1f) * 100).toInt()}%", color = Glass.Text.copy(alpha = 0.85f), fontSize = 11.sp)
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(A11yTouchTarget)
                .a11ySlider(label, value, onValueChange)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val trackWidth = size.width.toFloat().coerceAtLeast(1f)
                        val down = awaitFirstDown(requireUnconsumed = false)
                        onValueChange((down.position.x / trackWidth).coerceIn(0f, 1f))
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.lastOrNull { it.pressed } ?: break
                            change.consume()
                            onValueChange((change.position.x / trackWidth).coerceIn(0f, 1f))
                        }
                    }
                },
        ) {
            val trackHeight = 11.dp.toPx()
            val radius = trackHeight / 2f
            val cy = size.height / 2f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.14f),
                topLeft = Offset(0f, cy - radius),
                size = Size(size.width, trackHeight),
                cornerRadius = CornerRadius(radius, radius),
            )
            val filled = size.width * value.coerceIn(0f, 1f)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.55f), accent),
                    startX = 0f,
                    endX = size.width,
                ),
                topLeft = Offset(0f, cy - radius),
                size = Size(filled, trackHeight),
                cornerRadius = CornerRadius(radius, radius),
            )
            val thumbRadius = 10.dp.toPx()
            val thumbX = filled.coerceIn(thumbRadius, size.width - thumbRadius)
            drawCircle(Color.White.copy(alpha = 0.95f), radius = thumbRadius, center = Offset(thumbX, cy))
            drawCircle(
                color = Color.White.copy(alpha = 0.40f),
                radius = thumbRadius,
                center = Offset(thumbX, cy),
                style = Stroke(1.dp.toPx()),
            )
        }
    }
}

@Composable
fun PulsingDot(color: Color, diameter: Dp) {
    if (UiPrefs.simple) {
        Canvas(Modifier.size(diameter * 2.2f)) {
            val centre = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color, radius = size.minDimension * 0.21f, center = centre)
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "pulse")
    val t by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "pulseT",
    )
    Canvas(Modifier.size(diameter * 2.2f)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        drawCircle(
            color = color.copy(alpha = 0.30f * (1f - t)),
            radius = size.minDimension * 0.5f * (0.42f + 0.58f * t),
            center = Offset(cx, cy),
        )
        drawCircle(color, radius = size.minDimension * 0.21f, center = Offset(cx, cy))
    }
}

@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.14f), Color.Transparent)
                )
            ),
    )
}
