package com.rupeel.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognizerIntent
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale


// ───────────────────────── HELPERS ─────────────────────────

fun inr(v: Double): String {
    val n = Math.round(v)
    val neg = n < 0
    var s = Math.abs(n).toString()
    if (s.length > 3) {
        val last = s.takeLast(3)
        var rest = s.dropLast(3)
        val sb = StringBuilder()
        while (rest.length > 2) { sb.insert(0, "," + rest.takeLast(2)); rest = rest.dropLast(2) }
        s = rest + sb.toString() + "," + last
    }
    return (if (neg) "-" else "") + "₹" + s
}

fun hex(s: String): Color = try { Color(android.graphics.Color.parseColor(s)) } catch (e: Exception) { Color(0xFFD93025) }
fun toast(ctx: Context, s: String) { Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show() }

fun vibrate(ctx: Context, ms: Long) {
    try {
        val v: Vibrator = if (Build.VERSION.SDK_INT >= 31)
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (e: Exception) { }
}

fun cal(ts: Long): Calendar = Calendar.getInstance().apply { timeInMillis = ts }
fun sameDay(a: Long, b: Long): Boolean { val x = cal(a); val y = cal(b); return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR) }
fun sameMonth(a: Long, b: Long): Boolean { val x = cal(a); val y = cal(b); return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.MONTH) == y.get(Calendar.MONTH) }

fun dayLabel(ts: Long): String {
    val now = System.currentTimeMillis()
    if (sameDay(ts, now)) return "Today"
    if (sameDay(ts, now - 24L * 3600 * 1000)) return "Yesterday"
    return SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH).format(Date(ts))
}

fun timeLabel(ts: Long): String = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(ts))

val FILLERS = setOf("rupay", "rupaye", "rupee", "rupees", "rs", "rs.", "रुपये", "रुपए", "रुपया", "रुपय", "ka", "ki", "ke", "ko", "का", "की", "के", "को")

fun parseVoice(raw: String, folders: List<Folder>): Draft {
    val digitsFixed = raw.map { c -> if (c in '०'..'९') ('0' + (c - '०')) else c }.joinToString("")
    val text = digitsFixed.replace(Regex("(?<=\\d),(?=\\d)"), "")
    val low = text.lowercase()
    var hit: Folder? = null
    var hitCode = ""
    for (f in folders) for (c in f.codes) {
        if (c.isNotBlank() && low.contains(c) && c.length > hitCode.length) { hit = f; hitCode = c }
    }
    val amount = Regex("\\d+(\\.\\d+)?").find(text)?.value ?: ""
    val num = Regex("[\\d.₹]+")
    val note = text.split(Regex("\\s+")).filter { tok ->
        val l = tok.lowercase().trim(',', '.', '।')
        l.isNotBlank() && l !in FILLERS && !num.matches(l) && l != hitCode
    }.joinToString(" ")
    val folderId = (hit ?: folders.first()).id
    return Draft(folderId, amount, note, "VOICE", raw)
}

fun loadBmp(path: String, target: Int): Bitmap? = try {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, o)
    var s = 1
    while (o.outWidth / (s * 2) >= target) s *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
} catch (e: Exception) { null }

fun saveReceipt(ctx: Context, repo: Repo, uri: Uri): String? = try {
    val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var s = 1
    while (o.outWidth / (s * 2) >= 1600) s *= 2
    var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })!!
    val deg = when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
        6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f
    }
    if (deg != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
    val f = File(repo.recDir, "r_${System.currentTimeMillis()}.jpg")
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    f.absolutePath
} catch (e: Exception) { null }

fun shareImage(ctx: Context, path: String) {
    try {
        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", File(path))
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"; putExtra(Intent.EXTRA_STREAM, u); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try { ctx.startActivity(Intent(i).setPackage("com.whatsapp")) }
        catch (e: Exception) { ctx.startActivity(Intent.createChooser(i, "Share bill")) }
    } catch (e: Exception) { toast(ctx, "Cannot share") }
}

fun shareCsv(ctx: Context, repo: Repo) {
    try {
        val now = System.currentTimeMillis()
        val sb = StringBuilder("\uFEFFDate,Time,Folder,Amount (INR),Note,Mode,Bill Photo\n")
        val df = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH)
        repo.txns.filter { sameMonth(it.ts, now) }.sortedBy { it.ts }.forEach { t ->
            fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
            sb.append(df.format(Date(t.ts))).append(',').append(timeLabel(t.ts)).append(',').append(q(repo.fname(t.folderId)))
                .append(',').append(t.amount.toString()).append(',').append(q(t.note)).append(',').append(t.mode)
                .append(',').append(if (t.receipt.isNotEmpty()) "Yes" else "No").append('\n')
        }
        val f = File(ctx.cacheDir, "RUPEEL_ledger.csv")
        f.writeText(sb.toString())
        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"; putExtra(Intent.EXTRA_STREAM, u); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Share ledger"))
    } catch (e: Exception) { toast(ctx, "Export failed") }
}

// ───────────────────────── THEME ─────────────────────────

data class Pal(val bg: Color, val card: Color, val text: Color, val sub: Color, val accent: Color, val r: Dp, val dark: Boolean)

val LocalPal = compositionLocalOf { Pal(Color.White, Color.White, Color.Black, Color.Gray, Color.Red, 28.dp, false) }

fun palette(p: Prefs): Pal {
    val a = hex(p.accent)
    val r = p.radius.dp
    return when (p.theme) {
        "Dark" -> Pal(Color(0xFF121212), Color(0xFF1E1E1E), Color(0xFFF2F2F2), Color(0xFFA0A0A0), a, r, true)
        "AMOLED" -> Pal(Color(0xFF000000), Color(0xFF141414), Color(0xFFF2F2F2), Color(0xFF9A9A9A), a, r, true)
        else -> Pal(Color(0xFFF4F6FA), Color(0xFFFFFFFF), Color(0xFF1B1B1F), Color(0xFF5F6368), a, r, false)
    }
}

val GREEN = Color(0xFF1E8E3E)
val RED = Color(0xFFD93025)
val FOLDER_ICONS = listOf("🏠", "🏪", "💊", "👤", "🛒", "🚗", "⚡", "📚", "🎉", "💰", "🍽️", "✈️")
val SWATCHES = listOf("#D93025", "#0B57CF", "#00D2FF", "#1E8E3E", "#6A1B9A", "#F57C00", "#455A64", "#C2185B")

@Composable
fun T(s: String, size: Int = 16, bold: Boolean = false, color: Color = LocalPal.current.text, modifier: Modifier = Modifier, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE) {
    Text(s, modifier = modifier, color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = align, maxLines = maxLines)
}

@Composable
fun BigBtn(label: String, color: Color, modifier: Modifier = Modifier, textColor: Color = Color.White, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(LocalPal.current.r)).background(color).clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) { T(label, 18, true, textColor, align = TextAlign.Center) }
}

@Composable
fun Pill(label: String, sel: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape).background(if (sel) p.accent else p.card)
            .border(1.dp, if (sel) p.accent else p.sub.copy(alpha = 0.4f), shape)
            .clickable { onClick() }.padding(horizontal = 16.dp, vertical = 10.dp)
    ) { T(label, 15, sel, if (sel) Color.White else p.text) }
}

@Composable
fun Receipt(path: String, modifier: Modifier) {
    val bmp = remember(path) { loadBmp(path, 160) }
    if (bmp != null) Image(bmp.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop)
}
