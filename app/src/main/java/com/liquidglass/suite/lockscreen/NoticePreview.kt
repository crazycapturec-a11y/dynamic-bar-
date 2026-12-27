package com.liquidglass.suite.lockscreen

import android.app.RemoteInput
import android.content.Context
import java.util.TimeZone
import com.liquidglass.suite.notify.SmartPrefs
import com.liquidglass.suite.notify.MuteRules
import android.widget.Toast
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.dynamicbar.sources.NoticeAction
import com.liquidglass.suite.ui.AppFont
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.AccessibleTextButton
import com.liquidglass.suite.ui.a11yLabel
import com.liquidglass.suite.ui.glass

private val DetailShape = RoundedCornerShape(24.dp)
private val IosBlue = Color(0xFF0A84FF)

/** Runs notification buttons, including Reply with typed text. */
object NoticeActions {

    fun perform(context: Context, action: NoticeAction, text: String? = null): Boolean = runCatching {
        val pending = action.intent ?: return false
        if (text != null && action.remoteInputs.isNotEmpty()) {
            val results = Bundle()
            action.remoteInputs.forEach { results.putCharSequence(it.resultKey, text) }
            val fill = Intent()
            RemoteInput.addResultsToIntent(action.remoteInputs.toTypedArray(), fill, results)
            pending.send(context, 0, fill)
        } else {
            pending.send()
        }
        true
    }.getOrDefault(false)

    fun open(context: Context, notice: ActiveNotice) {
        val sent = runCatching { notice.contentIntent?.send() != null }.getOrDefault(false)
        if (!sent) {
            runCatching {
                context.packageManager.getLaunchIntentForPackage(notice.packageName)
                    ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ?.let(context::startActivity)
            }
        }
    }
}

/**
 * The expanded notification, as iOS shows it on a long press or when a banner
 * is pulled down: app and time, the whole message, the picture, and its
 * buttons. Reply opens a text field right in the card.
 */
@Composable
fun NoticeDetail(
    notice: ActiveNotice,
    style: CardStyle,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    /** Hosts on the lock screen wrap this to ask for the unlock first. */
    runAction: (NoticeAction, String?) -> Boolean = defaultRunner(),
    onReplyFocus: (Boolean) -> Unit = {},
) {
    var replying by remember { mutableStateOf<NoticeAction?>(null) }
    var draft by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(replying) {
        onReplyFocus(replying != null)
        if (replying != null) runCatching { focus.requestFocus() }
    }

    Column(
        modifier
            .fillMaxWidth()
            .glass(corner = 24.dp, tint = style.fill)
            .clip(DetailShape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(style.text.copy(alpha = 0.1f)),
            ) {
                notice.icon?.let { Image(it, notice.app, Modifier.fillMaxSize()) }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                notice.app.uppercase(),
                color = style.text.copy(alpha = 0.6f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(ago(notice.postedAt), color = style.text.copy(alpha = 0.55f), fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp)
                .verticalScroll(rememberScrollState())
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Open notification",
                    onClick = onOpen,
                )
                .a11yLabel("Open ${notice.app} notification"),
        ) {
            Text(
                notice.title.ifBlank { notice.app },
                color = style.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(3.dp))
            val text = if (notice.previewHidden) notice.body else (notice.fullText ?: notice.body)
            if (text.isNotBlank()) {
                Text(text, color = style.text.copy(alpha = 0.9f), fontSize = 15.sp, lineHeight = 20.sp)
            }
            val picture = notice.picture
            if (picture != null && !notice.previewHidden) {
                Spacer(Modifier.height(10.dp))
                Image(
                    bitmap = picture,
                    contentDescription = "Notification image from ${notice.app}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            }
        }

        val reply = replying
        if (reply != null) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(style.text.copy(alpha = 0.10f))
                    .border(0.8.dp, style.text.copy(alpha = 0.18f), CircleShape)
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    textStyle = TextStyle(color = style.text, fontSize = 15.sp, fontFamily = AppFont),
                    cursorBrush = SolidColor(IosBlue),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (draft.isNotBlank() && runAction(reply, draft.trim())) onDone()
                    }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    decorationBox = { inner ->
                        if (draft.isEmpty()) Text(reply.title, color = style.text.copy(alpha = 0.45f), fontSize = 15.sp)
                        inner()
                    },
                )
                AccessibleIconButton(
                    label = "Send reply",
                    visualSize = 32.dp,
                    enabled = draft.isNotBlank(),
                    background = if (draft.isBlank()) style.text.copy(alpha = 0.15f) else IosBlue,
                    onClick = {
                        if (runAction(reply, draft.trim())) onDone()
                    },
                ) { Text("\u2191", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
        } else if (notice.actions.isNotEmpty() && !notice.previewHidden) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                notice.actions.forEach { action ->
                    AccessibleTextButton(
                        label = action.title,
                        modifier = Modifier.weight(1f),
                        background = style.text.copy(alpha = 0.10f),
                        onClick = {
                            if (action.isReply) {
                                replying = action
                            } else if (runAction(action, null)) {
                                onDone()
                            }
                        },
                    ) {
                        Text(
                            action.title,
                            color = style.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }

        // iOS: "Mute for 1 Hour" / "Mute for Today" from the long-press menu.
        if (reply == null) {
            val context = LocalContext.current
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MuteButton("Mute 1 Hour", style, Modifier.weight(1f)) {
                    SmartPrefs.mute(notice.packageName, MuteRules.HOUR_MS)
                    Toast.makeText(context, "${notice.app} muted for an hour", Toast.LENGTH_SHORT).show()
                    onDone()
                }
                MuteButton("Mute Today", style, Modifier.weight(1f)) {
                    val now = System.currentTimeMillis()
                    SmartPrefs.mute(notice.packageName, MuteRules.untilMidnight(now, TimeZone.getDefault().getOffset(now).toLong()))
                    Toast.makeText(context, "${notice.app} muted until tomorrow", Toast.LENGTH_SHORT).show()
                    onDone()
                }
            }
        }
    }
}

@Composable
private fun MuteButton(label: String, style: CardStyle, modifier: Modifier, onClick: () -> Unit) {
    AccessibleTextButton(
        label = label,
        modifier = modifier,
        background = style.text.copy(alpha = 0.07f),
        onClick = onClick,
    ) {
        Text(
            "\uD83D\uDD15 $label",
            color = style.text.copy(alpha = 0.85f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun defaultRunner(): (NoticeAction, String?) -> Boolean {
    val context = LocalContext.current
    return remember(context) { { action, text -> NoticeActions.perform(context, action, text) } }
}

/**
 * Long-press preview: everything behind dims (the host blurs it), and the
 * card springs up into the middle like iOS Haptic Touch.
 */
@Composable
fun NoticePreviewOverlay(
    notice: ActiveNotice,
    style: CardStyle,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    runAction: (NoticeAction, String?) -> Boolean = defaultRunner(),
) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(notice.key) { appear.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 420f)) }
    BackHandler(onBack = onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = 0.30f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "Dismiss notification preview",
                onClick = onDismiss,
            )
            .a11yLabel("Dismiss notification preview")
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        NoticeDetail(
            notice = notice,
            style = style,
            modifier = Modifier
                .graphicsLayer {
                    val s = 0.88f + 0.12f * appear.value
                    scaleX = s
                    scaleY = s
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            onOpen = onOpen,
            onDone = onDismiss,
            runAction = runAction,
        )
    }
}
