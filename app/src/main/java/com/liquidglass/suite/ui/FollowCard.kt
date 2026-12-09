package com.liquidglass.suite.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.BuildConfig

/**
 * The owner's social names. Lidox is free, so after each update the app asks
 * once for a follow. Leave a name empty to hide that button; if all three are
 * empty the card does not show at all.
 */
object FollowLinks {
    const val INSTAGRAM = "crazycapture_"
    const val TIKTOK = "mafiastatus12"
    /** A page name ("lidox") or a full link ("https://facebook.com/lidox"). */
    const val FACEBOOK = "https://www.facebook.com/share/19uiMmK1ax/"

    fun normalize(raw: String): String = raw.trim().removePrefix("@").trim().trimEnd('/')

    fun instagram(raw: String): String? =
        normalize(raw).takeIf { it.isNotEmpty() }?.let { "https://www.instagram.com/$it/" }

    fun tiktok(raw: String): String? =
        normalize(raw).takeIf { it.isNotEmpty() }?.let { "https://www.tiktok.com/@$it" }

    fun facebook(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        if (value.startsWith("https://") || value.startsWith("http://")) return value
        val name = normalize(value)
        return if (name.isEmpty()) null else "https://www.facebook.com/$name"
    }

    /** Label, link and brand colour of every button that has a name. */
    fun buttons(): List<Triple<String, String, Long>> = listOfNotNull(
        instagram(INSTAGRAM)?.let { Triple("Instagram", it, 0xFFE4405F) },
        tiktok(TIKTOK)?.let { Triple("TikTok", it, 0xFF25F4EE) },
        facebook(FACEBOOK)?.let { Triple("Facebook", it, 0xFF1877F2) },
    )
}

/** The one-time card shows once per version: after a new update installs. */
object FollowCardGate {
    fun shouldShow(seenVersion: String?, currentVersion: String): Boolean =
        currentVersion.isNotBlank() && seenVersion != currentVersion
}

/** Remembers the last version that showed (or was skipped) the card. */
object FollowPrefs {
    private const val FILE = "follow_card"
    private const val KEY = "seen_version"

    private fun store(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun seen(context: Context): String? = store(context).getString(KEY, null)

    fun markSeen(context: Context, version: String) {
        store(context).edit().putString(KEY, version).apply()
    }
}

/**
 * "Lidox is free" card at the top of Settings. One row of follow buttons and a
 * Skip. Skip writes the current version, so it comes back only after the next
 * update — it never blocks the app and nothing is gated behind a follow.
 */
@Composable
fun FollowBanner() {
    val context = LocalContext.current
    val version = BuildConfig.VERSION_NAME
    var show by remember { mutableStateOf(FollowCardGate.shouldShow(FollowPrefs.seen(context), version)) }
    if (!show) return
    val buttons = remember { FollowLinks.buttons() }
    if (buttons.isEmpty()) return

    fun close() {
        FollowPrefs.markSeen(context, version)
        show = false
    }

    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .padding(bottom = 14.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF3A2352), Color(0xFF221733))))
            .border(0.8.dp, Color.White.copy(alpha = 0.18f), shape)
            .padding(16.dp),
    ) {
        Text(
            "Lidox is free",
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "No payment, no ads. If you like it, follow us. It helps us make more updates.",
            color = Color.White.copy(alpha = 0.80f),
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            buttons.forEach { (label, url, color) ->
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color(color))
                        .clickable {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        label,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Skip",
                color = Color.White.copy(alpha = 0.70f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { close() }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "Shows once after each update",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 12.sp,
            )
        }
    }
}
