package com.liquidglass.suite.lockscreen

import android.graphics.Bitmap
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.R
import com.liquidglass.suite.ui.AccessibleTextButton
import com.liquidglass.suite.ui.a11yLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.absoluteValue

private val IosBlue = Color(0xFF0A84FF)

/**
 * The iOS lock screen gallery: long-press the lock screen, swipe between your
 * lock screens and tap one to switch to it. \u201c+\u201d adds a photo,
 * \u201cCustomise\u201d opens Font & Colour.
 */
@Composable
fun LockGallery(onCustomise: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val files by LockWallpapers.files.collectAsState()
    val current by LockWallpapers.current.collectAsState()
    val thumbs = remember { mutableStateMapOf<String, Bitmap>() }
    var alsoHome by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { LockWallpapers.load(context) } }
    LaunchedEffect(files) {
        files.filter { it.name !in thumbs }.forEach { file ->
            val bitmap = withContext(Dispatchers.IO) { LockWallpapers.thumbnail(file) }
            if (bitmap != null) thumbs[file.name] = bitmap
        }
    }

    val startPage = remember(files.isEmpty()) {
        files.indexOfFirst { it.name == current }.coerceAtLeast(0)
    }
    val pager = rememberPagerState(initialPage = startPage, pageCount = { files.size + 1 })

    fun use(file: File) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val applied = LockWallpapers.apply(context, file, alsoHome)
                // New picture → new depth cut-out, made from the photo itself.
                if (applied) {
                    WallpaperDepth.clearCapture(context)
                    WallpaperDepth.fromFile(context, file)
                    WallpaperDepth.bump()
                }
                applied
            }
            busy = false
            Toast.makeText(
                context,
                if (ok) "Lock Screen changed" else "Android did not allow changing the wallpaper",
                Toast.LENGTH_SHORT,
            ).show()
            if (ok) onClose()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val added = withContext(Dispatchers.IO) { LockWallpapers.add(context, uri) }
            if (added == null) {
                Toast.makeText(context, "Could not open that photo", Toast.LENGTH_SHORT).show()
            } else {
                val index = LockWallpapers.files.value.indexOfFirst { it.name == added.name }
                if (index >= 0) pager.animateScrollToPage(index)
            }
        }
    }
    fun addPhoto() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    val now = remember { Date() }
    val clock = remember {
        SimpleDateFormat(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", Locale.getDefault()).format(now)
    }
    val date = remember { SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(now) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(18.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val cardHeight = maxHeight * 0.92f
                val cardWidth = minOf(cardHeight * 0.48f, maxWidth * 0.68f)
                val side = (maxWidth - cardWidth) / 2
                HorizontalPager(
                    state = pager,
                    contentPadding = PaddingValues(horizontal = side),
                    pageSpacing = 14.dp,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue
                    val scale = 1f - 0.10f * offset.coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - 0.35f * offset.coerceIn(0f, 1f)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val file = files.getOrNull(page)
                        val shape = RoundedCornerShape(34.dp)
                        Box(
                            Modifier
                                .size(cardWidth, cardHeight)
                                .shadow(18.dp, shape)
                                .clip(shape)
                                .background(Color(0xFF1C1C1E))
                                .border(
                                    if (file != null && file.name == current) 2.dp else 0.8.dp,
                                    if (file != null && file.name == current) Color.White else Color.White.copy(alpha = 0.16f),
                                    shape,
                                )
                                .clickable { if (file == null) addPhoto() else use(file) },
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            if (file == null) {
                                Column(
                                    Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Box(
                                        Modifier.size(64.dp).clip(CircleShape).background(IosBlue),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(painterResource(R.drawable.ic_cc_add), "Add", tint = Color.White, modifier = Modifier.size(30.dp))
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    Text("Add New", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Pick a photo for a new Lock Screen",
                                        color = Color.White.copy(alpha = 0.6f),
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                                    )
                                }
                            } else {
                                thumbs[file.name]?.let { bitmap ->
                                    Image(
                                        bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0f to Color.Black.copy(alpha = 0.25f),
                                                0.4f to Color.Transparent,
                                            )
                                        )
                                )
                                Column(
                                    Modifier.padding(top = 26.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(date, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(clock, color = Color.White, fontSize = 58.sp, fontWeight = FontWeight.Bold, lineHeight = 60.sp)
                                }
                                if (file.name == current) {
                                    Text(
                                        "Current",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 16.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.35f))
                                            .padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            val selected = files.getOrNull(pager.currentPage)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                GalleryPill("Customise", onClick = onCustomise)
                if (selected != null) {
                    GalleryPill("Remove", color = Color(0xFFFF6961)) {
                        thumbs.remove(selected.name)
                        LockWallpapers.remove(context, selected)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GalleryPill(
                    if (alsoHome) "\u2713 Home Screen too" else "Lock Screen only",
                    color = Color.White.copy(alpha = 0.85f),
                ) { alsoHome = !alsoHome }
                Spacer(Modifier.width(14.dp))
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(IosBlue)
                        .clickable(onClickLabel = "Add Lock Screen") { addPhoto() }
                        .a11yLabel("Add Lock Screen"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_cc_add), "Add Lock Screen", tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun GalleryPill(label: String, color: Color = Color.White, onClick: () -> Unit) {
    AccessibleTextButton(
        label = label,
        background = Color.White.copy(alpha = 0.16f),
        onClick = onClick,
    ) {
        Text(
            label,
            color = color,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
