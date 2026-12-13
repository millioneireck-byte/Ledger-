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


// ───────────────────────── DATA ─────────────────────────

data class Folder(val id: Long, val name: String, val codes: List<String>, val color: String, val icon: String)
data class Txn(val id: Long, val folderId: Long, val amount: Double, val note: String, val ts: Long, val receipt: String, val mode: String)
data class Prefs(
    val theme: String = "Light",
    val accent: String = "#D93025",
    val font: Float = 1.15f,
    val radius: Float = 28f,
    val layout: String = "2-Column Grid",
    val autoSave: Int = 3,
    val autoBill: Boolean = true,
    val micOnLaunch: Boolean = false
)
data class Draft(val folderId: Long, val amount: String, val note: String, val mode: String, val heard: String)

class Repo(val ctx: Context) {
    val folders = mutableStateListOf<Folder>()
    val txns = mutableStateListOf<Txn>()
    var st by mutableStateOf(Prefs())
    private val file: File get() = File(ctx.filesDir, "rupeel_data.json")
    val recDir: File get() = File(ctx.filesDir, "receipts").also { it.mkdirs() }
    private var idc = 0L

    init {
        if (file.exists()) {
            try { applyJson(JSONObject(file.readText())) } catch (e: Exception) { defaults() }
        } else defaults()
    }

    fun newId(): Long { idc++; return System.currentTimeMillis() * 100 + (idc % 100) }

    fun defaults() {
        folders.clear(); txns.clear()
        folders.add(Folder(newId(), "Home", listOf("home", "ghar", "kirana", "ration", "doodh", "sabji", "घर", "किराना", "राशन", "दूध", "सब्जी"), "#D93025", "🏠"))
        folders.add(Folder(newId(), "Shop", listOf("shop", "dukaan", "store", "cement", "mal", "business", "दुकान", "माल", "सीमेंट"), "#0B57CF", "🏪"))
        folders.add(Folder(newId(), "Medical", listOf("medical", "dawa", "doctor", "tablet", "hospital", "दवा", "डॉक्टर", "अस्पताल"), "#1E8E3E", "💊"))
        folders.add(Folder(newId(), "Personal", listOf("personal", "apna", "kharcha", "अपना", "खर्चा"), "#F57C00", "👤"))
        save()
    }

    fun fname(id: Long): String = folders.firstOrNull { it.id == id }?.name ?: "—"

    fun toJson(embed: Boolean): JSONObject {
        val o = JSONObject()
        val fa = JSONArray()
        folders.forEach { f ->
            fa.put(JSONObject().put("id", f.id).put("name", f.name).put("codes", JSONArray(f.codes)).put("color", f.color).put("icon", f.icon))
        }
        val ta = JSONArray()
        txns.forEach { t ->
            val j = JSONObject().put("id", t.id).put("folderId", t.folderId).put("amount", t.amount)
                .put("note", t.note).put("ts", t.ts).put("receipt", t.receipt).put("mode", t.mode)
            if (embed && t.receipt.isNotEmpty()) {
                val f = File(t.receipt)
                if (f.exists()) j.put("img", Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))
            }
            ta.put(j)
        }
        o.put("folders", fa); o.put("txns", ta)
        o.put("prefs", JSONObject().put("theme", st.theme).put("accent", st.accent).put("font", st.font.toDouble())
            .put("radius", st.radius.toDouble()).put("layout", st.layout).put("autoSave", st.autoSave)
            .put("autoBill", st.autoBill).put("micOnLaunch", st.micOnLaunch))
        return o
    }

    fun applyJson(o: JSONObject) {
        val nf = mutableListOf<Folder>()
        val fa = o.getJSONArray("folders")
        for (i in 0 until fa.length()) {
            val j = fa.getJSONObject(i)
            val ca = j.getJSONArray("codes")
            nf.add(Folder(j.getLong("id"), j.getString("name"), (0 until ca.length()).map { ca.getString(it) },
                j.optString("color", "#D93025"), j.optString("icon", "📁")))
        }
        val nt = mutableListOf<Txn>()
        val ta = o.getJSONArray("txns")
        for (i in 0 until ta.length()) {
            val j = ta.getJSONObject(i)
            var path = j.optString("receipt", "")
            val img = j.optString("img", "")
            if (img.isNotEmpty()) {
                val f = File(recDir, "r_${j.getLong("id")}.jpg")
                f.writeBytes(Base64.decode(img, Base64.NO_WRAP))
                path = f.absolutePath
            } else if (path.isNotEmpty() && !File(path).exists()) path = ""
            nt.add(Txn(j.getLong("id"), j.getLong("folderId"), j.getDouble("amount"), j.optString("note", ""),
                j.getLong("ts"), path, j.optString("mode", "MANUAL")))
        }
        val p = o.optJSONObject("prefs")
        if (p != null) {
            st = Prefs(p.optString("theme", "Light"), p.optString("accent", "#D93025"), p.optDouble("font", 1.15).toFloat(),
                p.optDouble("radius", 28.0).toFloat(), p.optString("layout", "2-Column Grid"), p.optInt("autoSave", 3),
                p.optBoolean("autoBill", true), p.optBoolean("micOnLaunch", false))
        }
        folders.clear(); folders.addAll(nf)
        txns.clear(); txns.addAll(nt)
        if (folders.isEmpty()) defaults() else save()
    }

    fun save() {
        try { file.writeText(toJson(false).toString()) } catch (e: Exception) { }
    }

    fun setPrefs(p: Prefs) { st = p; save() }
    fun addTxn(t: Txn) { txns.add(t); save() }
    fun updateTxn(t: Txn) { val i = txns.indexOfFirst { it.id == t.id }; if (i >= 0) { txns[i] = t; save() } }
    fun deleteTxn(id: Long) {
        txns.firstOrNull { it.id == id }?.let { if (it.receipt.isNotEmpty()) File(it.receipt).delete() }
        txns.removeAll { it.id == id }; save()
    }
    fun setReceipt(id: Long, path: String) {
        txns.firstOrNull { it.id == id }?.let { updateTxn(it.copy(receipt = path)) }
    }
    fun upsertFolder(f: Folder) {
        val i = folders.indexOfFirst { it.id == f.id }
        if (i >= 0) folders[i] = f else folders.add(f)
        save()
    }
    fun deleteFolder(id: Long) {
        if (folders.size <= 1) return
        txns.filter { it.folderId == id }.forEach { if (it.receipt.isNotEmpty()) File(it.receipt).delete() }
        txns.removeAll { it.folderId == id }
        folders.removeAll { it.id == id }
        save()
    }
}
