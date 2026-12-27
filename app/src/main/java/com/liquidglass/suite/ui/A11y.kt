package com.liquidglass.suite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Android's recommended minimum interactive target, in dp. */
val A11yTouchTarget: Dp = 48.dp

/** Add a useful TalkBack label and role without changing the visual layout. */
fun Modifier.a11yLabel(label: String, role: Role = Role.Button): Modifier = semantics {
    contentDescription = label
    this.role = role
}

/**
 * A small visual control with a real 48dp clickable area.
 *
 * The visual glyph stays its original size; only the outer clickable box grows.
 * This is important for media and island controls, where making the glyph itself
 * 48dp would break the layout.
 */
@Composable
fun AccessibleIconButton(
    label: String,
    visualSize: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    background: Color = Color.Transparent,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val touchSize = maxOf(A11yTouchTarget, visualSize)
    Box(
        modifier
            .size(touchSize)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(visualSize).clip(CircleShape).background(background),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/** Text button with the same accessible touch-target behaviour as [AccessibleIconButton]. */
@Composable
fun AccessibleTextButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    background: Color = Color.White.copy(alpha = 0.13f),
    role: Role = Role.Button,
    selected: Boolean? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .defaultMinSize(minWidth = A11yTouchTarget, minHeight = A11yTouchTarget)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = role,
                onClickLabel = label,
                onClick = onClick,
            )
            .semantics {
                contentDescription = label
                this.role = role
                if (selected != null) this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .clip(CircleShape)
                .background(background)
                .padding(horizontal = 13.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/**
 * Semantics-only click action for controls which already use pointerInput for
 * touch. Adding another clickable would launch twice; this exposes the same
 * action to TalkBack without changing touch behaviour.
 */
fun Modifier.a11yClickAction(
    label: String,
    enabled: Boolean = true,
    action: () -> Unit,
): Modifier = semantics {
    contentDescription = label
    role = Role.Button
    if (enabled) {
        this.onClick(label = label, action = {
            action()
            true
        })
    }
}

/** TalkBack progress and adjustment actions for a custom drag slider. */
fun Modifier.a11ySlider(label: String, value: Float, onValueChange: (Float) -> Unit): Modifier = semantics {
    contentDescription = label
    role = Role.ValuePicker
    progressBarRangeInfo = ProgressBarRangeInfo(
        currentValue = value.coerceIn(0f, 1f),
        range = 0f..1f,
    )
    this.setProgress(action = { next ->
        onValueChange(next.coerceIn(0f, 1f))
        true
    })
}

/** Convenience for a text-only accessible button used by small custom controls. */
@Composable
fun AccessibleText(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AccessibleTextButton(label = label, modifier = modifier, onClick = onClick) {
        Text(label, color = Color.White)
    }
}
