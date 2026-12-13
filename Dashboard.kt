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


// ───────────────────────── DASHBOARD ─────────────────────────

@Composable
fun Dashboard(repo: Repo, onOpenFolder: (Long) -> Unit, onNew: () -> Unit, onEdit: (Folder) -> Unit, onDelete: (Folder) -> Unit, onSpeak: () -> Unit) {
    val p = LocalPal.current
    val now = System.currentTimeMillis()
    val month = repo.txns.filter { sameMonth(it.ts, now) }.sumOf { it.amount }
    val today = repo.txns.filter { sameDay(it.ts, now) }.sumOf { it.amount }
    val grid = repo.st.layout == "2-Column Grid"

    Column(Modifier.fillMaxSize()) {
        val shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
        Box(
            Modifier.weight(0.35f).fillMaxWidth().clip(shape)
                .background(Brush.verticalGradient(listOf(p.accent, lerp(p.accent, Color.Black, 0.4f))))
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("RUPEEL", 24, true, Color.White, Modifier.weight(1f))
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)).clickable { onNew() },
                        contentAlignment = Alignment.Center
                    ) { T("+", 28, true, Color.White) }
                }
                T("Total Monthly Spend", 15, false, Color.White.copy(alpha = 0.85f))
                T(inr(month), 42, true, Color.White)
                Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.22f)).padding(horizontal = 14.dp, vertical = 6.dp)) {
                    T("Today's Spend  " + inr(today), 15, true, Color.White)
                }
            }
        }
        Box(Modifier.weight(0.65f).fillMaxWidth()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (grid) 2 else 1),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(repo.folders, key = { it.id }) { f ->
                    val mine = repo.txns.filter { it.folderId == f.id }
                    FolderCard(f, mine.sumOf { it.amount }, mine.size, { onOpenFolder(f.id) }, { onEdit(f) }, { onDelete(f) })
                }
            }
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).shadow(10.dp, RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50)).background(p.accent).clickable { onSpeak() }
                    .padding(horizontal = 28.dp, vertical = 18.dp)
            ) { T("🎙️ बोलकर जोड़ें (Tap & Speak)", 18, true, Color.White) }
        }
    }
}

@Composable
fun FolderCard(f: Folder, total: Double, count: Int, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val p = LocalPal.current
    val c = hex(f.color)
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(p.r)).background(p.card).clickable { onClick() }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(c.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) { T(f.icon, 24) }
            Spacer(Modifier.weight(1f))
            Box {
                T("⋮", 24, true, p.sub, Modifier.clickable { menu = true }.padding(8.dp))
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { T("Edit / बदलें") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { T("Delete / हटाएं", color = RED) }, onClick = { menu = false; onDelete() })
                }
            }
        }
        T(f.name, 20, true)
        val chips = f.codes.take(4).joinToString(", ") + if (f.codes.size > 4) " +${f.codes.size - 4}" else ""
        T(chips, 13, false, p.sub, maxLines = 2)
        T(inr(total), 22, true, c)
        T("$count entries", 12, false, p.sub)
    }
}

// ───────────────────────── HISTORY ─────────────────────────

@Composable
fun HistoryPage(
    repo: Repo, folderSel: Long?, onFolderSel: (Long?) -> Unit,
    onManual: () -> Unit, onAttach: (Long) -> Unit, onView: (String) -> Unit, onEdit: (Txn) -> Unit
) {
    val p = LocalPal.current
    var q by remember { mutableStateOf("") }
    var chip by remember { mutableStateOf("All") }
    val now = System.currentTimeMillis()
    val list = repo.txns.filter { t ->
        (folderSel == null || t.folderId == folderSel) &&
            when (chip) {
                "This Month" -> sameMonth(t.ts, now)
                "With Bill Photo" -> t.receipt.isNotEmpty()
                "No Bill Attached" -> t.receipt.isEmpty()
                else -> true
            } &&
            (q.isBlank() || t.note.contains(q, true) || repo.fname(t.folderId).contains(q, true) || t.amount.toLong().toString().contains(q))
    }.sortedByDescending { it.ts }
    val groups = list.groupBy { dayLabel(it.ts) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { T("History / खाता", 28, true) }
        item {
            OutlinedTextField(
                value = q, onValueChange = { q = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { T("🔍 Search note, folder, amount", 15, false, p.sub) },
                shape = RoundedCornerShape(p.r)
            )
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "This Month", "With Bill Photo", "No Bill Attached").forEach { Pill(it, chip == it) { chip = it } }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("All folders", folderSel == null) { onFolderSel(null) }
                repo.folders.forEach { f -> Pill(f.icon + " " + f.name, folderSel == f.id) { onFolderSel(f.id) } }
            }
        }
        item { BigBtn("+ Manual Entry / हाथ से जोड़ें", p.accent, Modifier.fillMaxWidth()) { onManual() } }
        if (list.isEmpty()) item { T("No entries yet / अभी कोई एंट्री नहीं", 16, false, p.sub, Modifier.padding(24.dp)) }
        groups.forEach { (label, txs) ->
            item(key = "h_$label") { T(label, 16, true, p.sub, Modifier.padding(top = 8.dp)) }
            items(txs, key = { it.id }) { t -> TxnCard(repo, t, { onAttach(t.id) }, { onView(t.receipt) }, { onEdit(t) }) }
        }
    }
}

@Composable
fun TxnCard(repo: Repo, t: Txn, onAttach: () -> Unit, onView: () -> Unit, onEdit: () -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(p.r)).background(p.card).clickable { onEdit() }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (t.receipt.isNotEmpty()) {
            Box(Modifier.size(54.dp).clip(CircleShape).clickable { onView() }) { Receipt(t.receipt, Modifier.fillMaxSize()) }
        } else {
            Box(Modifier.size(54.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.15f)).clickable { onAttach() }, contentAlignment = Alignment.Center) {
                T("+📷", 14, true, p.accent)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            T(if (t.note.isBlank()) repo.fname(t.folderId) else t.note, 17, true, maxLines = 2)
            T(timeLabel(t.ts) + " · " + (if (t.mode == "VOICE") "Voice" else "Manual") + " · " + repo.fname(t.folderId), 13, false, p.sub, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        T(inr(t.amount), 20, true, GREEN)
    }
}

@Composable
fun TxnEditDialog(t: Txn, onSave: (Double, String) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var a by remember { mutableStateOf(if (t.amount % 1.0 == 0.0) t.amount.toLong().toString() else t.amount.toString()) }
    var n by remember { mutableStateOf(t.note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { T("Edit entry / बदलें", 20, true) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(a, { a = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Amount ₹") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(n, { n = it }, label = { Text("Note") })
                TextButton(onClick = onDelete) { T("🗑 Delete entry / हटाएं", 16, true, RED) }
            }
        },
        confirmButton = { TextButton(onClick = { a.toDoubleOrNull()?.let { onSave(it, n) } }) { T("Save", 16, true, LocalPal.current.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { T("Cancel") } }
    )
}
