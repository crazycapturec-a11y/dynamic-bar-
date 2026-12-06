package com.liquidglass.suite.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.R

/**
 * Building blocks for the settings screens: a graphite iOS-like look with one
 * frosted pill per row, round colored icons, grey section headers, segmented
 * tabs and white switches.
 */
object SetUi {
    val BgTop = Color(0xFF3E3F43)
    val BgMid = Color(0xFF2C2D30)
    val BgBottom = Color(0xFF1C1D1F)
    val Text = Color(0xFFF5F5F7)
    val Dim = Color(0xFF9C9CA1)
    val Header = Color(0xFFA3A3A8)
    val Card = Color.White.copy(alpha = 0.075f)
    val CardTop = Color.White.copy(alpha = 0.11f)
    val Rim = Color.White.copy(alpha = 0.11f)
    val Danger = Color(0xFFFF5A52)

    // Icon colors, iOS system palette.
    val Blue = Color(0xFF0A84FF)
    val Green = Color(0xFF30D158)
    val Indigo = Color(0xFF5E5CE6)
    val Purple = Color(0xFFBF5AF2)
    val Red = Color(0xFFFF453A)
    val Pink = Color(0xFFFF375F)
    val Orange = Color(0xFFFF9F0A)
    val Teal = Color(0xFF40C8E0)
    val Gray = Color(0xFF8E8E93)

    val RowShape = RoundedCornerShape(24.dp)
    val TallShape = RoundedCornerShape(26.dp)
}

@Composable
fun GraphiteBackground(modifier: Modifier = Modifier) {
    Box(
        modifier.background(
            Brush.verticalGradient(
                0f to SetUi.BgTop,
                0.45f to SetUi.BgMid,
                1f to SetUi.BgBottom,
            )
        )
    )
}

/** One frosted row surface. */
fun Modifier.setCard(shape: androidx.compose.ui.graphics.Shape = SetUi.RowShape): Modifier = this
    .fillMaxWidth()
    .clip(shape)
    .background(Brush.verticalGradient(listOf(SetUi.CardTop, SetUi.Card)))
    .border(0.8.dp, SetUi.Rim, shape)

/** Scaffold for a pushed page: round back button, centered title, scrolling body. */
@Composable
fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    sticky: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 14.dp)) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_set_back),
                    contentDescription = "Back",
                    tint = SetUi.Text,
                    modifier = Modifier.size(17.dp).offset(x = (-1).dp),
                )
            }
            Text(
                text = title,
                color = SetUi.Text,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        // A preview that stays put while the settings under it scroll.
        if (sticky != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 6.dp), content = sticky)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            content()
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun LargeTitle(text: String) {
    Text(
        text = text,
        color = SetUi.Text,
        fontSize = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        modifier = Modifier.padding(start = 6.dp, top = 22.dp, bottom = 12.dp),
    )
}

@Composable
fun SectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        color = SetUi.Header,
        fontSize = 12.5.sp,
        letterSpacing = 0.3.sp,
        modifier = Modifier.padding(start = 17.dp, top = 26.dp, bottom = 8.dp),
    )
}

/** Grey help text under a group. */
@Composable
fun Footnote(text: String) {
    Text(
        text = text,
        color = SetUi.Dim.copy(alpha = 0.95f),
        fontSize = 13.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(start = 17.dp, end = 17.dp, top = 6.dp, bottom = 4.dp),
    )
}

@Composable
fun RowGap() = Spacer(Modifier.height(6.dp))

/** Round colored badge with a white glyph. */
@Composable
fun IconBadge(@DrawableRes icon: Int, tint: Color, size: Dp = 27.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(tint),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.6f),
        )
    }
}

@Composable
private fun pressScale(interaction: MutableInteractionSource): Float {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.975f else 1f,
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "rowScale",
    )
    return scale
}

/**
 * The general row: optional icon, title, optional subtitle, and on the right
 * either a grey value with a chevron, an action word, or any trailing content.
 */
@Composable
fun SetRow(
    title: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    tint: Color = SetUi.Gray,
    subtitle: String? = null,
    value: String? = null,
    action: String? = null,
    chevron: Boolean = false,
    titleColor: Color = SetUi.Text,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = if (onClick != null) pressScale(interaction) else 1f
    Row(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .setCard(if (subtitle != null) SetUi.TallShape else SetUi.RowShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .heightIn(min = 48.dp)
            .padding(
                start = if (icon != null) 11.dp else 18.dp,
                end = 16.dp,
                top = if (subtitle != null) 13.dp else 10.dp,
                bottom = if (subtitle != null) 13.dp else 10.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconBadge(icon, tint)
            Spacer(Modifier.width(13.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 16.5.sp, lineHeight = 21.sp)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = SetUi.Dim, fontSize = 13.5.sp, lineHeight = 17.sp)
            }
        }
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                value,
                color = SetUi.Dim,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (action != null) {
            Spacer(Modifier.width(10.dp))
            Text(action, color = SetUi.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
        if (chevron) {
            Spacer(Modifier.width(6.dp))
            Icon(
                painterResource(R.drawable.ic_set_chevron),
                contentDescription = null,
                tint = SetUi.Dim.copy(alpha = 0.8f),
                modifier = Modifier.size(20.dp).offset(x = 4.dp),
            )
        }
    }
}

/** Row that opens another page. */
@Composable
fun NavRow(
    title: String,
    @DrawableRes icon: Int?,
    tint: Color,
    value: String? = null,
    subtitle: String? = null,
    onClick: () -> Unit,
) = SetRow(
    title = title,
    icon = icon,
    tint = tint,
    subtitle = subtitle,
    value = value,
    chevron = true,
    onClick = onClick,
)

/** Row with a switch on the right; tapping the whole row flips it. */
@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    @DrawableRes icon: Int? = null,
    tint: Color = SetUi.Gray,
) = SetRow(
    title = title,
    icon = icon,
    tint = tint,
    subtitle = subtitle,
    onClick = { onCheckedChange(!checked) },
    trailing = { IosSwitch(checked, onCheckedChange) },
)

/** Bigger frosted box for previews, sliders and segmented controls. */
@Composable
fun GroupCard(
    modifier: Modifier = Modifier,
    padding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.setCard(RoundedCornerShape(26.dp)).padding(padding),
        content = content,
    )
}

/** White iOS-style switch: light track when on, dark track when off. */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val position by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "iosSwitch",
    )
    val trackStart by animateColorAsState(
        if (checked) Color(0xFFBDBDC2) else Color(0xFF4A4A4E),
        label = "trackStart",
    )
    val trackEnd by animateColorAsState(
        if (checked) Color(0xFFF2F2F5) else Color(0xFF3E3E42),
        label = "trackEnd",
    )
    Box(
        modifier
            .width(50.dp)
            .height(30.dp)
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(trackStart, trackEnd)))
            .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCheckedChange(!checked) }
            .padding(2.5.dp),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .size(25.dp)
                .offset(x = 20.dp * position)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/** Pill segmented control with a sliding lighter capsule. */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.075f))
            .border(0.8.dp, SetUi.Rim, CircleShape)
            .padding(3.dp),
    ) {
        val count = options.size.coerceAtLeast(1)
        val segment = maxWidth / count
        val x by animateDpAsState(
            segment * selected.coerceIn(0, count - 1),
            spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            label = "segment",
        )
        // selected = -1: nothing picked in this row (a second row holds the choice).
        if (selected >= 0) Box(
            Modifier
                .offset(x = x)
                .width(segment)
                .fillMaxHeight()
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.20f))
                    )
                )
                .border(0.8.dp, Color.White.copy(alpha = 0.30f), CircleShape),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (index == selected) SetUi.Text else SetUi.Text.copy(alpha = 0.62f),
                        fontSize = 14.5.sp,
                        fontWeight = if (index == selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Segmented control inside its own frosted box, as on the preview pages. */
@Composable
fun SegmentedCard(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    GroupCard(padding = 6.dp) { Segmented(options, selected, onSelect) }
}

/** Slider row: label and value above, thin white track and a white pill thumb. */
@Composable
fun IosSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueText: String? = null,
) {
    GroupCard(padding = 0.dp) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = SetUi.Text, fontSize = 16.5.sp)
                Spacer(Modifier.weight(1f))
                if (valueText != null) Text(valueText, color = SetUi.Dim, fontSize = 15.sp)
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val down = awaitFirstDown(requireUnconsumed = false)
                            onValueChange((down.position.x / width).coerceIn(0f, 1f))
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.lastOrNull { it.pressed } ?: break
                                change.consume()
                                onValueChange((change.position.x / width).coerceIn(0f, 1f))
                            }
                        }
                    },
            ) {
                val track = 6.dp.toPx()
                val cy = size.height / 2f
                val thumbW = 34.dp.toPx()
                val thumbH = 21.dp.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.16f),
                    topLeft = Offset(0f, cy - track / 2f),
                    size = Size(size.width, track),
                    cornerRadius = CornerRadius(track / 2f),
                )
                val cx = thumbW / 2f + (size.width - thumbW) * value.coerceIn(0f, 1f)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.92f),
                    topLeft = Offset(0f, cy - track / 2f),
                    size = Size(cx, track),
                    cornerRadius = CornerRadius(track / 2f),
                )
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.25f),
                    topLeft = Offset(cx - thumbW / 2f, cy - thumbH / 2f + 1.5.dp.toPx()),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbH / 2f),
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(cx - thumbW / 2f, cy - thumbH / 2f),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbH / 2f),
                )
            }
        }
    }
}

/** Small status word used as a row's trailing value. */
fun onOff(on: Boolean): String = if (on) "On" else "Off"

@Composable
fun Centered(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Text(text, color = SetUi.Dim, fontSize = 14.sp)
    }
}
