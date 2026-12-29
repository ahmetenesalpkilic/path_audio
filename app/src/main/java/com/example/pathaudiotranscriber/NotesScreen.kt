package com.example.pathaudiotranscriber

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Not sistemi: alt gezinme çubuğundaki "Notlar" sekmesinde yaşar.
 * - Klasör sistemi: notlar klasörlere ayrılabilir (örn. MEME), klasör
 *   çipine uzun basınca silinir (notları Genel'e taşınır).
 * - Markdown desteği: # başlık, ## alt başlık, **kalın**, - liste.
 *   Nota dokununca biçimlendirilmiş görünüm açılır, "Düzenle" ile değiştirilir.
 * - Resim: eklenebilir, resme uzun basınca tam ekran açılır.
 * SharedPreferences'ta JSON olarak saklanır.
 */
data class AppNote(
    val id: String,
    val date: Long,
    val title: String,
    val text: String,
    val imagePaths: List<String>,
    val folder: String = "",   // "" = Genel
    val pinned: Boolean = false // sabitlenen not klasöründe en üstte görünür
)

fun loadAppNotes(ctx: Context): List<AppNote> {
    return try {
        val raw = ctx.getSharedPreferences("AppNotes", Context.MODE_PRIVATE).getString("notes_json", "[]") ?: "[]"
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            
            // Migration and multi-image support
            val paths = mutableListOf<String>()
            if (o.has("imagePaths")) {
                val pArr = o.getJSONArray("imagePaths")
                for (j in 0 until pArr.length()) paths.add(pArr.getString(j))
            } else if (o.has("imagePath") && !o.isNull("imagePath")) {
                paths.add(o.getString("imagePath"))
            }

            AppNote(
                id = o.getString("id"),
                date = o.getLong("date"),
                title = o.optString("title", ""),
                text = o.optString("text", ""),
                imagePaths = paths,
                folder = o.optString("folder", ""),
                pinned = o.optBoolean("pinned", false)
            )
        }
    } catch (e: Exception) { emptyList() }
}

fun saveAppNotes(ctx: Context, notes: List<AppNote>) {
    try {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id); put("date", n.date); put("title", n.title); put("text", n.text)
                put("folder", n.folder); put("pinned", n.pinned)
                val pArr = JSONArray()
                n.imagePaths.forEach { pArr.put(it) }
                put("imagePaths", pArr)
            })
        }
        ctx.getSharedPreferences("AppNotes", Context.MODE_PRIVATE).edit().putString("notes_json", arr.toString()).apply()
    } catch (e: Exception) { /* yoksay */ }
}

fun loadNoteFolders(ctx: Context): List<String> {
    return try {
        val raw = ctx.getSharedPreferences("AppNotes", Context.MODE_PRIVATE).getString("folders_json", "[]") ?: "[]"
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.getString(it) }
    } catch (e: Exception) { emptyList() }
}

fun saveNoteFolders(ctx: Context, folders: List<String>) {
    try {
        val arr = JSONArray(); folders.forEach { arr.put(it) }
        ctx.getSharedPreferences("AppNotes", Context.MODE_PRIVATE).edit().putString("folders_json", arr.toString()).apply()
    } catch (e: Exception) { /* yoksay */ }
}

/** AI cevabını/özetini tek dokunuşla not olarak kaydeder (klasörü yoksa oluşturur). */
fun quickAddNote(ctx: Context, title: String, text: String, folder: String) {
    val now = System.currentTimeMillis()
    val notes = loadAppNotes(ctx)
    saveAppNotes(ctx, notes + AppNote(now.toString(), now, title, text, emptyList(), folder))
    if (folder.isNotBlank()) {
        val folders = loadNoteFolders(ctx)
        if (folder !in folders) saveNoteFolders(ctx, folders + folder)
    }
}

/** Büyük resimleri belleği şişirmeden ölçekli yükler */
fun loadBitmapScaled(path: String, maxDim: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (e: Exception) { null }
}

/** Not-AI sohbetindeki tek mesaj */
data class NoteChatMsg(val fromUser: Boolean, val text: String)

/**
 * Not hakkında Gemini ile sohbet: not metni + (varsa) resim modele gönderilir.
 * Resimli notlarda "resmi analiz et" gibi sorular doğrudan yanıtlanır.
 */
suspend fun chatAboutNote(
    modelName: String, key: String, note: AppNote,
    history: List<NoteChatMsg>, question: String
): String {
    val model = GenerativeModel(modelName, key)
    val sb = StringBuilder()
    sb.append("""
        KİMLİK: Sen patoloji alanında bilgili, yardımcı bir asistansın. Kullanıcının NOTU hakkında Türkçe sohbet ediyorsun.
        
        ÇOK ÖNEMLİ - CEVAP KURALLARI:
        - ASLA selamlama veya nezaket girişi yazma: "Merhaba", "Tabii ki", "Elbette", "Harika bir soru", "Anladım" gibi kalıplar YASAK.
        - ASLA cevaba "Bu not...", "Not içeriği...", "Verilen metne göre..." gibi meta-girişlerle BAŞLAMA.
        - Cevaba DOĞRUDAN asıl konuyla (patolojik bulgu/tanı/kavram, başlık veya madde) başla ve içerikle bitir.
        - ASLA sonda "Başka bir yardım?", "Umarım faydalı olmuştur" gibi kapanış cümlesi ekleme.
        - Yanıtta Markdown kullanabilirsin (# başlık, **kalın**, - liste). Kısa, net ve Türkçe yanıtla.

    """.trimIndent())
    if (note.title.isNotBlank()) sb.append("NOT BAŞLIĞI: ${note.title}\n")
    if (note.text.isNotBlank()) sb.append("NOT METNİ:\n${note.text}\n")
    else sb.append("Not metni boş; sorulara ekli resme göre yanıt ver.\n")
    if (note.imagePaths.isNotEmpty()) sb.append("Nota ekli ${note.imagePaths.size} RESİM var ve mesaja eklendi; resimle ilgili sorularda resimleri dikkatle analiz et.\n")
    if (history.isNotEmpty()) {
        sb.append("\nÖNCEKİ SOHBET:\n")
        history.takeLast(10).forEach { m -> sb.append(if (m.fromUser) "Kullanıcı: " else "Asistan: ").append(m.text).append("\n") }
    }
    sb.append("\nKULLANICININ YENİ MESAJI: $question\n")
    val prompt = sb.toString()
    
    val imgBlobs = note.imagePaths.mapNotNull { p ->
        loadBitmapScaled(p, 1024)?.let { bmp ->
            val bos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, bos)
            bos.toByteArray()
        }
    }

    var attempt = 0
    while (true) {
        try {
            val content = content {
                imgBlobs.forEach { blob("image/jpeg", it) }
                text(prompt)
            }
            val resp = model.generateContent(content)
            return resp.text ?: ""
        } catch (e: Exception) {
            attempt++
            if (attempt >= 3) throw e
            delay(if (attempt == 1) 4_000L else 25_000L)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotesScreen(dateFormat: String, geminiApiKey: String = "", geminiModel: String = "gemini-3.1-flash-lite") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var notes by remember { mutableStateOf(loadAppNotes(context)) }
    var folders by remember { mutableStateOf(loadNoteFolders(context)) }
    val formatter = remember(dateFormat) { java.text.SimpleDateFormat(dateFormat, java.util.Locale.getDefault()) }

    // Sekmeye her dönüşte diskten tazele (AI'dan "Nota Ekle" ile eklenenler görünsün)
    LaunchedEffect(Unit) { notes = loadAppNotes(context); folders = loadNoteFolders(context) }

    // null = Tümü, "" = Genel, diğerleri klasör adı
    var selectedFolder by remember { mutableStateOf<String?>(null) }

    var editorOpen by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var draftTitle by remember { mutableStateOf("") }
    var draftText by remember { mutableStateOf(TextFieldValue("")) }
    var draftImages by remember { mutableStateOf<List<String>>(emptyList()) }
    var draftFolder by remember { mutableStateOf("") }
    var fullscreenImagePath by remember { mutableStateOf<String?>(null) }
    var deleteCandidate by remember { mutableStateOf<AppNote?>(null) }
    var viewingNoteId by remember { mutableStateOf<String?>(null) }
    var newFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var folderDeleteCandidate by remember { mutableStateOf<String?>(null) }
    // Klasöre taşıma: eylem menüsünden ya da detaydaki "Taşı" ile açılır
    var movingNoteId by remember { mutableStateOf<String?>(null) }
    var moveNewFolder by remember { mutableStateOf("") }
    // Arama, eylem menüsü, paylaş/dışa aktar, AI sohbet
    var noteSearch by remember { mutableStateOf("") }
    var actionNoteId by remember { mutableStateOf<String?>(null) }
    var shareNoteId by remember { mutableStateOf<String?>(null) }
    var exportNoteId by remember { mutableStateOf<String?>(null) }
    var bulkExportDialog by remember { mutableStateOf(false) }
    var aiNoteId by remember { mutableStateOf<String?>(null) }
    val aiMessages = remember { mutableStateListOf<NoteChatMsg>() }
    var aiInput by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var replaceCandidate by remember { mutableStateOf<String?>(null) }

    fun openAiChat(noteId: String) {
        if (geminiApiKey.isBlank()) {
            Toast.makeText(context, "Ayarlar'dan Gemini API Key girin.", Toast.LENGTH_LONG).show()
            return
        }
        aiMessages.clear(); aiInput = ""; aiNoteId = noteId
    }

    // ==== Geri al / yinele yığınları (başlık, metin, resim listesi birlikte) ====
    val undoStack = remember { mutableStateListOf<Triple<String, String, List<String>>>() }
    val redoStack = remember { mutableStateListOf<Triple<String, String, List<String>>>() }
    fun recordUndo() {
        undoStack.add(Triple(draftTitle, draftText.text, draftImages.toList()))
        if (undoStack.size > 80) undoStack.removeAt(0)
        redoStack.clear()
    }
    fun doUndo() {
        if (undoStack.isEmpty()) return
        redoStack.add(Triple(draftTitle, draftText.text, draftImages.toList()))
        val s = undoStack.removeAt(undoStack.lastIndex)
        draftTitle = s.first
        draftText = TextFieldValue(s.second, TextRange(s.second.length))
        draftImages = s.third
    }
    fun doRedo() {
        if (redoStack.isEmpty()) return
        undoStack.add(Triple(draftTitle, draftText.text, draftImages.toList()))
        val s = redoStack.removeAt(redoStack.lastIndex)
        draftTitle = s.first
        draftText = TextFieldValue(s.second, TextRange(s.second.length))
        draftImages = s.third
    }
    /** Seçili metni prefix/suffix ile sarar (kalın, vurgu, renk) */
    fun wrapSelection(prefix: String, suffix: String) {
        val sel = draftText.selection
        if (sel.collapsed) {
            Toast.makeText(context, "Önce biçimlenecek metni seçin.", Toast.LENGTH_SHORT).show()
            return
        }
        recordUndo()
        val start = sel.min; val end = sel.max
        val t = draftText.text
        val newText = t.substring(0, start) + prefix + t.substring(start, end) + suffix + t.substring(end)
        draftText = TextFieldValue(newText, TextRange(end + prefix.length + suffix.length))
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            scope.launch {
                try {
                    val dir = File(context.filesDir, "note_images").apply { mkdirs() }
                    val dest = File(dir, "note_${System.currentTimeMillis()}.jpg")
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(it)?.use { inp -> dest.outputStream().use { o -> inp.copyTo(o) } }
                    }
                    recordUndo()
                    val newIndex = draftImages.size
                    draftImages = draftImages + dest.absolutePath
                    val sel = draftText.selection
                    val t = draftText.text
                    val marker = "\n[IMG_$newIndex]\n"
                    val newText = t.substring(0, sel.min) + marker + t.substring(sel.max)
                    draftText = TextFieldValue(newText, TextRange(sel.min + marker.length))
                } catch (e: Exception) {
                    Toast.makeText(context, "Resim eklenemedi.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // ==== Kamera ile fotoğraf çekip nota ekleme ====
    var pendingCameraPath by remember { mutableStateOf<String?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val p = pendingCameraPath
        if (ok && p != null) {
            recordUndo()
            val newIndex = draftImages.size
            draftImages = draftImages + p
            val sel = draftText.selection
            val t = draftText.text
            val marker = "\n[IMG_$newIndex]\n"
            val newText = t.substring(0, sel.min) + marker + t.substring(sel.max)
            draftText = TextFieldValue(newText, TextRange(sel.min + marker.length))
        } else {
            p?.let { try { File(it).delete() } catch (e: Exception) { } }
        }
        pendingCameraPath = null
    }
    fun launchCamera() {
        try {
            val dir = File(context.filesDir, "note_images").apply { mkdirs() }
            val f = File(dir, "note_${System.currentTimeMillis()}.jpg")
            pendingCameraPath = f.absolutePath
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            pendingCameraPath = null
            Toast.makeText(context, "Kamera açılamadı.", Toast.LENGTH_SHORT).show()
        }
    }

    fun openEditor(note: AppNote?) {
        editingId = note?.id
        draftTitle = note?.title ?: ""
        draftText = TextFieldValue(note?.text ?: "")
        draftImages = note?.imagePaths ?: emptyList()
        draftFolder = note?.folder ?: (if (selectedFolder != null && selectedFolder != "") selectedFolder!! else "")
        undoStack.clear(); redoStack.clear()
        editorOpen = true
    }

    val visibleNotes = remember(notes, selectedFolder, noteSearch) {
        val base = when (selectedFolder) {
            null -> notes
            "" -> notes.filter { it.folder.isBlank() }
            else -> notes.filter { it.folder == selectedFolder }
        }
        val searched = if (noteSearch.isBlank()) base else base.filter {
            it.title.contains(noteSearch, true) || it.text.contains(noteSearch, true) || it.folder.contains(noteSearch, true)
        }
        // Sabitlenenler en üstte, sonra tarihe göre yeni → eski
        searched.sortedWith(compareByDescending<AppNote> { it.pinned }.thenByDescending { it.date })
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Klasör çipleri: Tümü / Genel / klasörler / + Klasör
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FolderChip("Tümü", selectedFolder == null, onClick = { selectedFolder = null })
                FolderChip("Genel", selectedFolder == "", onClick = { selectedFolder = "" })
                folders.forEach { f ->
                    FolderChip(
                        f, selectedFolder == f,
                        onClick = { selectedFolder = f },
                        onLongClick = { folderDeleteCandidate = f },
                        showIcon = true
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { newFolderName = ""; newFolderDialog = true }
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Add, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Klasör", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            // Notlarda arama + toplu dışa aktarma
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = noteSearch, onValueChange = { noteSearch = it },
                    placeholder = { Text("Notlarda arayın...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (noteSearch.isNotBlank()) IconButton(onClick = { noteSearch = "" }) {
                            Icon(Icons.Default.Close, "Temizle", Modifier.size(16.dp))
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { bulkExportDialog = true }) {
                    Icon(Icons.Default.IosShare, "Tümünü Dışa Aktar", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Text(
                "Nota uzun bas: sabitle/paylaş/taşı  •  Klasöre uzun bas: sil  •  Markdown desteklenir",
                style = MaterialTheme.typography.labelSmall, fontSize = 10.sp,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 18.dp)
            )
            Spacer(Modifier.height(4.dp))

            if (visibleNotes.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Bu klasörde not yok", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.height(8.dp))
                        Text("Sağ alttaki düğmeyle Markdown'lı, resimli not ekleyebilirsin.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(visibleNotes, key = { it.id }) { note ->
                        Card(
                            Modifier.fillMaxWidth().combinedClickable(
                                onClick = { viewingNoteId = note.id },
                                onLongClick = { actionNoteId = note.id }
                            ),
                            elevation = CardDefaults.cardElevation(2.dp)
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (note.pinned) {
                                    Icon(Icons.Default.PushPin, "Sabit", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(4.dp))
                                }
                                if (note.title.isNotBlank()) Text(note.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(formatter.format(java.util.Date(note.date)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                if (note.folder.isNotBlank()) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)) {
                                        Text(note.folder, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                    }
                                }
                            }
                            if (note.imagePaths.isNotEmpty()) {
                                Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    note.imagePaths.forEach { path ->
                                        val thumb = remember(path) { loadBitmapScaled(path, 128)?.asImageBitmap() }
                                        if (thumb != null) {
                                            Image(bitmap = thumb, null, Modifier.size(50.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                                        }
                                    }
                                }
                            }
                            if (note.text.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    renderMarkdown(note.text, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onSurface),
                                    style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                                IconButton(onClick = { deleteCandidate = note }) {
                                    Icon(Icons.Default.Delete, "Sil", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { openEditor(null) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) {
            Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Yeni Not")
        }
    }

    // ==== Not görüntüleme (Markdown biçimli) ====
    val viewingNote = notes.find { it.id == viewingNoteId }
    if (viewingNote != null) {
        Dialog(onDismissRequest = { viewingNoteId = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (viewingNote.title.isBlank()) "Not" else viewingNote.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(formatter.format(java.util.Date(viewingNote.date)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                if (viewingNote.folder.isNotBlank()) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)) {
                                        Text(viewingNote.folder, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                            }
                        }
                        IconButton(onClick = { viewingNoteId = null }) { Icon(Icons.Default.Close, "Kapat") }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        NoteContentRenderer(
                            text = viewingNote.text,
                            imagePaths = viewingNote.imagePaths,
                            primaryColor = MaterialTheme.colorScheme.primary,
                            onImageClick = { fullscreenImagePath = it }
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { openAiChat(viewingNote.id) }) {
                            Icon(Icons.Default.SmartToy, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("AI")
                        }
                        TextButton(onClick = { shareNoteId = viewingNote.id }) {
                            Icon(Icons.Default.Share, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Paylaş")
                        }
                        TextButton(onClick = { movingNoteId = viewingNote.id }) {
                            Icon(Icons.Default.DriveFileMove, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Taşı")
                        }
                        TextButton(onClick = { deleteCandidate = viewingNote }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { openEditor(viewingNote) }) {
                            Icon(Icons.Default.Edit, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Düzenle")
                        }
                    }
                }
            }
        }
    }

    // ==== Klasöre taşıma penceresi (kartına uzun bas ya da detayda "Taşı") ====
    val movingNote = notes.find { it.id == movingNoteId }
    if (movingNote != null) {
        AlertDialog(
            onDismissRequest = { movingNoteId = null; moveNewFolder = "" },
            title = { Text("Klasöre Taşı") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        if (movingNote.title.isBlank()) "Bu not hangi klasöre taşınsın?" else "\"${movingNote.title}\" hangi klasöre taşınsın?",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(Modifier.height(8.dp))
                    fun moveTo(target: String) {
                        notes = notes.map { if (it.id == movingNote.id) it.copy(folder = target) else it }
                        saveAppNotes(context, notes)
                        movingNoteId = null; moveNewFolder = ""
                        Toast.makeText(context, "Not \"${if (target.isBlank()) "Genel" else target}\" klasörüne taşındı.", Toast.LENGTH_SHORT).show()
                    }
                    (listOf("") + folders).forEach { f ->
                        val label = if (f.isBlank()) "Genel" else f
                        val isCurrent = movingNote.folder == f
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(enabled = !isCurrent) { moveTo(f) }
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Folder, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(label, fontSize = 14.sp, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal, color = MaterialTheme.colorScheme.onSurface)
                                if (isCurrent) {
                                    Spacer(Modifier.weight(1f))
                                    Text("Şu anki", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // Yeni klasör oluşturup doğrudan taşı
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = moveNewFolder, onValueChange = { moveNewFolder = it },
                            label = { Text("Yeni klasör", fontSize = 12.sp) }, singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = {
                            val name = moveNewFolder.trim()
                            when {
                                name.isBlank() -> Toast.makeText(context, "Klasör adı boş olamaz.", Toast.LENGTH_SHORT).show()
                                name.equals("Genel", true) || name.equals("Tümü", true) -> Toast.makeText(context, "Bu ad kullanılamaz.", Toast.LENGTH_SHORT).show()
                                else -> {
                                    if (folders.none { it.equals(name, true) }) {
                                        folders = folders + name
                                        saveNoteFolders(context, folders)
                                    }
                                    moveTo(folders.firstOrNull { it.equals(name, true) } ?: name)
                                }
                            }
                        }) { Text("Oluştur + Taşı", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movingNoteId = null; moveNewFolder = "" }) { Text("Vazgeç") } }
        )
    }

    // ==== Uzun basma eylem menüsü ====
    val actionNote = notes.find { it.id == actionNoteId }
    if (actionNote != null) {
        AlertDialog(
            onDismissRequest = { actionNoteId = null },
            title = { Text(actionNote.title.ifBlank { "Not" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    @Composable
                    fun MenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, color: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(vertical = 11.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, null, Modifier.size(20.dp), tint = color)
                            Spacer(Modifier.width(12.dp))
                            Text(label, color = color, fontSize = 14.sp)
                        }
                    }
                    MenuRow(Icons.Default.PushPin, if (actionNote.pinned) "Sabitlemeyi Kaldır" else "Sabitle (en üstte göster)", MaterialTheme.colorScheme.primary) {
                        val updated = notes.map { if (it.id == actionNote.id) it.copy(pinned = !it.pinned) else it }
                        notes = updated; saveAppNotes(context, updated)
                        Toast.makeText(context, if (!actionNote.pinned) "Not sabitlendi." else "Sabitleme kaldırıldı.", Toast.LENGTH_SHORT).show()
                        actionNoteId = null
                    }
                    MenuRow(Icons.Default.SmartToy, "AI ile Sohbet") { val id = actionNote.id; actionNoteId = null; openAiChat(id) }
                    MenuRow(Icons.Default.DriveFileMove, "Klasöre Taşı") { movingNoteId = actionNote.id; actionNoteId = null }
                    MenuRow(Icons.Default.Share, "Paylaş") { shareNoteId = actionNote.id; actionNoteId = null }
                    MenuRow(Icons.Default.Download, "Dışa Aktar (İndirilenler)") { exportNoteId = actionNote.id; actionNoteId = null }
                    MenuRow(Icons.Default.Delete, "Sil", MaterialTheme.colorScheme.error) { deleteCandidate = actionNote; actionNoteId = null }
                }
            },
            confirmButton = { TextButton(onClick = { actionNoteId = null }) { Text("Kapat") } }
        )
    }

    // ==== Paylaş menüsü (yazı / resim / PDF / Word) ====
    val shareNote = notes.find { it.id == shareNoteId }
    if (shareNote != null) {
        AlertDialog(
            onDismissRequest = { shareNoteId = null },
            title = { Text("Nasıl paylaşılsın?") },
            text = {
                Column {
                    @Composable
                    fun ShareRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(vertical = 11.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(label, fontSize = 14.sp)
                        }
                    }
                    ShareRow(Icons.Default.TextSnippet, "Yazı olarak") {
                        shareNoteAsText(context, shareNote); shareNoteId = null
                    }
                    if (shareNote.imagePaths.isNotEmpty()) {
                        ShareRow(Icons.Default.Photo, "Resim olarak") {
                            shareNoteImages(context, shareNote); shareNoteId = null
                        }
                    }
                    ShareRow(Icons.Default.PictureAsPdf, "PDF olarak") {
                        val n = shareNote; shareNoteId = null
                        scope.launch {
                            try {
                                val bytes = withContext(Dispatchers.IO) { buildNotesPdf(listOf(n), n.title.ifBlank { "Not" }, dateFormat) }
                                shareBytes(context, exportFileName(n.title.ifBlank { "not" }, "pdf"), "application/pdf", bytes)
                            } catch (e: Exception) { Toast.makeText(context, "PDF oluşturulamadı.", Toast.LENGTH_SHORT).show() }
                        }
                    }
                    ShareRow(Icons.Default.Description, "Word olarak") {
                        val n = shareNote; shareNoteId = null
                        scope.launch {
                            try {
                                val bytes = withContext(Dispatchers.IO) { buildNotesWord(listOf(n), n.title.ifBlank { "Not" }, dateFormat) }
                                shareBytes(context, exportFileName(n.title.ifBlank { "not" }, "doc"), "application/msword", bytes)
                            } catch (e: Exception) { Toast.makeText(context, "Word dosyası oluşturulamadı.", Toast.LENGTH_SHORT).show() }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { shareNoteId = null }) { Text("Vazgeç") } }
        )
    }

    // ==== Tek not dışa aktarma (İndirilenler klasörüne) ====
    val exportNote = notes.find { it.id == exportNoteId }
    if (exportNote != null) {
        AlertDialog(
            onDismissRequest = { exportNoteId = null },
            title = { Text("Dışa Aktar") },
            text = {
                Column {
                    Text("Dosya, telefonun İndirilenler klasörüne kaydedilir.", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(8.dp))
                    @Composable
                    fun ExpRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(vertical = 11.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(label, fontSize = 14.sp)
                        }
                    }
                    fun doExport(ext: String, mime: String, build: () -> ByteArray) {
                        val name = exportFileName(exportNote.title.ifBlank { "not" }, ext)
                        exportNoteId = null
                        scope.launch {
                            try {
                                val bytes = withContext(Dispatchers.IO) { build() }
                                withContext(Dispatchers.IO) { saveToDownloads(context, name, mime, bytes) }
                                Toast.makeText(context, "İndirilenler'e kaydedildi: $name", Toast.LENGTH_LONG).show()
                            } catch (e: Exception) { Toast.makeText(context, "Kaydedilemedi: ${e.message}", Toast.LENGTH_LONG).show() }
                        }
                    }
                    ExpRow(Icons.Default.PictureAsPdf, "PDF (.pdf)") {
                        doExport("pdf", "application/pdf") { buildNotesPdf(listOf(exportNote), exportNote.title.ifBlank { "Not" }, dateFormat) }
                    }
                    ExpRow(Icons.Default.Description, "Word (.doc)") {
                        doExport("doc", "application/msword") { buildNotesWord(listOf(exportNote), exportNote.title.ifBlank { "Not" }, dateFormat) }
                    }
                    ExpRow(Icons.Default.TextSnippet, "Metin (.txt)") {
                        doExport("txt", "text/plain") { buildNotesText(listOf(exportNote), dateFormat) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { exportNoteId = null }) { Text("Vazgeç") } }
        )
    }

    // ==== Toplu dışa aktarma (görünen notlar) ====
    if (bulkExportDialog) {
        val bulkTitle = when (selectedFolder) {
            null -> "Tüm Notlar"
            "" -> "Klasörsüz Notlar"
            else -> selectedFolder!!
        }
        AlertDialog(
            onDismissRequest = { bulkExportDialog = false },
            title = { Text("Toplu Dışa Aktar") },
            text = {
                Column {
                    Text("${visibleNotes.size} not (${bulkTitle}) tek dosyada İndirilenler klasörüne kaydedilir.", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(8.dp))
                    @Composable
                    fun BulkRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(vertical = 11.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(label, fontSize = 14.sp)
                        }
                    }
                    fun doBulk(ext: String, mime: String, build: () -> ByteArray) {
                        if (visibleNotes.isEmpty()) {
                            Toast.makeText(context, "Dışa aktarılacak not yok.", Toast.LENGTH_SHORT).show(); bulkExportDialog = false; return
                        }
                        val name = exportFileName("notlar", ext)
                        bulkExportDialog = false
                        scope.launch {
                            try {
                                val bytes = withContext(Dispatchers.IO) { build() }
                                withContext(Dispatchers.IO) { saveToDownloads(context, name, mime, bytes) }
                                Toast.makeText(context, "İndirilenler'e kaydedildi: $name", Toast.LENGTH_LONG).show()
                            } catch (e: Exception) { Toast.makeText(context, "Kaydedilemedi: ${e.message}", Toast.LENGTH_LONG).show() }
                        }
                    }
                    val bulkList = visibleNotes
                    BulkRow(Icons.Default.PictureAsPdf, "PDF (.pdf)") {
                        doBulk("pdf", "application/pdf") { buildNotesPdf(bulkList, bulkTitle, dateFormat) }
                    }
                    BulkRow(Icons.Default.Description, "Word (.doc)") {
                        doBulk("doc", "application/msword") { buildNotesWord(bulkList, bulkTitle, dateFormat) }
                    }
                    BulkRow(Icons.Default.TextSnippet, "Metin (.txt)") {
                        doBulk("txt", "text/plain") { buildNotesText(bulkList, dateFormat) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { bulkExportDialog = false }) { Text("Vazgeç") } }
        )
    }

    // ==== AI ile not sohbeti ====
    val aiNote = notes.find { it.id == aiNoteId }
    if (aiNote != null) {
        val chatListState = rememberLazyListState()
        fun sendAi(q: String) {
            if (q.isBlank() || aiBusy) return
            aiMessages.add(NoteChatMsg(true, q.trim()))
            aiInput = ""
            aiBusy = true
            scope.launch {
                try {
                    val answer = withContext(Dispatchers.IO) {
                        chatAboutNote(geminiModel, geminiApiKey, aiNote, aiMessages.dropLast(1), q.trim())
                    }
                    aiMessages.add(NoteChatMsg(false, answer))
                } catch (e: Exception) {
                    aiMessages.add(NoteChatMsg(false, "Hata: ${e.message ?: "AI cevap veremedi."}\nTekrar deneyin."))
                } finally {
                    aiBusy = false
                }
            }
        }
        LaunchedEffect(aiMessages.size, aiBusy) {
            if (aiMessages.isNotEmpty()) chatListState.animateScrollToItem(aiMessages.size - 1)
        }
        Dialog(
            onDismissRequest = { if (!aiBusy) aiNoteId = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.9f),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.fillMaxSize().padding(12.dp)) {
                    // Başlık satırı
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.SmartToy, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Not hakkında AI'ya sor", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(aiNote.title.ifBlank { "Başlıksız not" }, fontSize = 11.sp, color = MaterialTheme.colorScheme.outline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { aiNoteId = null }, enabled = !aiBusy) { Icon(Icons.Default.Close, "Kapat") }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    // Mesajlar
                    LazyColumn(
                        state = chatListState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        if (aiMessages.isEmpty()) {
                            item {
                                Text(
                                    if (aiNote.imagePaths.isNotEmpty())
                                        "Bu nottaki yazıyı ve resimleri AI'ya sorabilirsiniz.\nÖrn: \"Resimleri analiz et, ne görüyorsun?\""
                                    else
                                        "Bu nottaki içeriği AI'ya sorabilirsiniz.\nÖrn: \"Özetle\", \"Tablo yap\"",
                                    fontSize = 13.sp, color = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        items(aiMessages.size) { i ->
                            val m = aiMessages[i]
                            Column(
                                Modifier.fillMaxWidth(),
                                horizontalAlignment = if (m.fromUser) Alignment.End else Alignment.Start
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (m.fromUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.widthIn(max = 320.dp)
                                ) {
                                    if (m.fromUser) {
                                        Text(m.text, Modifier.padding(10.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    } else {
                                        Text(renderMarkdown(m.text, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onSurfaceVariant), Modifier.padding(10.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (!m.fromUser && !m.text.startsWith("Hata:")) {
                                    Row {
                                        TextButton(onClick = {
                                            val updated = notes.map {
                                                if (it.id == aiNote.id) it.copy(text = (it.text.trimEnd() + "\n\n" + m.text).trim()) else it
                                            }
                                            notes = updated; saveAppNotes(context, updated)
                                            Toast.makeText(context, "Cevap nota eklendi.", Toast.LENGTH_SHORT).show()
                                        }) { Text("Nota Ekle", fontSize = 11.sp) }
                                        TextButton(onClick = { replaceCandidate = m.text }) { Text("Yerine Geçir", fontSize = 11.sp) }
                                    }
                                }
                            }
                        }
                        if (aiBusy) {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("AI düşünüyor...", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }
                    // Hızlı sorular
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val quicks = buildList {
                            if (aiNote.imagePaths.isNotEmpty()) add("Resimleri analiz et — ne görüyorsun?")
                            add("Özetle")
                            add("Önemli noktaları tablo yap")
                            add("Eksikleri söyle")
                        }
                        quicks.forEach { q ->
                            AssistChip(onClick = { if (!aiBusy) sendAi(q) }, label = { Text(q, fontSize = 11.sp) })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // Giriş satırı
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = aiInput, onValueChange = { aiInput = it },
                            placeholder = { Text("Sorunuzu yazın...", fontSize = 13.sp) },
                            modifier = Modifier.weight(1f),
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        IconButton(
                            onClick = { sendAi(aiInput) },
                            enabled = aiInput.isNotBlank() && !aiBusy
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, "Gönder",
                                tint = if (aiInput.isNotBlank() && !aiBusy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
        // Yerine geçirme onayı (başlık ve resim korunur)
        if (replaceCandidate != null) {
            AlertDialog(
                onDismissRequest = { replaceCandidate = null },
                title = { Text("Not metni değiştirilsin mi?") },
                text = { Text("Notun yazısı AI cevabıyla değiştirilecek. Başlık ve resim korunur. Bu işlem geri alınamaz.") },
                confirmButton = {
                    TextButton(onClick = {
                        val updated = notes.map { if (it.id == aiNote.id) it.copy(text = replaceCandidate!!) else it }
                        notes = updated; saveAppNotes(context, updated)
                        replaceCandidate = null
                        Toast.makeText(context, "Not metni güncellendi.", Toast.LENGTH_SHORT).show()
                    }) { Text("Değiştir", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { replaceCandidate = null }) { Text("Vazgeç") } }
            )
        }
    }

    // ==== Not ekleme/düzenleme penceresi ====
    if (editorOpen) {
        AlertDialog(
            onDismissRequest = { editorOpen = false },
            title = { Text(if (editingId == null) "Yeni Not" else "Notu Düzenle") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { if (it != draftTitle) { recordUndo(); draftTitle = it } },
                        label = { Text("Başlık") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    // Klasör seçimi
                    var folderMenuOpen by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { folderMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Folder, null, Modifier.size(16.dp)); Spacer(Modifier.width(8.dp))
                            Text("Klasör: ${if (draftFolder.isBlank()) "Genel" else draftFolder}", fontSize = 13.sp)
                        }
                        DropdownMenu(expanded = folderMenuOpen, onDismissRequest = { folderMenuOpen = false }) {
                            DropdownMenuItem(text = { Text("Genel") }, onClick = { draftFolder = ""; folderMenuOpen = false })
                            folders.forEach { f ->
                                DropdownMenuItem(text = { Text(f) }, onClick = { draftFolder = f; folderMenuOpen = false })
                            }
                            DropdownMenuItem(
                                text = { Text("+ Yeni klasör...", color = MaterialTheme.colorScheme.primary) },
                                onClick = { folderMenuOpen = false; newFolderName = ""; newFolderDialog = true }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // Biçimlendirme aracı çubuğu: geri al / yinele / kalın / vurgu / renkler
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { doUndo() }, enabled = undoStack.isNotEmpty(), modifier = Modifier.size(36.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Undo, "Geri Al", Modifier.size(19.dp),
                                tint = if (undoStack.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                        }
                        IconButton(onClick = { doRedo() }, enabled = redoStack.isNotEmpty(), modifier = Modifier.size(36.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Redo, "Yinele", Modifier.size(19.dp),
                                tint = if (redoStack.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                        }
                        VerticalDivider(Modifier.height(20.dp).padding(horizontal = 3.dp))
                        IconButton(onClick = { wrapSelection("**", "**") }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.FormatBold, "Kalın", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(onClick = { wrapSelection("==", "==") }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Highlight, "Vurgula (fosforlu)", Modifier.size(20.dp), tint = Color(0xFFF9A825))
                        }
                        VerticalDivider(Modifier.height(20.dp).padding(horizontal = 3.dp))
                        listOf("e53935" to Color(0xFFE53935), "1e88e5" to Color(0xFF1E88E5),
                               "43a047" to Color(0xFF43A047), "fb8c00" to Color(0xFFFB8C00)).forEach { (hex, c) ->
                            Box(
                                Modifier.padding(horizontal = 4.dp).size(22.dp)
                                    .clip(RoundedCornerShape(11.dp)).background(c)
                                    .clickable { wrapSelection("{#$hex|", "}") }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { v ->
                            if (v.text != draftText.text) recordUndo()
                            draftText = v
                        },
                        label = { Text("Not metni (Markdown)") },
                        placeholder = { Text("# Başlık\n**kalın** metin\n- liste maddesi", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 240.dp)
                    )
                    Text(
                        "# başlık  **kalın**  ==vurgu==  - liste  •  Renk/vurgu için: metni seç + üstteki düğmeye bas",
                        style = MaterialTheme.typography.labelSmall, fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 2.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    if (draftImages.isNotEmpty()) {
                        Text("Ekli Resimler (${draftImages.size}):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            draftImages.forEachIndexed { index, path ->
                                Box {
                                    val preview = remember(path) { loadBitmapScaled(path, 256)?.asImageBitmap() }
                                    if (preview != null) {
                                        Image(bitmap = preview, null, Modifier.size(80.dp).clip(RoundedCornerShape(8.dp)).clickable { fullscreenImagePath = path }, contentScale = ContentScale.Crop)
                                        Surface(color = Color.Black.copy(0.6f), shape = CircleShape, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).clickable { recordUndo(); draftImages = draftImages.filterIndexed { i, _ -> i != index } }) {
                                            Icon(Icons.Default.Close, null, Modifier.padding(4.dp), tint = Color.White)
                                        }
                                        Text("IMG_$index", Modifier.align(Alignment.BottomStart).background(Color.Black.copy(0.5f)).padding(2.dp), color = Color.White, fontSize = 8.sp)
                                    }
                                }
                            }
                        }
                    }
                    Row {
                        OutlinedButton(onClick = { imagePicker.launch("image/*") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                            Icon(Icons.Default.Photo, null, Modifier.size(17.dp)); Spacer(Modifier.width(4.dp))
                            Text("Galeri", fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { launchCamera() }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                            Icon(Icons.Default.CameraAlt, null, Modifier.size(17.dp)); Spacer(Modifier.width(4.dp))
                            Text("Kamera", fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (draftTitle.isBlank() && draftText.text.isBlank() && draftImages.isEmpty()) {
                        Toast.makeText(context, "Boş not kaydedilemez.", Toast.LENGTH_SHORT).show()
                    } else {
                        val updated = if (editingId == null) {
                            notes + AppNote(System.currentTimeMillis().toString(), System.currentTimeMillis(), draftTitle.trim(), draftText.text.trim(), draftImages, draftFolder)
                        } else {
                            notes.map { if (it.id == editingId) it.copy(title = draftTitle.trim(), text = draftText.text.trim(), imagePaths = draftImages, folder = draftFolder) else it }
                        }
                        notes = updated
                        saveAppNotes(context, updated)
                        editorOpen = false
                    }
                }) { Text("Kaydet", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { editorOpen = false }) { Text("Vazgeç") } }
        )
    }

    // ==== Yeni klasör penceresi ====
    if (newFolderDialog) {
        AlertDialog(
            onDismissRequest = { newFolderDialog = false },
            title = { Text("Yeni Klasör") },
            text = {
                OutlinedTextField(
                    value = newFolderName, onValueChange = { newFolderName = it },
                    label = { Text("Klasör adı (örn. MEME)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = newFolderName.trim()
                    when {
                        name.isBlank() -> Toast.makeText(context, "Klasör adı boş olamaz.", Toast.LENGTH_SHORT).show()
                        name.equals("Genel", true) || name.equals("Tümü", true) || folders.any { it.equals(name, true) } ->
                            Toast.makeText(context, "Bu ad zaten kullanılıyor.", Toast.LENGTH_SHORT).show()
                        else -> {
                            val updated = folders + name
                            folders = updated; saveNoteFolders(context, updated)
                            if (editorOpen) draftFolder = name else selectedFolder = name
                            newFolderDialog = false
                        }
                    }
                }) { Text("Oluştur", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { newFolderDialog = false }) { Text("Vazgeç") } }
        )
    }

    // ==== Klasör silme onayı ====
    if (folderDeleteCandidate != null) {
        AlertDialog(
            onDismissRequest = { folderDeleteCandidate = null },
            title = { Text("Klasörü Sil") },
            text = { Text("\"${folderDeleteCandidate}\" klasörü silinsin mi? İçindeki notlar silinmez, Genel'e taşınır.") },
            confirmButton = {
                TextButton(onClick = {
                    val victim = folderDeleteCandidate!!
                    val updatedNotes = notes.map { if (it.folder == victim) it.copy(folder = "") else it }
                    val updatedFolders = folders.filter { it != victim }
                    notes = updatedNotes; folders = updatedFolders
                    saveAppNotes(context, updatedNotes); saveNoteFolders(context, updatedFolders)
                    if (selectedFolder == victim) selectedFolder = null
                    folderDeleteCandidate = null
                }) { Text("Sil", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { folderDeleteCandidate = null }) { Text("Vazgeç") } }
        )
    }

    // ==== Silme onayı ====
    if (deleteCandidate != null) {
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Notu Sil") },
            text = { Text("Bu not kalıcı olarak silinsin mi?") },
            confirmButton = {
                TextButton(onClick = {
                    val victim = deleteCandidate!!
                    val updated = notes.filter { it.id != victim.id }
                    notes = updated
                    saveAppNotes(context, updated)
                    victim.imagePaths.forEach { p -> try { File(p).delete() } catch (e: Exception) { } }
                    if (viewingNoteId == victim.id) viewingNoteId = null
                    deleteCandidate = null
                }) { Text("Sil", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { deleteCandidate = null }) { Text("Vazgeç") } }
        )
    }

    // ==== Tam ekran resim görünümü (uzun basınca) ====
    if (fullscreenImagePath != null) {
        Dialog(
            onDismissRequest = { fullscreenImagePath = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).clickable { fullscreenImagePath = null },
                contentAlignment = Alignment.Center
            ) {
                val big = remember(fullscreenImagePath) { loadBitmapScaled(fullscreenImagePath!!, 2048)?.asImageBitmap() }
                if (big != null) {
                    Image(bitmap = big, contentDescription = null, modifier = Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit)
                } else {
                    Text("Resim yüklenemedi", color = Color.White)
                }
                IconButton(onClick = { fullscreenImagePath = null }, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding()) {
                    Icon(Icons.Default.Close, "Kapat", tint = Color.White)
                }
            }
        }
    }
}

/**
 * Not içeriğini (metin + yerleşik resimler) akıllıca çizer.
 * [IMG_0], [IMG_1] gibi işaretçileri yakalar ve ilgili resimleri yerleştirir.
 * Yan yana gelen resim işaretçilerini bir Row içinde gruplar.
 */
@Composable
fun NoteContentRenderer(
    text: String,
    imagePaths: List<String>,
    primaryColor: Color,
    onImageClick: (String) -> Unit
) {
    val regex = Regex("\\[IMG_(\\d+)\\]")
    
    // İşaretçilere göre parçala
    val matches = regex.findAll(text).toList()
    if (matches.isEmpty()) {
        Text(renderMarkdown(text, primaryColor, MaterialTheme.colorScheme.onSurface), style = MaterialTheme.typography.bodyMedium, lineHeight = 22.sp, color = MaterialTheme.colorScheme.onSurface)
        return
    }

    Column {
        var lastIndex = 0
        var i = 0
        while (i < matches.size) {
            // Önceki metin parçası
            val match = matches[i]
            val beforeText = text.substring(lastIndex, match.range.first).trim()
            if (beforeText.isNotBlank()) {
                Text(renderMarkdown(beforeText, primaryColor, MaterialTheme.colorScheme.onSurface), style = MaterialTheme.typography.bodyMedium, lineHeight = 22.sp, modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.onSurface)
            }

            // Ardışık resimleri yakala (yan yana durmaları için)
            val currentGroup = mutableListOf<Int>()
            var j = i
            while (j < matches.size) {
                val m = matches[j]
                val gap = if (j > i) text.substring(matches[j-1].range.last + 1, m.range.first) else ""
                
                if (j == i || gap.isBlank()) {
                    val idx = m.groupValues[1].toIntOrNull()
                    if (idx != null && idx in imagePaths.indices) {
                        currentGroup.add(idx)
                    }
                    j++
                } else {
                    break
                }
            }

            // Grubu çiz
            if (currentGroup.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    currentGroup.forEach { idx ->
                        val path = imagePaths[idx]
                        val img = remember(path) { loadBitmapScaled(path, 1024)?.asImageBitmap() }
                        if (img != null) {
                            Image(
                                bitmap = img, null,
                                modifier = Modifier
                                    .heightIn(max = 240.dp)
                                    .widthIn(max = 300.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onImageClick(path) },
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
            }

            i = j
            lastIndex = matches[i - 1].range.last + 1
        }

        // Kalan son metin
        val remaining = text.substring(lastIndex).trim()
        if (remaining.isNotBlank()) {
            Text(renderMarkdown(remaining, primaryColor, MaterialTheme.colorScheme.onSurface), style = MaterialTheme.typography.bodyMedium, lineHeight = 22.sp, modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** Uzun basılabilen klasör çipi */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    showIcon: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(Modifier.padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showIcon) {
                Icon(Icons.Default.Folder, null, Modifier.size(14.dp),
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                Spacer(Modifier.width(5.dp))
            }
            Text(
                label, fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
