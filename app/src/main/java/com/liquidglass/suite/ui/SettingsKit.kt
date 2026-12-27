package com.liquidglass.suite.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.IslandPrefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** Settings → General → App style. */
object AppStyle {
    const val NEON = 0
    const val AURORA = 1
    const val HUD = 2
    val labels = listOf("Neon", "Aurora", "HUD")
}

/**
 * Building blocks for the settings screens (v1.54 futuristic look): a deep
 * space background with drifting light and linked stars, dark glass cards
 * with a glowing rim that light up under your finger, glowing icons, neon
 * switches and segmented tabs. The colours follow [AppStyle].
 */
object SetUi {
    /** The current [AppStyle]; a snapshot state, so every screen recolours at once. */
    var style by mutableIntStateOf(runCatching { IslandPrefs.appStyle.value }.getOrDefault(AppStyle.NEON))

    val hud: Boolean get() = style == AppStyle.HUD

    /** Simple UI removes decorative motion while keeping every feature available. */
    val simple: Boolean get() = UiPrefs.simple

    /** Main glow colour. */
    val Accent: Color get() = when (style) {
        AppStyle.AURORA -> Color(0xFF19E6C1)
        AppStyle.HUD -> Color(0xFF00E5FF)
        else -> Color(0xFF3D7BFF)
    }

    /** Second glow colour (the other end of every gradient). */
    val Accent2: Color get() = when (style) {
        AppStyle.AURORA -> Color(0xFFFF4FD8)
        AppStyle.HUD -> Color(0xFF00FFA3)
        else -> Color(0xFFA54BFF)
    }

    /** Highlight colour: section titles, values, sparks. */
    val Accent3: Color get() = when (style) {
        AppStyle.AURORA -> Color(0xFF7CFF6B)
        AppStyle.HUD -> Color(0xFF00E5FF)
        else -> Color(0xFF22E1FF)
    }

    val BgTop: Color get() = when (style) {
        AppStyle.AURORA -> Color(0xFF06141A)
        AppStyle.HUD -> Color(0xFF02090C)
        else -> Color(0xFF0B1030)
    }
    val BgMid: Color get() = when (style) {
        AppStyle.AURORA -> Color(0xFF040C10)
        AppStyle.HUD -> Color(0xFF020608)
        else -> Color(0xFF070918)
    }
    val BgBottom: Color get() = when (style) {
        AppStyle.AURORA -> Color(0xFF02070A)
        AppStyle.HUD -> Color(0xFF010304)
        else -> Color(0xFF04050C)
    }
    val Text = Color(0xFFF2F4FF)
    val Dim = Color(0xFF959CBC)
    val Header: Color get() = Accent3.copy(alpha = 0.9f)
    val Card: Color get() = if (hud) Color(0xFF00E5FF).copy(alpha = 0.035f) else Color.White.copy(alpha = 0.045f)
    val CardTop: Color get() = if (hud) Color(0xFF00E5FF).copy(alpha = 0.07f) else Color.White.copy(alpha = 0.085f)
    val Rim: Color get() = if (hud) Color(0xFF00E5FF).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f)
    val Danger = Color(0xFFFF4D6D)

    // Icon colors, iOS system palette (a touch more neon).
    val Blue = Color(0xFF3D8BFF)
    val Green = Color(0xFF30E07A)
    val Indigo = Color(0xFF6C5CFF)
    val Purple = Color(0xFFB45CFF)
    val Red = Color(0xFFFF4560)
    val Pink = Color(0xFFFF3D8B)
    val Orange = Color(0xFFFFA020)
    val Teal = Color(0xFF22D3EE)
    val Gray = Color(0xFF8E94AE)

    val RowShape: Shape get() = if (hud) CutCornerShape(9.dp) else RoundedCornerShape(24.dp)
    val TallShape: Shape get() = if (hud) CutCornerShape(11.dp) else RoundedCornerShape(26.dp)
    val CardShape: Shape get() = if (hud) CutCornerShape(12.dp) else RoundedCornerShape(26.dp)
    val PillShape: Shape get() = if (hud) CutCornerShape(6.dp) else CircleShape

    /** HUD reads like a terminal. */
    val Font: FontFamily? get() = if (hud) FontFamily.Monospace else null

    /** The glowing rim of every card. */
    val RimBrush: Brush get() = Brush.linearGradient(
        listOf(Accent.copy(alpha = 0.55f), Color.White.copy(alpha = 0.05f), Accent2.copy(alpha = 0.45f))
    )
}

/** Seconds since this composable appeared, on the frame clock (read it only while drawing). */
@Composable
fun rememberFrameSeconds(): State<Float> {
    val seconds = remember { mutableFloatStateOf(0f) }
    val simple = SetUi.simple
    LaunchedEffect(simple) {
        if (simple) {
            seconds.floatValue = 0f
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> seconds.floatValue = (now - start) / 1_000_000_000f }
        }
    }
    return seconds
}

private class Star(val x: Float, val y: Float, val vx: Float, val vy: Float, val r: Float)

/**
 * The futuristic backdrop: deep space, three slowly drifting colour lights and
 * a field of stars linked by faint lines (HUD: a grid and a scan line).
 */
@Composable
fun GraphiteBackground(modifier: Modifier = Modifier) {
    val time = rememberFrameSeconds()
    val stars = remember {
        val random = Random(7)
        List(44) {
            Star(
                random.nextFloat(), random.nextFloat(),
                (random.nextFloat() - 0.5f) * 0.012f, (random.nextFloat() - 0.5f) * 0.012f,
                0.6f + random.nextFloat() * 1.4f,
            )
        }
    }
    val a = SetUi.Accent
    val b = SetUi.Accent2
    val c = SetUi.Accent3
    val hud = SetUi.hud
    val top = SetUi.BgTop
    val mid = SetUi.BgMid
    val bottom = SetUi.BgBottom
    Canvas(modifier) {
        val t = time.value
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(0f to top, 0.5f to mid, 1f to bottom))
        // Simple UI: a calm static gradient instead of drifting lights and stars.
        if (SetUi.simple) return@Canvas
        if (!hud) {
            fun light(color: Color, x: Float, y: Float, radius: Float, alpha: Float) {
                val center = Offset(x * w, y * h)
                drawCircle(
                    Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center, radius),
                    radius,
                    center,
                )
            }
            light(a, 0.22f + 0.16f * sin(t * 0.21f), 0.16f + 0.08f * cos(t * 0.17f), w * 0.95f, 0.30f)
            light(b, 0.82f + 0.12f * cos(t * 0.19f), 0.62f + 0.14f * sin(t * 0.15f), w * 0.9f, 0.24f)
            light(c, 0.5f + 0.32f * sin(t * 0.11f), 0.4f + 0.28f * cos(t * 0.13f), w * 0.6f, 0.12f)
        } else {
            val step = 22.dp.toPx()
            val grid = c.copy(alpha = 0.06f)
            var x = 0f
            while (x < w) { drawLine(grid, Offset(x, 0f), Offset(x, h), 1f); x += step }
            var y = 0f
            while (y < h) { drawLine(grid, Offset(0f, y), Offset(w, y), 1f); y += step }
            val band = 160.dp.toPx()
            val scanY = (t * 140.dp.toPx()) % (h + band * 2) - band
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, c.copy(alpha = 0.08f), Color.Transparent),
                    startY = scanY, endY = scanY + band,
                ),
                topLeft = Offset(0f, scanY),
                size = Size(w, band),
            )
        }
        // Stars drift and bounce softly; close ones are linked by a thread of light.
        val px = FloatArray(stars.size)
        val py = FloatArray(stars.size)
        stars.forEachIndexed { i, s ->
            px[i] = bounce(s.x + s.vx * t) * w
            py[i] = bounce(s.y + s.vy * t) * h
        }
        val link = 120.dp.toPx()
        for (i in stars.indices) {
            for (j in i + 1 until stars.size) {
                val d = hypot(px[i] - px[j], py[i] - py[j])
                if (d < link) {
                    drawLine(
                        c.copy(alpha = (1f - d / link) * if (hud) 0.30f else 0.16f),
                        Offset(px[i], py[i]), Offset(px[j], py[j]), 1.dp.toPx() * 0.6f,
                    )
                }
            }
            val twinkle = 0.45f + 0.35f * sin(t * 1.3f + i)
            drawCircle(
                (if (hud) c else Color.White).copy(alpha = twinkle),
                stars[i].r.dp.toPx() * 0.8f,
                Offset(px[i], py[i]),
            )
        }
    }
}

/** 0..1 ping-pong, so drifting stars bounce off the edges. */
private fun bounce(v: Float): Float {
    val m = ((v % 2f) + 2f) % 2f
    return if (m > 1f) 2f - m else m
}

/** Order of the items on a page, for the one-by-one float-in. */
class Stagger {
    private var count = 0
    fun next(): Int = count++
}

val LocalStagger = staticCompositionLocalOf<Stagger?> { null }

/** Floats up and fades in, one item after another, when a page opens. */
fun Modifier.riseIn(): Modifier = composed {
    if (SetUi.simple) return@composed this
    val stagger = LocalStagger.current
    val index = remember { stagger?.next() ?: -1 }
    if (index < 0) return@composed this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceAtMost(12) * 38L)
        progress.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 240f))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 26.dp.toPx()
        val s = 0.95f + 0.05f * p
        scaleX = s
        scaleY = s
    }
}

/** A light that follows your finger across the card, and fades when you let go. */
fun Modifier.touchGlow(): Modifier = composed {
    if (SetUi.simple) return@composed this
    var position by remember { mutableStateOf(Offset.Unspecified) }
    val level = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val accent = SetUi.Accent
    val spark = SetUi.Accent3
    this
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                position = down.position
                scope.launch { level.animateTo(1f, tween(140)) }
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    position = change.position
                }
                scope.launch { level.animateTo(0f, tween(650)) }
            }
        }
        .drawWithContent {
            drawContent()
            val l = level.value
            val p = position
            if (l > 0.01f && p.isSpecified) {
                drawRect(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.34f * l), spark.copy(alpha = 0.08f * l), Color.Transparent),
                        center = p,
                        radius = 240.dp.toPx(),
                    )
                )
            }
        }
}

/** Kept for older screens: the backdrop under the settings. */
@Composable
fun FutureBackground(modifier: Modifier = Modifier) = GraphiteBackground(modifier)

/** One dark glass surface with a glowing rim. */
fun Modifier.setCard(shape: Shape = SetUi.RowShape): Modifier = this
    .fillMaxWidth()
    .clip(shape)
    .background(Brush.verticalGradient(listOf(SetUi.CardTop, SetUi.Card)))
    .border(0.9.dp, SetUi.RimBrush, shape)

/** Scaffold for a pushed page: glowing back button, centred title, scrolling body. */
@Composable
fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    sticky: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val time = rememberFrameSeconds()
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 14.dp)) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .size(A11yTouchTarget)
                    .clip(SetUi.PillShape)
                    .clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack)
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .drawBehind {
                            drawCircle(
                                Brush.radialGradient(listOf(SetUi.Accent.copy(alpha = 0.35f), Color.Transparent)),
                                radius = size.minDimension,
                            )
                        }
                        .clip(SetUi.PillShape)
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(1.dp, SetUi.RimBrush, SetUi.PillShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_set_back),
                        contentDescription = null,
                        tint = SetUi.Text,
                        modifier = Modifier.size(17.dp).offset(x = (-1).dp),
                    )
                }
            }
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (SetUi.hud) title.uppercase() else title,
                    color = SetUi.Text,
                    fontSize = if (SetUi.hud) 15.sp else 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = SetUi.Font,
                    letterSpacing = if (SetUi.hud) 2.sp else 0.sp,
                )
                // A thin glowing line that breathes under the title.
                Box(
                    Modifier
                        .padding(top = 5.dp)
                        .width(46.dp)
                        .height(2.dp)
                        .drawBehind {
                            val pulse = 0.55f + 0.45f * sin(time.value * 2.2f)
                            drawRoundRect(
                                Brush.horizontalGradient(
                                    listOf(Color.Transparent, SetUi.Accent3.copy(alpha = pulse), Color.Transparent)
                                ),
                                cornerRadius = CornerRadius(2f),
                            )
                        },
                )
            }
        }
        // A preview that stays put while the settings under it scroll.
        if (sticky != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 6.dp), content = sticky)
        }
        CompositionLocalProvider(LocalStagger provides remember { Stagger() }) {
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
}

/** Big page title with light running through the letters. */
@Composable
fun LargeTitle(text: String) {
    val time = rememberFrameSeconds()
    Text(
        text = if (SetUi.hud) text.uppercase() else text,
        color = SetUi.Text,
        fontSize = if (SetUi.hud) 28.sp else 36.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFamily = SetUi.Font,
        letterSpacing = if (SetUi.hud) 3.sp else (-0.5).sp,
        modifier = Modifier
            .padding(start = 6.dp, top = 22.dp, bottom = 4.dp)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val w = size.width.coerceAtLeast(1f)
                val shift = (time.value * 0.22f % 1f) * w * 2f
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.White, SetUi.Accent3, SetUi.Accent2, Color.White),
                        start = Offset(shift - w, 0f),
                        end = Offset(shift, size.height),
                        tileMode = TileMode.Mirror,
                    ),
                    blendMode = BlendMode.SrcIn,
                )
            },
    )
}

@Composable
fun SectionHeader(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .riseIn()
            .padding(start = 8.dp, end = 6.dp, top = 26.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .drawBehind {
                    drawCircle(SetUi.Accent3.copy(alpha = 0.35f), radius = size.minDimension * 1.3f)
                    drawCircle(SetUi.Accent3)
                },
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = text.uppercase(),
            color = SetUi.Header,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = SetUi.Font,
            letterSpacing = 2.sp,
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(Brush.horizontalGradient(listOf(SetUi.Accent.copy(alpha = 0.45f), Color.Transparent))),
        )
    }
}

/** Grey help text under a group. */
@Composable
fun Footnote(text: String) {
    Text(
        text = text,
        color = SetUi.Dim.copy(alpha = 0.95f),
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontFamily = SetUi.Font,
        modifier = Modifier.riseIn().padding(start = 17.dp, end = 17.dp, top = 7.dp, bottom = 4.dp),
    )
}

@Composable
fun RowGap() = Spacer(Modifier.height(8.dp))

/** Glowing rounded-square badge with a white glyph (HUD: an outlined chip). */
@Composable
fun IconBadge(@DrawableRes icon: Int, tint: Color, size: Dp = 30.dp, description: String? = null) {
    val shape = if (SetUi.hud) CutCornerShape(size * 0.2f) else RoundedCornerShape(size * 0.3f)
    val hud = SetUi.hud
    Box(
        Modifier
            .size(size)
            .drawBehind {
                drawCircle(
                    Brush.radialGradient(listOf(tint.copy(alpha = 0.45f), Color.Transparent)),
                    radius = this.size.minDimension * 0.95f,
                )
            }
            .clip(shape)
            .then(
                if (hud) {
                    Modifier.background(tint.copy(alpha = 0.10f)).border(1.dp, tint, shape)
                } else {
                    Modifier
                        .background(Brush.linearGradient(listOf(tint, tint.copy(alpha = 0.55f))))
                        .border(0.8.dp, Color.White.copy(alpha = 0.30f), shape)
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            tint = if (hud) tint else Color.White,
            modifier = Modifier.size(size * 0.56f),
        )
    }
}

@Composable
private fun pressScale(interaction: MutableInteractionSource): Float {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.965f else 1f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "rowScale",
    )
    return scale
}

/**
 * The general row: optional icon, title, optional subtitle, and on the right
 * either a value with a chevron, an action word, or any trailing content.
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
    role: Role = Role.Button,
    checked: Boolean? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = if (onClick != null) pressScale(interaction) else 1f
    Row(
        modifier
            .riseIn()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .setCard(if (subtitle != null) SetUi.TallShape else SetUi.RowShape)
            .touchGlow()
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = role,
                        onClickLabel = title,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            )
            .then(
                if (onClick != null) {
                    val description = listOfNotNull(title, subtitle, value, action).joinToString(", ")
                    Modifier.semantics {
                        contentDescription = description
                        this.role = role
                        if (checked != null) {
                            this.toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                        }
                    }
                } else {
                    Modifier
                }
            )
            .heightIn(min = 56.dp)
            .padding(
                start = if (icon != null) 12.dp else 18.dp,
                end = 16.dp,
                top = if (subtitle != null) 14.dp else 11.dp,
                bottom = if (subtitle != null) 14.dp else 11.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconBadge(icon, tint)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = titleColor,
                fontSize = 16.5.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = SetUi.Font,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = SetUi.Dim, fontSize = 13.5.sp, lineHeight = 17.sp, fontFamily = SetUi.Font)
            }
        }
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                value,
                color = SetUi.Accent3.copy(alpha = 0.85f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = SetUi.Font,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (action != null) {
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .clip(SetUi.PillShape)
                    .background(Brush.horizontalGradient(listOf(SetUi.Accent, SetUi.Accent2)))
                    .padding(horizontal = 13.dp, vertical = 6.dp),
            ) {
                Text(action, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = SetUi.Font)
            }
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
                tint = SetUi.Accent3.copy(alpha = 0.7f),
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
    // The row is the single switch target. The visual switch must not add a
    // second clickable semantics node (which TalkBack would focus twice).
    trailing = { IosSwitch(checked, onCheckedChange, label = title, interactive = false) },
    role = Role.Switch,
    checked = checked,
)

/** Bigger glass box for previews, sliders and segmented controls. */
@Composable
fun GroupCard(
    modifier: Modifier = Modifier,
    padding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.riseIn().setCard(SetUi.CardShape).touchGlow().padding(padding),
        content = content,
    )
}

/** Neon switch: a glowing gradient track when on, dark glass when off. */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    interactive: Boolean = true,
) {
    val position by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "iosSwitch",
    )
    val trackStart by animateColorAsState(
        if (checked) SetUi.Accent else Color.White.copy(alpha = 0.12f),
        label = "trackStart",
    )
    val trackEnd by animateColorAsState(
        if (checked) SetUi.Accent2 else Color.White.copy(alpha = 0.08f),
        label = "trackEnd",
    )
    val shape = SetUi.PillShape
    // The visible track stays 31dp high, while the clickable area is 48dp.
    Box(
        modifier
            .width(52.dp)
            .defaultMinSize(minHeight = A11yTouchTarget)
            .clip(shape)
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Switch,
                        onClickLabel = label ?: "Toggle",
                    ) { onCheckedChange(!checked) }
                } else {
                    Modifier
                }
            )
            .then(
                if (interactive) {
                    Modifier.semantics {
                        this.toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                        this.role = Role.Switch
                        if (label != null) contentDescription = label
                    }
                } else {
                    Modifier
                }
            )
            .padding(vertical = (A11yTouchTarget - 31.dp) / 2),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(52.dp)
                .height(31.dp)
                .drawBehind {
                    if (position > 0.01f) {
                        drawRoundRect(
                            Brush.radialGradient(
                                listOf(SetUi.Accent.copy(alpha = 0.45f * position), Color.Transparent),
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = size.width,
                            ),
                            topLeft = Offset(-size.width * 0.3f, -size.height * 0.5f),
                            size = Size(size.width * 1.6f, size.height * 2f),
                        )
                    }
                }
                .clip(shape)
                .background(Brush.horizontalGradient(listOf(trackStart, trackEnd)))
                .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape)
                .padding(2.5.dp),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .size(26.dp)
                    .offset(x = 21.dp * position)
                    .shadow(4.dp, shape)
                    .clip(shape)
                    .background(Color.White),
            )
        }
    }
}

/** Segmented control with a sliding glowing capsule. */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = SetUi.PillShape
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(A11yTouchTarget)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.8.dp, SetUi.Rim, shape)
            .padding(3.dp),
    ) {
        val count = options.size.coerceAtLeast(1)
        val segment = maxWidth / count
        val x by animateDpAsState(
            segment * selected.coerceIn(0, count - 1),
            spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
            label = "segment",
        )
        // selected = -1: nothing picked in this row (a second row holds the choice).
        if (selected >= 0) Box(
            Modifier
                .offset(x = x)
                .width(segment)
                .fillMaxHeight()
                .shadow(8.dp, shape, ambientColor = SetUi.Accent, spotColor = SetUi.Accent)
                .clip(shape)
                .background(Brush.horizontalGradient(listOf(SetUi.Accent, SetUi.Accent2)))
                .border(0.8.dp, Color.White.copy(alpha = 0.35f), shape),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selected
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                            onClickLabel = label,
                        ) { onSelect(index) }
                        .semantics {
                            this.selected = isSelected
                            contentDescription = label
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) Color.White else SetUi.Text.copy(alpha = 0.6f),
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = SetUi.Font,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Segmented control inside its own glass box, as on the preview pages. */
@Composable
fun SegmentedCard(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    GroupCard(padding = 6.dp) { Segmented(options, selected, onSelect) }
}

/** Slider row: label and value above, a glowing gradient track and a white thumb. */
@Composable
fun IosSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueText: String? = null,
) {
    val a = SetUi.Accent
    val c = SetUi.Accent3
    GroupCard(padding = 0.dp) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = SetUi.Text, fontSize = 16.5.sp, fontFamily = SetUi.Font)
                Spacer(Modifier.weight(1f))
                if (valueText != null) {
                    Text(valueText, color = SetUi.Accent3, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = SetUi.Font)
                }
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(A11yTouchTarget)
                    .semantics {
                        contentDescription = label
                        role = Role.ValuePicker
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            currentValue = value.coerceIn(0f, 1f),
                            range = 0f..1f,
                            valueText = valueText,
                        )
                        this.setProgress(action = { next ->
                            onValueChange(next.coerceIn(0f, 1f))
                            true
                        })
                    }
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
                    color = Color.White.copy(alpha = 0.12f),
                    topLeft = Offset(0f, cy - track / 2f),
                    size = Size(size.width, track),
                    cornerRadius = CornerRadius(track / 2f),
                )
                val cx = thumbW / 2f + (size.width - thumbW) * value.coerceIn(0f, 1f)
                // Glow under the filled part.
                drawRoundRect(
                    color = a.copy(alpha = 0.25f),
                    topLeft = Offset(0f, cy - track * 1.5f),
                    size = Size(cx, track * 3f),
                    cornerRadius = CornerRadius(track * 1.5f),
                )
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(a, c), startX = 0f, endX = cx.coerceAtLeast(1f)),
                    topLeft = Offset(0f, cy - track / 2f),
                    size = Size(cx, track),
                    cornerRadius = CornerRadius(track / 2f),
                )
                drawCircle(
                    Brush.radialGradient(listOf(c.copy(alpha = 0.45f), Color.Transparent), Offset(cx, cy), thumbW),
                    radius = thumbW,
                    center = Offset(cx, cy),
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
        Text(text, color = SetUi.Dim, fontSize = 14.sp, fontFamily = SetUi.Font)
    }
}

/* ------------------------------------------------------------------ */
/* Futuristic pieces for the main page                                 */
/* ------------------------------------------------------------------ */

/** The living orb: a breathing core inside two counter-spinning rings of light. */
@Composable
fun StatusOrb(on: Boolean, modifier: Modifier = Modifier, size: Dp = 84.dp) {
    val time = rememberFrameSeconds()
    val level by animateFloatAsState(if (on) 1f else 0.25f, tween(600), label = "orbLevel")
    Canvas(modifier.size(size)) {
        val t = time.value
        val r = this.size.minDimension / 2f
        val center = Offset(r, r)
        val a = SetUi.Accent
        val b = SetUi.Accent2
        val c = SetUi.Accent3
        drawCircle(Brush.radialGradient(listOf(a.copy(alpha = 0.35f * level), Color.Transparent), center, r * 1.3f), r * 1.3f, center)
        // Outer ring: a bright arc chasing round.
        val sweep = Brush.sweepGradient(listOf(Color.Transparent, a, b, Color.Transparent), center)
        val rot = (t * 70f) % 360f
        drawArc(
            brush = sweep,
            startAngle = rot,
            sweepAngle = 250f,
            useCenter = false,
            topLeft = Offset(center.x - r * 0.94f, center.y - r * 0.94f),
            size = Size(r * 1.88f, r * 1.88f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
            alpha = 0.4f + 0.6f * level,
        )
        // Inner dotted ring the other way.
        val dots = 24
        for (i in 0 until dots) {
            val angle = (i * 360f / dots - t * 40f) * (PI / 180f).toFloat()
            drawCircle(
                c.copy(alpha = (0.25f + 0.5f * ((i % 3) / 2f)) * level),
                1.3.dp.toPx(),
                Offset(center.x + cos(angle) * r * 0.76f, center.y + sin(angle) * r * 0.76f),
            )
        }
        // Breathing core.
        val breathe = 1f + 0.07f * sin(t * 1.8f)
        val core = r * 0.5f * breathe
        if (SetUi.hud) {
            val s = core * 1.3f
            drawRect(c.copy(alpha = 0.18f), Offset(center.x - s / 2, center.y - s / 2), Size(s, s))
            drawRect(c, Offset(center.x - s / 2, center.y - s / 2), Size(s, s), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        } else {
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White, c, a, b.copy(alpha = 0.9f)),
                    center = Offset(center.x - core * 0.3f, center.y - core * 0.35f),
                    radius = core * 1.6f,
                ),
                core,
                center,
                alpha = 0.35f + 0.65f * level,
            )
        }
    }
}

/** The big glowing button with colour flowing through it. */
@Composable
fun GlowButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val time = rememberFrameSeconds()
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction)
    val shape = if (SetUi.hud) CutCornerShape(10.dp) else RoundedCornerShape(22.dp)
    Box(
        modifier
            .riseIn()
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(18.dp, shape, ambientColor = SetUi.Accent, spotColor = SetUi.Accent)
            .clip(shape)
            .drawBehind {
                if (SetUi.hud) {
                    drawRect(SetUi.Accent.copy(alpha = 0.08f))
                } else {
                    val w = size.width
                    val shift = (time.value * 0.25f % 1f) * w * 2f
                    drawRect(
                        Brush.linearGradient(
                            listOf(SetUi.Accent, SetUi.Accent2, SetUi.Accent),
                            start = Offset(shift - w, 0f),
                            end = Offset(shift, 0f),
                            tileMode = TileMode.Repeated,
                        )
                    )
                }
            }
            .border(1.dp, if (SetUi.hud) SetUi.Accent else Color.White.copy(alpha = 0.35f), shape)
            .touchGlow()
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
            .padding(vertical = 17.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (SetUi.hud) text.uppercase() else text,
            color = if (SetUi.hud) SetUi.Accent else Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = SetUi.Font,
            letterSpacing = if (SetUi.hud) 3.sp else 0.3.sp,
        )
    }
}

/** A small glass stat: a number that counts up, and a label. */
@Composable
fun StatCard(value: Int, label: String, modifier: Modifier = Modifier, suffix: String = "") {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(value) { shown.animateTo(value.toFloat(), tween(1100)) }
    Column(
        modifier
            .riseIn()
            .clip(SetUi.CardShape)
            .background(Brush.verticalGradient(listOf(SetUi.CardTop, SetUi.Card)))
            .border(0.9.dp, SetUi.RimBrush, SetUi.CardShape)
            .touchGlow()
            .padding(horizontal = 12.dp, vertical = 13.dp),
    ) {
        Text(
            "${shown.value.toInt()}$suffix",
            color = SetUi.Text,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = SetUi.Font,
        )
        Spacer(Modifier.height(2.dp))
        Text(label.uppercase(), color = SetUi.Dim, fontSize = 10.5.sp, letterSpacing = 1.sp, fontFamily = SetUi.Font, maxLines = 1)
    }
}

/** A square glass tile that opens a page: glowing icon, name and a value. */
@Composable
fun GlassTile(
    title: String,
    @DrawableRes icon: Int,
    tint: Color,
    modifier: Modifier = Modifier,
    value: String? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction)
    val description = listOfNotNull(title, value).joinToString(", ")
    Column(
        modifier
            .riseIn()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(SetUi.CardShape)
            .background(Brush.verticalGradient(listOf(SetUi.CardTop, SetUi.Card)))
            .border(0.9.dp, SetUi.RimBrush, SetUi.CardShape)
            .touchGlow()
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = title,
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                role = Role.Button
            }
            .heightIn(min = 112.dp)
            .padding(15.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, tint, 40.dp)
            Spacer(Modifier.weight(1f))
            Icon(
                painterResource(R.drawable.ic_set_chevron),
                contentDescription = null,
                tint = SetUi.Accent3.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Column {
            Text(title, color = SetUi.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = SetUi.Font, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (value != null) {
                Spacer(Modifier.height(2.dp))
                Text(value, color = SetUi.Dim, fontSize = 12.5.sp, fontFamily = SetUi.Font, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Two tiles side by side. */
@Composable
fun TileRow(content: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        content(Modifier.weight(1f))
    }
}

/** A blinking status dot with a word, for the hero card. */
@Composable
fun StatusChip(text: String, color: Color) {
    val time = rememberFrameSeconds()
    Row(
        Modifier
            .clip(SetUi.PillShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .drawBehind {
                    val blink = 0.35f + 0.65f * ((sin(time.value * 3.6f) + 1f) / 2f)
                    drawCircle(color.copy(alpha = 0.4f * blink), radius = size.minDimension * 1.2f)
                    drawCircle(color.copy(alpha = blink))
                },
        )
        Spacer(Modifier.width(6.dp))
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = SetUi.Font)
    }
}
