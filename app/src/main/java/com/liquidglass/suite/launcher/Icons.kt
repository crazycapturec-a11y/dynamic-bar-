package com.liquidglass.suite.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
fun AppIcon(
    app: AppEntry,
    size: Dp,
    style: IconStyle,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(size * 0.265f)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
    ) {
        val icon = app.icon
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = app.label,
                contentScale = ContentScale.Crop,
                colorFilter = if (style == IconStyle.Tinted) Grayscale else null,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF4C8BFF), Color(0xFFB05BFF))
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = app.label.take(1).uppercase(),
                    color = Color.White,
                    fontSize = (size.value * 0.36f).sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        when (style) {
            IconStyle.Glass -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.34f),
                                0.45f to Color.White.copy(alpha = 0.04f),
                                1f to Color.White.copy(alpha = 0.14f),
                            )
                        )
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .border(0.8.dp, Color.White.copy(alpha = 0.34f), shape)
                )
            }

            IconStyle.Tinted -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF10151F).copy(alpha = 0.42f))
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape)
                )
            }

            IconStyle.Original -> Unit
        }
    }
}

@Composable
fun FolderIcon(
    folder: Folder,
    members: List<AppEntry>,
    size: Dp,
    style: IconStyle,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(size * 0.265f)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.12f))
                )
            )
            .border(0.8.dp, Color.White.copy(alpha = 0.26f), shape)
            .padding(size * 0.1f),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(size * 0.05f)) {
            for (row in 0 until 2) {
                Row(
                    Modifier.fillMaxSize().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(size * 0.05f),
                ) {
                    for (col in 0 until 2) {
                        Box(Modifier.weight(1f).fillMaxSize()) {
                            members.getOrNull(row * 2 + col)?.let { app ->
                                AppIcon(app, size * 0.36f, style)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppLabel(text: String, width: Dp, color: Color = Color.White) {
    Text(
        text = text,
        color = color,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.width(width),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
}
