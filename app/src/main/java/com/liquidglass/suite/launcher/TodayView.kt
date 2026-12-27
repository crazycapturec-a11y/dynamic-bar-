package com.liquidglass.suite.launcher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.R
import com.liquidglass.suite.ui.BlurArea
import com.liquidglass.suite.ui.GlassArea
import com.liquidglass.suite.ui.AccessibleTextButton
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.UiPrefs
import com.liquidglass.suite.ui.a11yClickAction
import com.liquidglass.suite.ui.a11yLabel
import com.liquidglass.suite.ui.glass
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics

/**
 * iOS Today View: swipe right from the first page. A search field on top and
 * a column of widgets — small ones in pairs, medium and large full width.
 * Edit makes them jiggle: − removes one, Add Widget adds more.
 */
@Composable
internal fun TodayView(
    widgets: List<HomeWidget>,
    data: HomeWidgetData,
    clear: Boolean,
    editing: Boolean,
    onSearch: () -> Unit,
    onOpen: (HomeWidget) -> Unit,
    onRemove: (HomeWidget) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Boolean) -> Unit,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
    ) {
        val gap = 16.dp
        val full = maxWidth
        val small = (full - gap) / 2
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .pointerInput(editing) {
                    detectTapGestures(
                        onTap = { if (editing) onEdit(false) },
                        onLongPress = { if (!editing) onEdit(true) },
                    )
                },
        ) {
            Spacer(Modifier.height(4.dp))
            TodaySearchField(onSearch)
            Spacer(Modifier.height(18.dp))

            rows(widgets).forEachIndexed { rowIndex, row ->
                if (rowIndex > 0) Spacer(Modifier.height(gap))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEachIndexed { i, widget ->
                        val width = if (widget.size == WidgetSize.Small) small else full
                        val height = when (widget.size) {
                            WidgetSize.Small, WidgetSize.Medium -> small
                            WidgetSize.Large -> small * 2 + gap
                        }
                        TodayWidget(
                            widget = widget,
                            data = data,
                            clear = clear,
                            width = width,
                            height = height,
                            editing = editing,
                            seed = rowIndex * 2 + i,
                            onOpen = { onOpen(widget) },
                            onRemove = { onRemove(widget) },
                            onLongPress = { onEdit(true) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                if (editing) {
                    TodayPill("Add Widget", onAdd)
                    Spacer(Modifier.width(10.dp))
                    TodayPill("Done") { onEdit(false) }
                } else {
                    TodayPill("Edit") { onEdit(true) }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** Small widgets sit side by side; anything wider takes its own row. */
private fun rows(widgets: List<HomeWidget>): List<List<HomeWidget>> {
    val out = mutableListOf<List<HomeWidget>>()
    var pending: HomeWidget? = null
    for (w in widgets) {
        if (w.size == WidgetSize.Small) {
            val waiting = pending
            if (waiting == null) {
                pending = w
            } else {
                out += listOf(waiting, w)
                pending = null
            }
        } else {
            out += listOf(w)
        }
    }
    pending?.let { out += listOf(it) }
    return out
}

@Composable
private fun TodayWidget(
    widget: HomeWidget,
    data: HomeWidgetData,
    clear: Boolean,
    width: Dp,
    height: Dp,
    editing: Boolean,
    seed: Int,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    onLongPress: () -> Unit,
) {
    val wiggle = if (editing) todayWiggle(seed) else 0f
    Box(
        Modifier
            .width(width)
            .height(height)
            .graphicsLayer { rotationZ = wiggle }
            .a11yClickAction(
                label = "${widget.kind.title} widget",
                enabled = !editing,
                action = onOpen,
            )
            .semantics {
                if (!editing) {
                    this.onLongClick(action = {
                        onLongPress()
                        true
                    })
                }
            }
            .pointerInput(widget.id, editing) {
                detectTapGestures(
                    onTap = { if (!editing) onOpen() },
                    onLongPress = { onLongPress() },
                )
            },
    ) {
        GlassArea(BlurArea.Widgets) {
            HomeWidgetView(widget, data, clear, Modifier.fillMaxSize())
        }
        if (editing) {
            AccessibleIconButton(
                label = "Remove ${widget.kind.title} widget",
                visualSize = 24.dp,
                modifier = Modifier.padding(start = 2.dp, top = 2.dp),
                background = Color(0xFF5A5A60).copy(alpha = 0.94f),
                onClick = onRemove,
            ) {
                Icon(painterResource(R.drawable.ic_cc_remove), null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun todayWiggle(seed: Int): Float {
    if (UiPrefs.simple) return 0f
    val transition = rememberInfiniteTransition(label = "todayJiggle")
    val angle by transition.animateFloat(
        initialValue = if (seed % 2 == 0) -0.8f else 0.8f,
        targetValue = if (seed % 2 == 0) 0.8f else -0.8f,
        animationSpec = infiniteRepeatable(tween(130 + (seed % 3) * 16, easing = LinearEasing), RepeatMode.Reverse),
        label = "todayJiggleAngle",
    )
    return angle
}

/** iOS search field at the top of Today View and App Library. */
@Composable
internal fun TodaySearchField(onClick: () -> Unit, placeholder: String = "Search") {
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .glass(corner = 20.dp, tint = Color.White.copy(alpha = 0.10f))
            .clickable(onClickLabel = placeholder, onClick = onClick)
            .a11yLabel(placeholder)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MagnifyingGlass(Color.White.copy(alpha = 0.7f), 15.dp)
        Spacer(Modifier.width(8.dp))
        Text(placeholder, color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp)
    }
}

@Composable
internal fun MagnifyingGlass(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val stroke = this.size.minDimension * 0.13f
        drawCircle(
            color = color,
            radius = this.size.minDimension * 0.32f,
            center = Offset(this.size.width * 0.42f, this.size.height * 0.42f),
            style = Stroke(stroke),
        )
        drawLine(
            color = color,
            start = Offset(this.size.width * 0.66f, this.size.height * 0.66f),
            end = Offset(this.size.width * 0.9f, this.size.height * 0.9f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun TodayPill(label: String, onClick: () -> Unit) {
    AccessibleTextButton(
        label = label,
        onClick = onClick,
        background = Color.White.copy(alpha = 0.18f),
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp),
        )
    }
}
