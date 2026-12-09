package com.liquidglass.suite.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Hosted privacy policy and plain-English in-app summary. */
object PrivacyLinks {
    const val SITE_PRIVACY_URL = "https://lidox-hub-download-c7eqx6.freebuff.site/privacy.html"
    const val REPO_PRIVACY_URL = "https://github.com/crazycapturec-a11y/dynamic-bar-/blob/main/PRIVACY.md"

    fun openOnline(context: Context, url: String = SITE_PRIVACY_URL) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            if (url != REPO_PRIVACY_URL) {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(REPO_PRIVACY_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }
    }
}

@Composable
internal fun PrivacyPolicyPage() {
    val context = LocalContext.current

    GroupCard(padding = 18.dp) {
        Text(
            "Everything stays on your device",
            color = SetUi.Text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = SetUi.Font,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Lidox Hub does not collect personal data, does not require an account, and contains no ads or analytics SDKs. Preferences, notification history, and chosen wallpapers stay in private storage on this phone.",
            color = SetUi.Dim,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontFamily = SetUi.Font,
        )
    }

    SectionHeader("Accessibility Service")
    GroupCard(padding = 16.dp) {
        PolicyPoint(
            "What it accesses",
            "Only the package name of the active foreground window (and top-edge touch placement above the status bar).",
        )
        Spacer(Modifier.height(10.dp))
        PolicyPoint(
            "Why it is used",
            "Keeps the Dynamic Bar touchable above the status bar, opens Quick Settings or Power Menu when tapped, and detects when a game, camera, assistant, or biometric prompt opens.",
        )
        Spacer(Modifier.height(10.dp))
        PolicyPoint(
            "What it never does",
            "Never reads text, passwords, or window content, never captures screenshots (in the Play release), and never sends data off your device.",
        )
    }

    SectionHeader("Optional Permissions")
    GroupCard(padding = 16.dp) {
        PolicyPoint(
            "Notification Access",
            "Reads notifications and media controls locally so cards and players work on your phone.",
        )
        Spacer(Modifier.height(10.dp))
        PolicyPoint(
            "Location (foreground only)",
            "Used only when you open the Wi-Fi list in Control Centre or turn on Weather (which rounds coordinates to 2 decimal places before querying Open-Meteo over HTTPS).",
        )
        Spacer(Modifier.height(10.dp))
        PolicyPoint(
            "Phone, Bluetooth & Calendar",
            "Used locally on-device for incoming call cards, device battery pills, and upcoming calendar widgets when enabled.",
        )
    }

    SectionHeader("Full Policy")
    SetRow(
        "Open Privacy Policy online",
        subtitle = PrivacyLinks.SITE_PRIVACY_URL,
        chevron = true,
        onClick = { PrivacyLinks.openOnline(context, PrivacyLinks.SITE_PRIVACY_URL) },
    )
    RowGap()
    SetRow(
        "Open on GitHub",
        subtitle = "View PRIVACY.md in the repository",
        chevron = true,
        onClick = { PrivacyLinks.openOnline(context, PrivacyLinks.REPO_PRIVACY_URL) },
    )
    Footnote(
        "Lidox Hub is an independent Android app and is not affiliated with or endorsed by Apple Inc. or Google LLC.",
    )
}

@Composable
private fun PolicyPoint(title: String, body: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, color = SetUi.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = SetUi.Font)
        Spacer(Modifier.height(2.dp))
        Text(body, color = SetUi.Dim, fontSize = 13.5.sp, lineHeight = 19.sp, fontFamily = SetUi.Font)
    }
}

@Composable
internal fun DisclosureActionButtons(
    declineLabel: String = "Not now",
    acceptLabel: String = "Agree & Continue",
    onDecline: () -> Unit,
    onAccept: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            declineLabel,
            color = SetUi.Text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = SetUi.Font,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, SetUi.Border, RoundedCornerShape(16.dp))
                .clickable(onClick = onDecline)
                .padding(vertical = 14.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Text(
            acceptLabel,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = SetUi.Font,
            modifier = Modifier
                .weight(1.3f)
                .clip(RoundedCornerShape(16.dp))
                .background(SetUi.Accent)
                .clickable(onClick = onAccept)
                .padding(vertical = 14.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}
