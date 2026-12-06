package com.liquidglass.suite.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.provider.MediaStore
import android.provider.Telephony
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** The iPhone-style icons drawn for the phone's own apps. */
enum class IosGlyph {
    Phone, Messages, Camera, Photos, Settings, Clock, Calculator, Browser, Music, Mail,
    Calendar, Maps, Weather, Notes, Contacts, Files, Store, VoiceMemos, Health, Wallet, Reminders,
}

/**
 * iPhone-look icons for the built-in apps (Phone, Messages, Camera, Photos,
 * Settings…), drawn here in the iOS style: our own drawings, not Apple's
 * pictures. Other apps keep their own icon in the iOS rounded square.
 */
object IosIcons {

    /** Known packages (Samsung, Google and stock Android). */
    internal val byPackage: Map<String, IosGlyph> = mapOf(
        "com.samsung.android.dialer" to IosGlyph.Phone,
        "com.google.android.dialer" to IosGlyph.Phone,
        "com.android.dialer" to IosGlyph.Phone,
        "com.samsung.android.messaging" to IosGlyph.Messages,
        "com.google.android.apps.messaging" to IosGlyph.Messages,
        "com.android.messaging" to IosGlyph.Messages,
        "com.sec.android.app.camera" to IosGlyph.Camera,
        "com.google.android.GoogleCamera" to IosGlyph.Camera,
        "com.android.camera2" to IosGlyph.Camera,
        "com.sec.android.gallery3d" to IosGlyph.Photos,
        "com.google.android.apps.photos" to IosGlyph.Photos,
        "com.android.gallery3d" to IosGlyph.Photos,
        "com.android.settings" to IosGlyph.Settings,
        "com.sec.android.app.clockpackage" to IosGlyph.Clock,
        "com.google.android.deskclock" to IosGlyph.Clock,
        "com.android.deskclock" to IosGlyph.Clock,
        "com.sec.android.app.popupcalculator" to IosGlyph.Calculator,
        "com.google.android.calculator" to IosGlyph.Calculator,
        "com.android.calculator2" to IosGlyph.Calculator,
        "com.sec.android.app.sbrowser" to IosGlyph.Browser,
        "com.android.browser" to IosGlyph.Browser,
        "com.samsung.android.app.music" to IosGlyph.Music,
        "com.sec.android.app.music" to IosGlyph.Music,
        "com.samsung.android.email.provider" to IosGlyph.Mail,
        "com.android.email" to IosGlyph.Mail,
        "com.samsung.android.calendar" to IosGlyph.Calendar,
        "com.google.android.calendar" to IosGlyph.Calendar,
        "com.android.calendar" to IosGlyph.Calendar,
        "com.google.android.apps.maps" to IosGlyph.Maps,
        "com.sec.android.daemonapp" to IosGlyph.Weather,
        "com.google.android.apps.weather" to IosGlyph.Weather,
        "com.samsung.android.app.notes" to IosGlyph.Notes,
        "com.google.android.keep" to IosGlyph.Notes,
        "com.samsung.android.app.contacts" to IosGlyph.Contacts,
        "com.google.android.contacts" to IosGlyph.Contacts,
        "com.android.contacts" to IosGlyph.Contacts,
        "com.sec.android.app.myfiles" to IosGlyph.Files,
        "com.google.android.apps.nbu.files" to IosGlyph.Files,
        "com.google.android.documentsui" to IosGlyph.Files,
        "com.android.vending" to IosGlyph.Store,
        "com.sec.android.app.samsungapps" to IosGlyph.Store,
        "com.sec.android.app.voicenote" to IosGlyph.VoiceMemos,
        "com.google.android.apps.recorder" to IosGlyph.VoiceMemos,
        "com.sec.android.app.shealth" to IosGlyph.Health,
        "com.samsung.android.spay" to IosGlyph.Wallet,
        "com.google.android.apps.walletnfcrel" to IosGlyph.Wallet,
        "com.samsung.android.app.reminder" to IosGlyph.Reminders,
        "com.google.android.apps.tasks" to IosGlyph.Reminders,
    )

    /** iPhone names, only for stock apps whose own name is just a description. */
    private val names: Map<String, String> = mapOf(
        "com.samsung.android.dialer" to "Phone",
        "com.samsung.android.messaging" to "Messages",
        "com.sec.android.app.camera" to "Camera",
        "com.sec.android.gallery3d" to "Photos",
        "com.android.settings" to "Settings",
        "com.sec.android.app.clockpackage" to "Clock",
        "com.sec.android.app.popupcalculator" to "Calculator",
        "com.samsung.android.app.music" to "Music",
        "com.samsung.android.email.provider" to "Mail",
        "com.samsung.android.calendar" to "Calendar",
        "com.sec.android.daemonapp" to "Weather",
        "com.samsung.android.app.notes" to "Notes",
        "com.samsung.android.app.contacts" to "Contacts",
        "com.sec.android.app.myfiles" to "Files",
        "com.sec.android.app.voicenote" to "Voice Memos",
        "com.sec.android.app.shealth" to "Health",
        "com.samsung.android.spay" to "Wallet",
        "com.samsung.android.app.reminder" to "Reminders",
    )

    fun name(packageName: String, original: String): String = names[packageName] ?: original

    /** Package → icon, including whichever apps are the default phone, SMS, camera and browser. */
    fun roles(context: Context): Map<String, IosGlyph> {
        val pm = context.packageManager
        fun pkg(intent: Intent): String? = runCatching {
            pm.resolveActivity(intent, 0)?.activityInfo?.packageName
        }.getOrNull()?.takeIf { it != "android" && !it.contains("resolver") }
        val out = HashMap(byPackage)
        pkg(Intent(Intent.ACTION_DIAL))?.let { out.putIfAbsent(it, IosGlyph.Phone) }
        runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()?.let { out.putIfAbsent(it, IosGlyph.Messages) }
        pkg(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))?.let { out.putIfAbsent(it, IosGlyph.Camera) }
        pkg(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))
            ?.takeIf { it != "com.android.chrome" }
            ?.let { out.putIfAbsent(it, IosGlyph.Browser) }
        return out
    }

    /** The full-colour icon, [size] px square (the home screen rounds the corners). */
    fun render(glyph: IosGlyph, size: Int = 144): Bitmap = draw(glyph, size, mono = false)

    /** White-only version for Clear and Light icons; details are cut out. */
    fun renderMono(glyph: IosGlyph, size: Int = 112): Bitmap = draw(glyph, size, mono = true)

    private fun draw(glyph: IosGlyph, size: Int, mono: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pen = Pen(Canvas(bitmap), size.toFloat(), mono)
        when (glyph) {
            IosGlyph.Phone -> pen.phone()
            IosGlyph.Messages -> pen.messages()
            IosGlyph.Camera -> pen.camera()
            IosGlyph.Photos -> pen.photos()
            IosGlyph.Settings -> pen.settings()
            IosGlyph.Clock -> pen.clock()
            IosGlyph.Calculator -> pen.calculator()
            IosGlyph.Browser -> pen.browser()
            IosGlyph.Music -> pen.music()
            IosGlyph.Mail -> pen.mail()
            IosGlyph.Calendar -> pen.calendar()
            IosGlyph.Maps -> pen.maps()
            IosGlyph.Weather -> pen.weather()
            IosGlyph.Notes -> pen.notes()
            IosGlyph.Contacts -> pen.contacts()
            IosGlyph.Files -> pen.files()
            IosGlyph.Store -> pen.store()
            IosGlyph.VoiceMemos -> pen.voiceMemos()
            IosGlyph.Health -> pen.health()
            IosGlyph.Wallet -> pen.wallet()
            IosGlyph.Reminders -> pen.reminders()
        }
        return bitmap
    }
}

/**
 * Draws on a 100 × 100 grid. Roles decide the white-only version: Bg is
 * left out, Main and Ink turn white, Detail is cut out of what is under it.
 */
private enum class Role { Bg, Main, Ink, Detail }

private class Pen(val canvas: Canvas, val size: Float, val mono: Boolean) {

    fun u(v: Float): Float = v * size / 100f

    private fun paint(color: Int, role: Role, stroke: Float = 0f): Paint? {
        if (mono && role == Role.Bg) return null
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (mono) {
                if (role == Role.Detail) xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) else this.color = WHITE
            } else {
                this.color = color
            }
            if (stroke > 0f) {
                style = Paint.Style.STROKE
                strokeWidth = u(stroke)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        }
    }

    fun background(top: Int, bottom: Int = top) {
        if (mono) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, size, top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, size, size, p)
    }

    fun circle(cx: Float, cy: Float, r: Float, color: Int, role: Role = Role.Main) {
        paint(color, role)?.let { canvas.drawCircle(u(cx), u(cy), u(r), it) }
    }

    fun ring(cx: Float, cy: Float, r: Float, width: Float, color: Int, role: Role = Role.Main) {
        paint(color, role, width)?.let { canvas.drawCircle(u(cx), u(cy), u(r), it) }
    }

    fun gradientCircle(cx: Float, cy: Float, r: Float, top: Int, bottom: Int) {
        val p = paint(top, Role.Main) ?: return
        if (!mono) p.shader = LinearGradient(0f, u(cy - r), 0f, u(cy + r), top, bottom, Shader.TileMode.CLAMP)
        canvas.drawCircle(u(cx), u(cy), u(r), p)
    }

    fun rect(l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int, role: Role = Role.Main) {
        paint(color, role)?.let { canvas.drawRoundRect(RectF(u(l), u(t), u(r), u(b)), u(radius), u(radius), it) }
    }

    fun oval(l: Float, t: Float, r: Float, b: Float, color: Int, role: Role = Role.Main) {
        paint(color, role)?.let { canvas.drawOval(RectF(u(l), u(t), u(r), u(b)), it) }
    }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int, role: Role = Role.Main) {
        paint(color, role, width)?.let { canvas.drawLine(u(x1), u(y1), u(x2), u(y2), it) }
    }

    fun shape(color: Int, role: Role = Role.Main, stroke: Float = 0f, build: Path.() -> Unit) {
        val p = paint(color, role, stroke) ?: return
        val path = Path().apply(build)
        val scale = android.graphics.Matrix().apply { setScale(size / 100f, size / 100f) }
        path.transform(scale)
        canvas.drawPath(path, p)
    }

    fun text(value: String, cx: Float, baseline: Float, textSize: Float, color: Int, bold: Boolean, role: Role = Role.Main) {
        val p = paint(color, role) ?: return
        p.textSize = u(textSize)
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        canvas.drawText(value, u(cx), u(baseline), p)
    }

    /** Rotates the drawing in [block] by [degrees] around the centre. */
    fun rotated(degrees: Float, block: () -> Unit) {
        canvas.save()
        canvas.rotate(degrees, size / 2f, size / 2f)
        block()
        canvas.restore()
    }

    // ---------------- The icons ----------------

    fun phone() {
        background(0xFF6BF27F.toInt(), 0xFF1DB93A.toInt())
        // The handset: a curved grip with the ear and mouth pieces at its ends.
        shape(WHITE, Role.Main, stroke = 13f) {
            moveTo(33f, 29f)
            cubicTo(27f, 47f, 45f, 69f, 68f, 72f)
        }
        circle(34f, 27f, 8.5f, WHITE)
        circle(70f, 71f, 8.5f, WHITE)
    }

    fun messages() {
        background(0xFF6BF27F.toInt(), 0xFF1DB93A.toInt())
        oval(17f, 23f, 83f, 71f, WHITE)
        shape(WHITE) {
            moveTo(28f, 60f)
            lineTo(21f, 80f)
            quadTo(36f, 75f, 44f, 67f)
            close()
        }
    }

    fun camera() {
        background(0xFFF0F0F2.toInt(), 0xFFB8B8BE.toInt())
        rect(38f, 24f, 62f, 36f, 4f, 0xFF2C2C2E.toInt())
        rect(16f, 32f, 84f, 76f, 10f, 0xFF2C2C2E.toInt())
        circle(50f, 54f, 17f, 0xFF0E0E10.toInt(), Role.Detail)
        circle(50f, 54f, 11f, 0xFF33406A.toInt())
        circle(46f, 50f, 3.2f, 0xFFA9BCEB.toInt(), Role.Detail)
        circle(74f, 40f, 3f, 0xFFF5C84C.toInt(), Role.Detail)
    }

    fun photos() {
        background(WHITE)
        val colors = intArrayOf(
            0xFFF9A23A.toInt(), 0xFFF7D446.toInt(), 0xFF9BD26A.toInt(), 0xFF3DBF9F.toInt(),
            0xFF4A8FE8.toInt(), 0xFF8D6AD8.toInt(), 0xFFD45CB4.toInt(), 0xFFEF5A5A.toInt(),
        )
        for (i in 0 until 8) {
            rotated(i * 45f) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (mono) WHITE else colors[i]
                    alpha = if (mono) 255 else 205
                }
                canvas.drawRoundRect(RectF(u(41f), u(14f), u(59f), u(48f)), u(9f), u(9f), p)
            }
        }
        if (mono) circle(50f, 50f, 5f, WHITE, Role.Detail)
    }

    fun settings() {
        background(0xFFC9C9CE.toInt(), 0xFF8A8A90.toInt())
        val gear = 0xFF48484D.toInt()
        for (i in 0 until 12) {
            rotated(i * 30f) { rect(45.5f, 13f, 54.5f, 26f, 2.5f, gear) }
        }
        circle(50f, 50f, 29f, gear)
        circle(50f, 50f, 20f, 0xFF9C9CA2.toInt(), Role.Detail)
        circle(50f, 50f, 12f, gear)
        circle(50f, 50f, 5f, 0xFFC9C9CE.toInt(), Role.Detail)
    }

    fun clock() {
        background(0xFF000000.toInt())
        circle(50f, 50f, 40f, WHITE)
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0)
            line(
                50f + 33f * sin(a).toFloat(), 50f - 33f * cos(a).toFloat(),
                50f + 37f * sin(a).toFloat(), 50f - 37f * cos(a).toFloat(),
                if (i % 3 == 0) 3f else 1.8f, 0xFF1C1C1E.toInt(), Role.Detail,
            )
        }
        hand(300.0, 19f, 5f, 0xFF000000.toInt())
        hand(60.0, 29f, 3.6f, 0xFF000000.toInt())
        hand(200.0, 33f, 1.6f, 0xFFFF9500.toInt())
        circle(50f, 50f, 3.4f, 0xFFFF9500.toInt(), Role.Detail)
    }

    private fun hand(degrees: Double, length: Float, width: Float, color: Int) {
        val a = Math.toRadians(degrees)
        line(50f, 50f, 50f + length * sin(a).toFloat(), 50f - length * cos(a).toFloat(), width, color, Role.Detail)
    }

    fun calculator() {
        background(0xFF3A3A3D.toInt(), 0xFF1C1C1E.toInt())
        val grey = 0xFF636367.toInt()
        circle(33f, 33f, 13f, grey)
        circle(67f, 33f, 13f, grey)
        circle(33f, 67f, 13f, grey)
        circle(67f, 67f, 13f, 0xFFFF9F0A.toInt())
        // + − × =
        line(27f, 33f, 39f, 33f, 3.2f, WHITE, Role.Detail)
        line(33f, 27f, 33f, 39f, 3.2f, WHITE, Role.Detail)
        line(61f, 33f, 73f, 33f, 3.2f, WHITE, Role.Detail)
        line(29f, 63f, 37f, 71f, 3.2f, WHITE, Role.Detail)
        line(37f, 63f, 29f, 71f, 3.2f, WHITE, Role.Detail)
        line(61f, 64f, 73f, 64f, 3.2f, WHITE, Role.Detail)
        line(61f, 70f, 73f, 70f, 3.2f, WHITE, Role.Detail)
    }

    fun browser() {
        background(WHITE)
        gradientCircle(50f, 50f, 39f, 0xFF2EC6FF.toInt(), 0xFF1463EE.toInt())
        for (i in 0 until 36) {
            val a = Math.toRadians(i * 10.0)
            val inner = if (i % 9 == 0) 29f else 32f
            line(
                50f + inner * sin(a).toFloat(), 50f - inner * cos(a).toFloat(),
                50f + 35f * sin(a).toFloat(), 50f - 35f * cos(a).toFloat(),
                1.1f, WHITE, Role.Detail,
            )
        }
        // The needle: red to the north-east, white to the south-west.
        shape(0xFFFF3B30.toInt(), Role.Detail) {
            moveTo(70f, 30f); lineTo(54.5f, 54.5f); lineTo(45.5f, 45.5f); close()
        }
        shape(WHITE, Role.Detail) {
            moveTo(30f, 70f); lineTo(45.5f, 45.5f); lineTo(54.5f, 54.5f); close()
        }
    }

    fun music() {
        background(0xFFFB5D76.toInt(), 0xFFF8233C.toInt())
        circle(38f, 69f, 9.5f, WHITE)
        circle(67f, 63f, 9.5f, WHITE)
        line(46.5f, 69f, 46.5f, 31f, 4.6f, WHITE)
        line(75.5f, 63f, 75.5f, 25f, 4.6f, WHITE)
        shape(WHITE) {
            moveTo(44.2f, 28f); lineTo(77.8f, 20f); lineTo(77.8f, 31f); lineTo(44.2f, 39f); close()
        }
    }

    fun mail() {
        background(0xFF2BAAFF.toInt(), 0xFF116EF4.toInt())
        rect(17f, 29f, 83f, 72f, 6f, WHITE)
        shape(0xFF2B8DFF.toInt(), Role.Detail, stroke = 3.4f) {
            moveTo(19f, 32f); lineTo(50f, 55f); lineTo(81f, 32f)
        }
    }

    fun calendar() {
        background(WHITE)
        val now = Calendar.getInstance()
        val day = SimpleDateFormat("EEEE", Locale.getDefault()).format(now.time)
        text(day, 50f, 29f, 13f, 0xFFFF3B30.toInt(), bold = false)
        text(now.get(Calendar.DAY_OF_MONTH).toString(), 50f, 77f, 46f, 0xFF000000.toInt(), bold = false)
    }

    fun maps() {
        background(0xFFF4EFE5.toInt())
        if (!mono) {
            shape(0xFFA9D78E.toInt(), Role.Bg) { moveTo(0f, 58f); lineTo(42f, 100f); lineTo(0f, 100f); close() }
            shape(0xFF92CDF6.toInt(), Role.Bg) { moveTo(58f, 0f); lineTo(100f, 0f); lineTo(100f, 40f); close() }
        }
        line(-5f, 78f, 105f, 30f, 9f, WHITE, Role.Ink)
        line(38f, -5f, 62f, 105f, 9f, WHITE, Role.Ink)
        line(10f, 74f, 50f, 56f, 4.6f, 0xFF0A84FF.toInt(), if (mono) Role.Detail else Role.Main)
        circle(62f, 40f, 11f, 0xFF0A84FF.toInt())
        circle(62f, 40f, 4.5f, WHITE, Role.Detail)
    }

    fun weather() {
        background(0xFF4DAAFF.toInt(), 0xFF1B6BDD.toInt())
        circle(37f, 39f, 15f, 0xFFFFD60A.toInt())
        if (mono) circle(60f, 62f, 22f, WHITE, Role.Detail)
        circle(53f, 62f, 12.5f, WHITE)
        circle(67f, 55f, 15f, WHITE)
        circle(79f, 64f, 10.5f, WHITE)
        rect(44f, 60f, 89f, 75f, 7.5f, WHITE)
    }

    fun notes() {
        background(WHITE)
        rect(0f, 0f, 100f, 26f, 0f, 0xFFFFD426.toInt())
        for (y in listOf(42f, 56f, 70f, 84f)) line(12f, y, 88f, y, 2f, 0xFFD1D1D6.toInt(), Role.Ink)
    }

    fun contacts() {
        background(0xFFE8E8ED.toInt(), 0xFFC4C4CA.toInt())
        circle(50f, 40f, 14f, 0xFF8E8E93.toInt())
        oval(25f, 58f, 75f, 100f, 0xFF8E8E93.toInt())
        if (!mono) {
            rect(88f, 18f, 100f, 34f, 2f, 0xFFFF9F0A.toInt(), Role.Bg)
            rect(88f, 38f, 100f, 54f, 2f, 0xFF34C759.toInt(), Role.Bg)
            rect(88f, 58f, 100f, 74f, 2f, 0xFF0A84FF.toInt(), Role.Bg)
        }
    }

    fun files() {
        background(WHITE)
        rect(18f, 27f, 50f, 42f, 5f, 0xFF1B8CFF.toInt())
        rect(17f, 33f, 83f, 75f, 7f, 0xFF1B8CFF.toInt())
        line(22f, 41f, 78f, 41f, 2f, 0xFF63B2FF.toInt(), Role.Detail)
    }

    fun store() {
        background(0xFF1EC4FD.toInt(), 0xFF1E6CF2.toInt())
        line(50f, 25f, 31f, 72f, 7.5f, WHITE)
        line(50f, 25f, 69f, 72f, 7.5f, WHITE)
        line(35f, 58f, 65f, 58f, 7.5f, WHITE)
    }

    fun voiceMemos() {
        background(0xFF000000.toInt())
        val heights = floatArrayOf(8f, 18f, 30f, 44f, 26f, 54f, 36f, 22f, 40f, 16f, 10f)
        heights.forEachIndexed { i, h ->
            val x = 20f + i * 6f
            val red = i in 4..6
            line(x, 50f - h / 2f, x, 50f + h / 2f, 3.4f, if (red) 0xFFFF3B30.toInt() else WHITE)
        }
    }

    fun health() {
        background(WHITE)
        val cx = 50f
        val cy = 50f
        val s = 30f
        shape(0xFFFF2D55.toInt()) {
            moveTo(cx, cy + s * 0.75f)
            cubicTo(cx - s * 1.4f, cy - s * 0.1f, cx - s * 0.6f, cy - s * 1.1f, cx, cy - s * 0.35f)
            cubicTo(cx + s * 0.6f, cy - s * 1.1f, cx + s * 1.4f, cy - s * 0.1f, cx, cy + s * 0.75f)
            close()
        }
    }

    fun wallet() {
        background(0xFF000000.toInt())
        val stripes = intArrayOf(0xFF0A84FF.toInt(), 0xFFFFD60A.toInt(), 0xFF30D158.toInt(), 0xFFFF9F0A.toInt())
        stripes.forEachIndexed { i, c -> rect(17f, 22f + i * 8f, 83f, 40f + i * 8f, 6f, c) }
        rect(17f, 52f, 83f, 80f, 7f, 0xFF3A3A3C.toInt(), Role.Detail)
        if (mono) rect(17f, 56f, 83f, 80f, 7f, WHITE)
    }

    fun reminders() {
        background(WHITE)
        val dots = intArrayOf(0xFF0A84FF.toInt(), 0xFFFF3B30.toInt(), 0xFFFF9F0A.toInt())
        dots.forEachIndexed { i, c ->
            val y = 30f + i * 20f
            ring(27f, y, 5.5f, 2.4f, c)
            circle(27f, y, 3f, c)
            line(40f, y, 82f, y, 2.4f, 0xFFD1D1D6.toInt(), Role.Ink)
        }
    }

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
