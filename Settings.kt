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


// ───────────────────────── SETTINGS ─────────────────────────

@Composable
fun Sec(title: String, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(p.r)).background(p.card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        T(title, 18, true, p.accent)
        content()
    }
}

@Composable
fun SettingsPage(repo: Repo, onNew: () -> Unit, onEdit: (Folder) -> Unit, onDelete: (Folder) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val st = repo.st

    val exp = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        if (u != null) {
            try {
                ctx.contentResolver.openOutputStream(u)?.use { it.write(repo.toJson(true).toString().toByteArray()) }
                toast(ctx, "Backup saved ✔")
            } catch (e: Exception) { toast(ctx, "Backup failed") }
        }
    }
    val imp = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            try {
                val s = ctx.contentResolver.openInputStream(u)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                repo.applyJson(JSONObject(s))
                toast(ctx, "Backup restored ✔")
            } catch (e: Exception) { toast(ctx, "Invalid backup file") }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        T("Settings / सेटिंग्स", 28, true)

        Sec("A. Folders & Voice Codewords") {
            repo.folders.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(f.icon, 24)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        T(f.name, 17, true)
                        T(f.codes.joinToString(", "), 13, false, p.sub, maxLines = 3)
                    }
                    T("✏️", 22, modifier = Modifier.clickable { onEdit(f) }.padding(10.dp))
                    T("🗑", 22, modifier = Modifier.clickable { onDelete(f) }.padding(10.dp))
                }
            }
            BigBtn("+ Add Folder / नया फोल्डर", p.accent, Modifier.fillMaxWidth()) { onNew() }
        }

        Sec("B. Theme Studio") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Light", "Dark", "AMOLED").forEach { m -> Pill(m, st.theme == m) { repo.setPrefs(st.copy(theme = m)) } }
            }
            T("Accent color / रंग", 15, true, p.sub)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SWATCHES.forEach { s ->
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).background(hex(s))
                            .border(if (st.accent == s) 4.dp else 0.dp, p.text, CircleShape).clickable { repo.setPrefs(st.copy(accent = s)) }
                    )
                }
            }
            T("Font size / अक्षर का आकार: ${"%.2f".format(st.font)}x", 15, true, p.sub)
            Slider(value = st.font, onValueChange = { repo.setPrefs(st.copy(font = it)) }, valueRange = 0.9f..1.6f)
            T("Card corner radius: ${st.radius.toInt()}", 15, true, p.sub)
            Slider(value = st.radius, onValueChange = { repo.setPrefs(st.copy(radius = it)) }, valueRange = 16f..36f)
            T("Folder layout", 15, true, p.sub)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("2-Column Grid", "Large Vertical Cards").forEach { m -> Pill(m, st.layout == m) { repo.setPrefs(st.copy(layout = m)) } }
            }
        }

        Sec("C. Voice & Popup Controls") {
            T("Auto-save countdown", 15, true, p.sub)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2 to "2s", 3 to "3s", 5 to "5s", 0 to "Manual").forEach { (v, l) -> Pill(l, st.autoSave == v) { repo.setPrefs(st.copy(autoSave = v)) } }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Auto-open Bill popup after saving", 16, false, modifier = Modifier.weight(1f))
                Switch(checked = st.autoBill, onCheckedChange = { repo.setPrefs(st.copy(autoBill = it)) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("Start listening as soon as app opens", 16)
                    T("Use with Samsung Side key double-press → Open app → RUPEEL", 12, false, p.sub)
                }
                Switch(checked = st.micOnLaunch, onCheckedChange = { repo.setPrefs(st.copy(micOnLaunch = it)) })
            }
        }

        Sec("D. Offline Backup & Export") {
            val stamp = SimpleDateFormat("yyyyMMdd", Locale.ENGLISH).format(Date())
            BigBtn("Export Full Offline Backup (JSON)", Color(0xFF0B57CF), Modifier.fillMaxWidth()) { exp.launch("RUPEEL_backup_$stamp.json") }
            BigBtn("Restore Backup", p.sub.copy(alpha = 0.25f), Modifier.fillMaxWidth(), p.text) { imp.launch(arrayOf("*/*")) }
            BigBtn("Export Monthly Ledger CSV / Share to WhatsApp", GREEN, Modifier.fillMaxWidth()) { shareCsv(ctx, repo) }
        }
        Spacer(Modifier.height(8.dp))
    }
}
