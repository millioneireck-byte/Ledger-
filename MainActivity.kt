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


// ───────────────────────── ACTIVITY ─────────────────────────

class MainActivity : ComponentActivity() {
    private var quick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = Repo(applicationContext)
        if (savedInstanceState == null && (isQuick(intent) || repo.st.micOnLaunch)) quick = 1
        setContent { App(repo, quick) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (isQuick(intent)) quick++
    }

    private fun isQuick(i: Intent?) = i?.action == "com.rupeel.QUICK"
}

// ───────────────────────── APP ROOT ─────────────────────────

@Composable
fun App(repo: Repo, quick: Int) {
    val ctx = LocalContext.current
    val st = repo.st
    val pal = palette(st)
    val base = LocalDensity.current

    var tab by remember { mutableStateOf(0) }
    var ledgerFolder by remember { mutableStateOf<Long?>(null) }
    var draft by remember { mutableStateOf<Draft?>(null) }
    var billFor by remember { mutableStateOf<Long?>(null) }
    var attachId by remember { mutableStateOf<Long?>(null) }
    var camFile by remember { mutableStateOf<File?>(null) }
    var manageOpen by remember { mutableStateOf(false) }
    var manageFolder by remember { mutableStateOf<Folder?>(null) }
    var viewer by remember { mutableStateOf<String?>(null) }
    var editTxn by remember { mutableStateOf<Txn?>(null) }
    var delFolder by remember { mutableStateOf<Folder?>(null) }

    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val t = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (t != null) draft = parseVoice(t, repo.folders)
        }
    }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val id = attachId
        val f = camFile
        if (ok && id != null && f != null) {
            val p = saveReceipt(ctx, repo, Uri.fromFile(f))
            if (p != null) { repo.setReceipt(id, p); toast(ctx, "Bill saved ✔") } else toast(ctx, "Could not save photo")
        }
        f?.delete()
        attachId = null
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = attachId
        if (uri != null && id != null) {
            val p = saveReceipt(ctx, repo, uri)
            if (p != null) { repo.setReceipt(id, p); toast(ctx, "Bill saved ✔") } else toast(ctx, "Could not save image")
        }
        attachId = null
    }

    fun startVoice() {
        vibrate(ctx, 80)
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "बोलिए: जैसे \"घर 500 दूध\"")
        }
        try { speech.launch(i) } catch (e: Exception) { toast(ctx, "Voice input not available on this phone") }
    }

    fun startCamera() {
        attachId = billFor; billFor = null
        try {
            val f = File(ctx.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
            camFile = f
            cam.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f))
        } catch (e: Exception) { toast(ctx, "Camera not available") }
    }

    fun startPicker() {
        attachId = billFor; billFor = null
        try { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        catch (e: Exception) { toast(ctx, "Gallery not available") }
    }

    LaunchedEffect(quick) { if (quick > 0) startVoice() }

    val scheme = if (pal.dark) darkColorScheme(
        primary = pal.accent, onPrimary = Color.White, background = pal.bg, surface = pal.card,
        onSurface = pal.text, onBackground = pal.text, surfaceVariant = pal.card, onSurfaceVariant = pal.sub,
        outline = pal.sub, surfaceContainer = pal.card, surfaceContainerLow = pal.card, surfaceContainerHigh = pal.card
    ) else lightColorScheme(
        primary = pal.accent, onPrimary = Color.White, background = pal.bg, surface = pal.card,
        onSurface = pal.text, onBackground = pal.text, surfaceVariant = pal.card, onSurfaceVariant = pal.sub,
        outline = pal.sub, surfaceContainer = pal.card, surfaceContainerLow = pal.card, surfaceContainerHigh = pal.card
    )

    CompositionLocalProvider(
        LocalPal provides pal,
        LocalDensity provides Density(base.density, base.fontScale * st.font)
    ) {
        MaterialTheme(colorScheme = scheme) {
            Surface(color = pal.bg, modifier = Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) {
                            when (tab) {
                                0 -> Dashboard(
                                    repo,
                                    onOpenFolder = { ledgerFolder = it; tab = 1 },
                                    onNew = { manageFolder = null; manageOpen = true },
                                    onEdit = { manageFolder = it; manageOpen = true },
                                    onDelete = { delFolder = it },
                                    onSpeak = { startVoice() }
                                )
                                1 -> HistoryPage(
                                    repo, ledgerFolder, { ledgerFolder = it },
                                    onManual = { draft = Draft(ledgerFolder ?: repo.folders.first().id, "", "", "MANUAL", "") },
                                    onAttach = { billFor = it },
                                    onView = { viewer = it },
                                    onEdit = { editTxn = it }
                                )
                                else -> SettingsPage(
                                    repo,
                                    onNew = { manageFolder = null; manageOpen = true },
                                    onEdit = { manageFolder = it; manageOpen = true },
                                    onDelete = { delFolder = it }
                                )
                            }
                        }
                        NavBar(tab) { tab = it }
                    }

                    val d = draft
                    if (d != null) {
                        VoiceConfirmSheet(repo, d,
                            onSave = { dd ->
                                val amt = dd.amount.toDoubleOrNull()
                                draft = null
                                if (amt == null || amt <= 0) toast(ctx, "Amount missing / रकम नहीं मिली")
                                else {
                                    val t = Txn(repo.newId(), dd.folderId, amt, dd.note.trim(), System.currentTimeMillis(), "", dd.mode)
                                    repo.addTxn(t)
                                    toast(ctx, "Saved ${inr(amt)} ✔")
                                    if (repo.st.autoBill) billFor = t.id
                                }
                            },
                            onDismiss = { draft = null })
                    }

                    if (billFor != null) {
                        BillSheet(onCamera = { startCamera() }, onGallery = { startPicker() }, onSkip = { billFor = null })
                    }

                    if (manageOpen) {
                        ManageFolderSheet(repo, manageFolder,
                            onSave = { repo.upsertFolder(it); manageOpen = false },
                            onDismiss = { manageOpen = false })
                    }

                    val v = viewer
                    if (v != null) ReceiptViewer(v) { viewer = null }

                    val et = editTxn
                    if (et != null) {
                        TxnEditDialog(et,
                            onSave = { a, n -> repo.updateTxn(et.copy(amount = a, note = n.trim())); editTxn = null },
                            onDelete = { repo.deleteTxn(et.id); editTxn = null },
                            onDismiss = { editTxn = null })
                    }

                    val df = delFolder
                    if (df != null) {
                        AlertDialog(
                            onDismissRequest = { delFolder = null },
                            title = { T("Delete folder?", 20, true) },
                            text = { T(if (repo.folders.size <= 1) "Last folder cannot be deleted." else "\"${df.name}\" और इसकी सभी एंट्री हट जाएँगी / and all its entries will be deleted.") },
                            confirmButton = { TextButton(onClick = { repo.deleteFolder(df.id); if (ledgerFolder == df.id) ledgerFolder = null; delFolder = null }) { T("Delete", 16, true, RED) } },
                            dismissButton = { TextButton(onClick = { delFolder = null }) { T("Cancel") } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NavBar(tab: Int, onTab: (Int) -> Unit) {
    val p = LocalPal.current
    val items = listOf("🏠 Folders", "🧾 History", "⚙️ Settings")
    val shape = RoundedCornerShape(40.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).shadow(8.dp, shape).clip(shape).background(p.card).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        items.forEachIndexed { i, s ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(30.dp)).background(if (tab == i) p.accent else Color.Transparent)
                    .clickable { onTab(i) }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) { T(s, 14, true, if (tab == i) Color.White else p.text) }
        }
    }
}
