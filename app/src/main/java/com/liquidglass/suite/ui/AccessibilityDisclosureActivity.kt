package com.liquidglass.suite.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.lockscreen.DepthCaptureService

/**
 * Tracks explicit in-app consent for the Google Play Prominent Disclosure
 * shown before navigating to Android's Accessibility settings.
 */
object AccessibilityConsent {
    private const val PREFS = "accessibility_consent"
    private const val KEY_ACCEPTED_AT = "accepted_at"

    fun hasConsented(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_ACCEPTED_AT, 0L) > 0L

    fun recordConsent(context: Context, nowMs: Long = System.currentTimeMillis()) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_ACCEPTED_AT, nowMs)
            .apply()
    }
}

/**
 * Google Play Prominent Disclosure & Consent screen presented before taking the
 * user to Android's Accessibility settings for [DepthCaptureService].
 */
class AccessibilityDisclosureActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setMotionContent {
            LiquidGlassTheme {
                AccessibilityDisclosureScreen(
                    onOpenPrivacyPolicy = { PrivacyLinks.openOnline(this) },
                    onDecline = { finish() },
                    onAccept = {
                        AccessibilityConsent.recordConsent(this)
                        DepthCaptureService.openSystemSettings(this)
                        finish()
                    },
                )
            }
        }
    }

    companion object {
        fun launch(context: Context) {
            val intent = Intent(context, AccessibilityDisclosureActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }
}

@Composable
private fun AccessibilityDisclosureScreen(
    onOpenPrivacyPolicy: () -> Unit,
    onDecline: () -> Unit,
    onAccept: () -> Unit,
) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(SetUi.BgBottom)) {
        GraphiteBackground(Modifier.fillMaxSize())
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(scroll),
            ) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Accessibility Service Disclosure",
                    color = SetUi.Text,
                    fontSize = 26.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SetUi.Font,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Lidox Hub requests Android Accessibility permission for its optional \"Lidox Dynamic Bar helper\" service. Please review exactly how it works before turning it on.",
                    color = SetUi.Dim,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    fontFamily = SetUi.Font,
                )

                Spacer(Modifier.height(18.dp))
                GroupCard(padding = 16.dp) {
                    DisclosureRow(
                        "1. Status-bar overlay & touch gestures",
                        "Draws the Dynamic Bar and top-edge gesture handles above the system status bar so taps and swipes work reliably across apps.",
                    )
                    Spacer(Modifier.height(12.dp))
                    DisclosureRow(
                        "2. Foreground app package detection",
                        "Receives window-change events containing only the active app's package name (such as a game, camera, assistant, or system biometric prompt) so Hide in apps, Game Mode, and assistant/biometric visuals respond automatically.",
                    )
                    Spacer(Modifier.height(12.dp))
                    DisclosureRow(
                        "3. System panel shortcuts",
                        "Triggers Android Quick Settings, Power Menu, or dismisses the system shade when you tap those shortcuts or swipe from your configured top-edge handle.",
                    )
                }

                Spacer(Modifier.height(14.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(SetUi.Green.copy(alpha = 0.12f))
                        .border(1.dp, SetUi.Green.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                ) {
                    Text(
                        "What Lidox Hub NEVER does",
                        color = SetUi.Green,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SetUi.Font,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Lidox Hub does NOT read text, passwords, messages, or content on your screen (window content access is disabled), does NOT take screenshots or record audio, and does NOT collect, log remotely, or share any data off your device.",
                        color = SetUi.Text,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        fontFamily = SetUi.Font,
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    "You can turn this helper off at any time in Android Settings -> Accessibility. Read our Privacy Policy for full details.",
                    color = SetUi.Accent3,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    fontFamily = SetUi.Font,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenPrivacyPolicy)
                        .padding(vertical = 6.dp),
                )
                Spacer(Modifier.height(14.dp))
            }

            Spacer(Modifier.height(10.dp))
            DisclosureActionButtons(
                declineLabel = "Not now",
                acceptLabel = "Agree & Continue",
                onDecline = onDecline,
                onAccept = onAccept,
            )
        }
    }
}

@Composable
private fun DisclosureRow(title: String, detail: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(SetUi.Accent3),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = SetUi.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = SetUi.Font)
            Spacer(Modifier.height(3.dp))
            Text(detail, color = SetUi.Dim, fontSize = 13.5.sp, lineHeight = 19.sp, fontFamily = SetUi.Font)
        }
    }
}
