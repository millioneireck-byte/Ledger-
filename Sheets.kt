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


// ───────────────────────── SHEETS ─────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceConfirmSheet(repo: Repo, d: Draft, onSave: (Draft) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPal.current
    var folderId by remember { mutableStateOf(d.folderId) }
    var amount by remember { mutableStateOf(d.amount) }
    var note by remember { mutableStateOf(d.note) }
    var touched by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val secs = repo.st.autoSave
    val auto = d.mode == "VOICE" && secs > 0
    val prog = remember { Animatable(0f) }

    LaunchedEffect(touched) {
        if (auto && !touched) {
            prog.animateTo(1f, tween(secs * 1000, easing = LinearEasing))
            onSave(Draft(folderId, amount, note, d.mode, d.heard))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.card
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            T(if (d.mode == "VOICE") "Confirm entry / पुष्टि करें" else "New entry / नई एंट्री", 22, true)
            if (d.heard.isNotBlank()) T("🎙️ \"" + d.heard + "\"", 14, false, p.sub)
            Box {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(p.r)).background(p.accent.copy(alpha = 0.12f))
                        .clickable { menu = true }.padding(16.dp)
                ) { T("📁 " + repo.fname(folderId) + "  ▾", 18, true, p.accent) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    repo.folders.forEach { f ->
                        DropdownMenuItem(text = { T(f.icon + " " + f.name) }, onClick = { folderId = f.id; menu = false; touched = true })
                    }
                }
            }
            OutlinedTextField(
                value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' }; touched = true },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold),
                prefix = { Text("₹", fontSize = 32.sp, fontWeight = FontWeight.Bold) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(p.r)
            )
            OutlinedTextField(
                value = note, onValueChange = { note = it; touched = true }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Note / विवरण") }, shape = RoundedCornerShape(p.r)
            )
            if (auto && !touched) {
                LinearProgressIndicator(progress = { prog.value }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)), color = Color(0xFF00D2FF))
                T("Auto-saving in $secs sec… / अपने आप सेव होगा", 13, false, p.sub)
            }
            BigBtn("Save Now (तुरंत जोड़ें)", GREEN, Modifier.fillMaxWidth()) { onSave(Draft(folderId, amount, note, d.mode, d.heard)) }
            BigBtn("Edit / Cancel", p.sub.copy(alpha = 0.25f), Modifier.fillMaxWidth(), p.text) { onDismiss() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillSheet(onCamera: () -> Unit, onGallery: () -> Unit, onSkip: () -> Unit) {
    val p = LocalPal.current
    ModalBottomSheet(
        onDismissRequest = onSkip,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.card
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            T("Saved ✔  Attach bill? / बिल जोड़ें?", 22, true)
            BigBtn("📷 बिल का फोटो खींचें\n(Click Bill Photo - Camera)", p.accent, Modifier.fillMaxWidth()) { onCamera() }
            BigBtn("📄 WhatsApp / गैलरी से पर्ची चुनें\n(Import from WhatsApp/Gallery)", Color(0xFF0B57CF), Modifier.fillMaxWidth()) { onGallery() }
            BigBtn("छोड़ें (Skip - No Bill)", p.sub.copy(alpha = 0.25f), Modifier.fillMaxWidth(), p.text) { onSkip() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageFolderSheet(repo: Repo, initial: Folder?, onSave: (Folder) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var codes by remember { mutableStateOf(initial?.codes?.joinToString(", ") ?: "") }
    var color by remember { mutableStateOf(initial?.color ?: SWATCHES[0]) }
    var icon by remember { mutableStateOf(initial?.icon ?: FOLDER_ICONS[0]) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.card
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            T(if (initial == null) "New Folder / नया फोल्डर" else "Edit Folder / फोल्डर बदलें", 22, true)
            OutlinedTextField(name, { name = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Folder name") }, shape = RoundedCornerShape(p.r))
            OutlinedTextField(
                codes, { codes = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Voice codewords (comma separated)") },
                placeholder = { Text("dawa, medical, doctor, tablet") }, shape = RoundedCornerShape(p.r)
            )
            T("Color / रंग", 15, true, p.sub)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SWATCHES.forEach { s ->
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).background(hex(s))
                            .border(if (color == s) 4.dp else 0.dp, p.text, CircleShape).clickable { color = s }
                    )
                }
            }
            T("Icon", 15, true, p.sub)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FOLDER_ICONS.forEach { ic ->
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(if (icon == ic) p.accent.copy(alpha = 0.25f) else p.bg)
                            .border(if (icon == ic) 2.dp else 0.dp, p.accent, CircleShape).clickable { icon = ic },
                        contentAlignment = Alignment.Center
                    ) { T(ic, 24) }
                }
            }
            BigBtn("Save Folder / सेव करें", GREEN, Modifier.fillMaxWidth()) {
                val list = codes.split(",", "\n").map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
                if (name.isBlank()) toast(ctx, "Enter folder name")
                else {
                    val fallback = if (list.isEmpty()) listOf(name.trim().lowercase()) else list
                    onSave(Folder(initial?.id ?: repo.newId(), name.trim(), fallback, color, icon))
                }
            }
        }
    }
}

@Composable
fun ReceiptViewer(path: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val bmp = remember(path) { loadBmp(path, 1600) }
    var scale by remember { mutableStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (bmp != null) {
                Image(
                    bmp.asImageBitmap(), null,
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                off = if (scale == 1f) Offset.Zero else off + pan
                            }
                        }
                        .graphicsLayer(scaleX = scale, scaleY = scale, translationX = off.x, translationY = off.y),
                    contentScale = ContentScale.Fit
                )
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigBtn("Share Bill to WhatsApp", Color(0xFF25D366), Modifier.weight(1f)) { shareImage(ctx, path) }
                BigBtn("✕", Color(0xFF444444)) { onClose() }
            }
        }
    }
}
