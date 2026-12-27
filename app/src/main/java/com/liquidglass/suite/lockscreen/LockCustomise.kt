package com.liquidglass.suite.lockscreen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.R
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.AccessibleTextButton
import com.liquidglass.suite.ui.a11ySlider

private val PanelShape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)
private val Selected = Color.White
private val Tile = Color.White.copy(alpha = 0.10f)

/** Hue track for the colour slider. */
private val Rainbow = Brush.horizontalGradient(
    listOf(
        Color.hsv(0f, 0.42f, 1f),
        Color.hsv(60f, 0.42f, 1f),
        Color.hsv(120f, 0.42f, 1f),
        Color.hsv(180f, 0.42f, 1f),
        Color.hsv(240f, 0.42f, 1f),
        Color.hsv(300f, 0.42f, 1f),
        Color.hsv(360f, 0.42f, 1f),
    )
)

/**
 * iOS \u201cCustomise \u2192 Font & Colour\u201d panel, opened by long-pressing the lock
 * screen clock. Font tiles, a weight slider, Glass | Solid, colour dots and a
 * hue slider; every change shows on the clock above straight away.
 */
@Composable
fun ClockCustomiseSheet(onClose: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier) {
    val fontName by LockStyle.fontName.collectAsState()
    val weight by LockStyle.weight.collectAsState()
    val material by LockStyle.materialName.collectAsState()
    val colorIndex by LockStyle.colorIndex.collectAsState()
    val hue by LockStyle.hue.collectAsState()
    val font = remember(fontName) { runCatching { ClockFont.valueOf(fontName) }.getOrDefault(ClockFont.Condensed) }

    Column(
        modifier
            .fillMaxWidth()
            .clip(PanelShape)
            .background(Color(0xEB1E1E22))
            .border(0.8.dp, Color.White.copy(alpha = 0.14f), PanelShape)
            // Swallow taps so they do not reach the lock screen behind.
            .pointerInput(Unit) { detectTapGestures { } }
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PanelButton(R.drawable.ic_cc_globe, "More clock options", onMore)
            Text(
                "Font & Colour",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            PanelButton(R.drawable.ic_cc_close, "Done", onClose)
        }

        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ClockFont.entries.forEach { option ->
                val family = remember(option, weight) { FontFamily(Font(option.fontFor(weight))) }
                val chosen = option == font
                Box(
                    Modifier
                        .weight(1f)
                        .height(70.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (chosen) Color.White.copy(alpha = 0.22f) else Tile)
                        .border(2.dp, if (chosen) Selected else Color.Transparent, RoundedCornerShape(18.dp))
                        .clickable(role = Role.Tab, onClickLabel = option.name) { LockStyle.setFont(option) }
                        .semantics {
                            contentDescription = option.name
                            this.selected = chosen
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("12", color = Color.White, fontSize = 32.sp, fontFamily = family)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        PanelSlider(
            value = weight,
            onValueChange = { LockStyle.setWeight(it) },
            track = Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.85f))),
            leading = "A",
            trailing = "A",
            label = "Font weight",
        )

        Spacer(Modifier.height(18.dp))
        val glassy = material != ClockMaterial.Solid.name
        Row(
            Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Tile)
                .padding(3.dp),
        ) {
            Segment("Glass", glassy, Modifier.weight(1f)) { LockStyle.setMaterial(ClockMaterial.Glass) }
            Segment("Solid", !glassy, Modifier.weight(1f)) { LockStyle.setMaterial(ClockMaterial.Solid) }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LockStyle.Colors.forEachIndexed { index, color ->
                val chosen = hue < 0f && index == colorIndex
                Box(
                    Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .border(2.5.dp, if (chosen) Selected else Color.Transparent, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(color)
                        .clickable(role = Role.Button, onClickLabel = "Colour ${index + 1}") { LockStyle.setColor(index) }
                        .semantics {
                            contentDescription = "Colour ${index + 1}"
                            this.selected = chosen
                        },
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        PanelSlider(
            value = if (hue >= 0f) hue / 360f else 0f,
            onValueChange = { LockStyle.setHue(it * 360f) },
            track = Rainbow,
            leading = null,
            trailing = null,
            showThumb = hue >= 0f,
            label = "Clock colour hue",
        )
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun PanelButton(icon: Int, label: String, onClick: () -> Unit) {
    AccessibleIconButton(
        label = label,
        visualSize = 36.dp,
        background = Color.White.copy(alpha = 0.14f),
        onClick = onClick,
    ) {
        Icon(painterResource(icon), null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Segment(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    AccessibleTextButton(
        label = text,
        modifier = modifier,
        role = Role.Tab,
        selected = selected,
        background = if (selected) Color.White.copy(alpha = 0.28f) else Color.Transparent,
        onClick = onClick,
    ) {
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Thin iOS slider with a round white thumb; tap or drag anywhere on it. */
@Composable
private fun PanelSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    track: Brush,
    leading: String?,
    trailing: String?,
    showThumb: Boolean = true,
    label: String = "Clock adjustment",
) {
    val onChange by rememberUpdatedState(onValueChange)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) {
            Text(leading, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.width(10.dp))
        }
        Canvas(
            Modifier
                .weight(1f)
                .height(48.dp)
                .a11ySlider(label, value, onValueChange)
                .pointerInput(Unit) {
                    detectTapGestures { offset -> onChange((offset.x / size.width).coerceIn(0f, 1f)) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        onChange((change.position.x / size.width).coerceIn(0f, 1f))
                    }
                },
        ) {
            val h = 8.dp.toPx()
            val top = (size.height - h) / 2f
            drawRoundRect(track, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2f))
            if (showThumb) {
                val r = 12.dp.toPx()
                val x = (value.coerceIn(0f, 1f) * size.width).coerceIn(r, size.width - r)
                drawCircle(Color.Black.copy(alpha = 0.25f), r + 1.5f, Offset(x, size.height / 2f + 1.5f))
                drawCircle(Color.White, r, Offset(x, size.height / 2f))
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            Text(trailing, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}
