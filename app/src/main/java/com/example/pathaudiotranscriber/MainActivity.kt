package com.example.pathaudiotranscriber

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.example.pathaudiotranscriber.auth.AuthGate
import com.example.pathaudiotranscriber.auth.AuthViewModel
import com.example.pathaudiotranscriber.auth.ui.AccountSection
import com.example.pathaudiotranscriber.ui.theme.PathAudioTranscriberTheme
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.time.Duration.Companion.milliseconds
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.window.Dialog

@Serializable
data class TranscriptionSegment(
    val startTimeMs: Long,
    val timestampText: String,
    val speaker: String,
    val text: String
)

@Serializable
data class KnowledgeEntry(
    val systemOrOrgan: String,
    val findings: String,
    val diagnosis: String
)

@Serializable
data class HistoryItem(
    val id: String,
    val date: Long,
    val fileName: String,
    val segments: List<TranscriptionSegment>,
    val audioFilePath: String? = null,
    val knowledgeArchive: List<KnowledgeEntry> = emptyList()
)

class MainActivity : ComponentActivity() {
    private lateinit var adMobManager: AdMobManager
    private val authViewModel: AuthViewModel by viewModels { AuthViewModel.Factory(this) }
    private var consentRequested = false
    private var mobileAdsInitialized = false
    var adsReady by mutableStateOf(false)
        private set
    var privacyOptionsRequired by mutableStateOf(false)
        private set

    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.getSharedPreferences("PathAudioPrefs", Context.MODE_PRIVATE)
        val uiScale = prefs.getFloat("ui_scale", 1.0f)
        
        val configuration = Configuration(newBase.resources.configuration)
        configuration.fontScale = uiScale
        
        // Global scaling via density manipulation
        val metrics = newBase.resources.displayMetrics
        configuration.densityDpi = (metrics.xdpi / 160f * 160f * uiScale).toInt()
        
        val context = newBase.createConfigurationContext(configuration)
        super.attachBaseContext(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        adMobManager = AdMobManager(this)
        setContent {
            // Reklam onayı ve mikrofon izni karşılama ekranı geçildikten sonra istenir.
            AuthGate(authViewModel, onEntered = ::requestConsentAndInitializeAds) { MainScreen() }
        }
    }

    private fun requestConsentAndInitializeAds() {
        if (consentRequested) return
        consentRequested = true
        val consentInformation = UserMessagingPlatform.getConsentInformation(this)
        val parameters = ConsentRequestParameters.Builder().build()
        consentInformation.requestConsentInfoUpdate(
            this,
            parameters,
            {
                privacyOptionsRequired = consentInformation.privacyOptionsRequirementStatus ==
                    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                if (consentInformation.canRequestAds()) initializeAds()
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(this) {
                    privacyOptionsRequired = consentInformation.privacyOptionsRequirementStatus ==
                        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                    if (consentInformation.canRequestAds()) initializeAds()
                }
            },
            {
                // Önceki oturumdan geçerli onay varsa reklam istekleri yine yapılabilir.
                if (consentInformation.canRequestAds()) initializeAds()
            }
        )
    }

    private fun initializeAds() {
        if (mobileAdsInitialized) return
        mobileAdsInitialized = true
        MobileAds.initialize(this) {
            adsReady = true
            adMobManager.loadInterstitial()
        }
    }

    fun showAdAtNaturalBreak(onContinue: () -> Unit) {
        if (adsReady) adMobManager.showAtNaturalBreak(this, onContinue) else onContinue()
    }

    fun showPrivacyOptions() {
        UserMessagingPlatform.showPrivacyOptionsForm(this) {}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("PathAudioPrefs", Context.MODE_PRIVATE) }
    
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.entries.all { it.value }
        Log.d("PathAudioPermissions", "Permissions granted: $allGranted")
    }

    LaunchedEffect(Unit) {
        val permissionsToRequest = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.RECORD_AUDIO)
        }
        val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(context, audioPermission) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(audioPermission)
        }
        if (permissionsToRequest.isNotEmpty()) permissionLauncher.launch(permissionsToRequest.toTypedArray())
    }

    // --- Persisted State ---
    var deepgramApiKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
    var geminiApiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }
    var geminiModelName by remember { mutableStateOf(prefs.getString("gemini_model", "gemini-3.1-flash-lite") ?: "gemini-3.1-flash-lite") }
    var themeSelection by remember { mutableIntStateOf(prefs.getInt("theme_selection", 0)) }
    var dateFormatSelection by remember { mutableStateOf(prefs.getString("date_format", "dd.MM.yyyy HH:mm") ?: "dd.MM.yyyy HH:mm") }
    var transcribeLanguage by remember { mutableStateOf(prefs.getString("transcribe_lang", "tr") ?: "tr") }
    
    var isTranscriptDictEnabled by remember { mutableStateOf(prefs.getBoolean("transcript_dict_enabled", true)) }
    var isTranslateDictEnabled by remember { mutableStateOf(prefs.getBoolean("translate_dict_enabled", true)) }
    var uiScale by remember { mutableFloatStateOf(prefs.getFloat("ui_scale", 1.0f)) }
    var history by remember { mutableStateOf<List<HistoryItem>>(emptyList()) }
    var notesList by remember { mutableStateOf<List<KnowledgeEntry>>(emptyList()) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val loadedH = loadHistory(context)
                val loadedN = loadNotes(context)
                withContext(Dispatchers.Main) {
                    history = loadedH
                    notesList = loadedN.map { KnowledgeEntry(it.systemOrOrgan, it.findings, it.diagnosis) }
                }
            } catch (e: Exception) { Log.e("PathAudioInit", "Error loading data: ${e.message}") }
        }
    }

    PathAudioTranscriberTheme(themeSelection = themeSelection) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            MainScreenContent(
                context, scope, prefs,
                deepgramApiKey, { deepgramApiKey = it; prefs.edit().putString("api_key", it).apply() },
                geminiApiKey, { geminiApiKey = it; prefs.edit().putString("gemini_api_key", it).apply() },
                geminiModelName, { geminiModelName = it; prefs.edit().putString("gemini_model", it).apply() },
                themeSelection, { themeSelection = it; prefs.edit().putInt("theme_selection", it).apply() },
                dateFormatSelection, { dateFormatSelection = it; prefs.edit().putString("date_format", it).apply() },
                transcribeLanguage, { transcribeLanguage = it; prefs.edit().putString("transcribe_lang", it).apply() },
                isTranscriptDictEnabled, { isTranscriptDictEnabled = it; prefs.edit().putBoolean("transcript_dict_enabled", it).apply() },
                isTranslateDictEnabled, { isTranslateDictEnabled = it; prefs.edit().putBoolean("translate_dict_enabled", it).apply() },
                uiScale, { 
                    uiScale = it
                    prefs.edit().putFloat("ui_scale", it).apply()
                    (context as? MainActivity)?.recreate() 
                },
                history, { history = it }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreenContent(
    context: Context,
    scope: kotlinx.coroutines.CoroutineScope,
    prefs: android.content.SharedPreferences,
    deepgramApiKey: String,
    onApiKeyChange: (String) -> Unit,
    geminiApiKey: String,
    onGeminiKeyChange: (String) -> Unit,
    geminiModel: String,
    onGeminiModelChange: (String) -> Unit,
    themeSelection: Int,
    onThemeChange: (Int) -> Unit,
    dateFormat: String,
    onDateFormatChange: (String) -> Unit,
    transcribeLanguage: String,
    onTranscribeLanguageChange: (String) -> Unit,
    isTranscriptDictEnabled: Boolean,
    onTranscriptDictToggle: (Boolean) -> Unit,
    isTranslateDictEnabled: Boolean,
    onTranslateDictToggle: (Boolean) -> Unit,
    uiScale: Float,
    onUIScaleChange: (Float) -> Unit,
    history: List<HistoryItem>,
    onHistoryChange: (List<HistoryItem>) -> Unit
) {
    val activity = context as? MainActivity
    var currentTab by remember { mutableIntStateOf(0) } 
    var audioFile by remember { mutableStateOf<File?>(null) }
    var transcriptionSegments by remember { mutableStateOf<List<TranscriptionSegment>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var isTranscribing by remember { mutableStateOf(false) }
    var isCompressing by remember { mutableStateOf(false) }
    var transcriptionProgress by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf("") }
    var aiSummary by remember { mutableStateOf("") }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var knowledgeArchive by remember { mutableStateOf<List<KnowledgeEntry>>(emptyList()) }
    var editingSegment by remember { mutableStateOf<TranscriptionSegment?>(null) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var totalDuration by remember { mutableLongStateOf(0L) }
    var waveformAmplitudes by remember { mutableStateOf<List<Float>>(emptyList()) }
    val chatMessages = remember { mutableStateListOf<ChatMessage>() }
    var isAITyping by remember { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val exoPlayer = remember { ExoPlayer.Builder(context).build().apply { playWhenReady = false } }
    var isPlaying by remember { mutableStateOf(false) }
    var isAutoScrollEnabled by remember { mutableStateOf(true) }
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    var showDictionaryDialog by remember { mutableStateOf(false) }
    var selectedTextForDictionary by remember { mutableStateOf("") }
    var compressionJob by remember { mutableStateOf<Job?>(null) }

    // --- YouTube + SRT ("B yolu") durumu ---
    var youtubeLink by remember { mutableStateOf("") }          // kullanıcının yapıştırdığı link
    var youtubeVideoId by remember { mutableStateOf<String?>(null) } // ayrıştırılmış video kimliği
    var showYoutubePlayer by remember { mutableStateOf(false) }  // videolu altyazı ekranı açık mı
    var youtubeNeedsTranslation by remember { mutableStateOf(false) } // altyazı hâlâ İngilizce mi
    var youtubeIsMerging by remember { mutableStateOf(false) } // Gemini ile cümle birleştirme sürüyor mu
    var youtubeIsTranslating by remember { mutableStateOf(false) }    // panelden çeviri sürüyor mu
    var isSrtProcessing by remember { mutableStateOf(false) }    // SRT çevriliyor mu
    // Yerel video bölümü: seçilen video + oynatıcı ekranı + deşifre yöntemi seçimi
    var videoFile by remember { mutableStateOf<File?>(null) }
    var showVideoPlayer by remember { mutableStateOf(false) }
    var videoIsMerging by remember { mutableStateOf(false) }      // video ekranında Gemini cümle birleştirme
    var videoIsTranslating by remember { mutableStateOf(false) }  // video ekranında Gemini Türkçe çeviri
    var showVideoChoice by remember { mutableStateOf(false) }
    var isVideoProcessing by remember { mutableStateOf(false) }
    var viewingKnowledgeEntry by remember { mutableStateOf<KnowledgeEntry?>(null) }
    // Not sistemi ekranı (Path Translate tarzı)
    var isVerifyingAudio by remember { mutableStateOf(false) }   // Gemini sesle deşifre kontrolü sürüyor mu

    DisposableEffect(exoPlayer) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPositionDiscontinuity(old: androidx.media3.common.Player.PositionInfo, newP: androidx.media3.common.Player.PositionInfo, reason: Int) { currentPosition = exoPlayer.currentPosition }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener); exoPlayer.release() }
    }

    LaunchedEffect(isDragged) { if (isDragged) isAutoScrollEnabled = false }

    LaunchedEffect(exoPlayer, isPlaying) {
        if (isPlaying) {
            while (true) {
                currentPosition = exoPlayer.currentPosition
                totalDuration = exoPlayer.duration.coerceAtLeast(0L)
                delay(250)
            }
        } else {
            while (true) {
                if (currentPosition != exoPlayer.currentPosition) currentPosition = exoPlayer.currentPosition
                delay(500)
            }
        }
    }

    LaunchedEffect(currentPosition, isAutoScrollEnabled) {
        if (isPlaying && isAutoScrollEnabled && transcriptionSegments.isNotEmpty()) {
            val activeIndex = transcriptionSegments.indexOfLast { it.startTimeMs <= currentPosition }
            if (activeIndex >= 0 && activeIndex < transcriptionSegments.size && listState.firstVisibleItemIndex != activeIndex) {
                listState.animateScrollToItem(activeIndex)
            }
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            compressionJob?.cancel()
            compressionJob = scope.launch {
                try {
                    statusMessage = "Dosya hazırlanıyor..."
                    val recordingsDir = File(context.filesDir, "recordings").apply { if (!exists()) mkdirs() }
                    val timestamp = System.currentTimeMillis()
                    val tempFile = File(recordingsDir, "original_$timestamp.mp3")
                    context.contentResolver.openInputStream(it)?.use { input -> tempFile.outputStream().use { output -> input.copyTo(output) } }
                    
                    val originalName = getUriFileName(context, it) ?: ""

                    // Her format için geçerli: dosya 15 MB'ı aşarsa M4A'ya (AAC) çevirip sıkıştır.
                    // (MP3, WAV, FLAC, OGG vb. dahil — yükleme boyutu küçülür, Deepgram tek tip ses alır.)
                    if (tempFile.length() > 15 * 1024 * 1024) {
                        isCompressing = true; statusMessage = "Boyut optimize ediliyor (M4A'ya çevriliyor)..."
                        val compressedFile = File(recordingsDir, "optimized_$timestamp.m4a")
                        // Büyük dosyalar için daha uzun zaman aşımı (5 dakika)
                        val result = withTimeoutOrNull(300000) {
                            try { compressAudio(context, tempFile, compressedFile); true } catch (e: Exception) { Log.e("Compression", "Error", e); false }
                        }
                        if (result == true && compressedFile.exists() && compressedFile.length() > 0) {
                            audioFile = compressedFile; tempFile.delete(); isCompressing = false; statusMessage = "Hazır (M4A'ya sıkıştırıldı)."
                        } else {
                            try { if (compressedFile.exists()) compressedFile.delete() } catch (e: Exception) {}
                            audioFile = tempFile
                            isCompressing = false
                            statusMessage = "Orijinal dosya açılıyor..."
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, "Sıkıştırma atlandı, orijinal dosya açılıyor.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        audioFile = tempFile
                        statusMessage = "Ses yüklendi."
                    }
                    waveformAmplitudes = generateAmplitudesForFile(audioFile?.absolutePath)
                    exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(audioFile!!))); exoPlayer.prepare()
                } catch (e: Exception) { statusMessage = "Hata: Dosya yüklenemedi."; isCompressing = false }
            }
        }
    }

    // SRT dosyası seçici (SAF / OpenDocument). Seçilen .srt ayrıştırılır,
    // zaman damgaları korunur, metin patoloji sözlüğü + Gemini ile Türkçe'ye çevrilir.
    val srtPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            if (youtubeVideoId == null) {
                Toast.makeText(context, "Önce geçerli bir YouTube linki yapıştırın.", Toast.LENGTH_LONG).show()
                return@let
            }
            scope.launch {
                isSrtProcessing = true
                statusMessage = "SRT okunuyor..."
                try {
                    val raw = withContext(Dispatchers.IO) { SrtService.readSrtFromUri(context, it) }
                    val parsed = SrtService.parseSrt(raw)
                    if (parsed.isEmpty()) {
                        statusMessage = "SRT boş veya okunamadı."
                        Toast.makeText(context, "SRT ayrıştırılamadı. Doğru .srt dosyası seçtiğinizden emin olun.", Toast.LENGTH_LONG).show()
                        isSrtProcessing = false
                        return@launch
                    }
                    // Önce sözlük uygula, sonra (açıksa) Gemini ile çevir
                    val corrected = if (isTranscriptDictEnabled) applyTranscriptDictionary(context, parsed) else parsed
                    val didTranslate = transcribeLanguage == "en" && geminiApiKey.isNotBlank()
                    val finalSegs = if (didTranslate) {
                        statusMessage = "Altyazı Türkçe'ye çevriliyor (${parsed.size} satır)..."
                        translateSegments(context, geminiModel, geminiApiKey, corrected)
                    } else corrected
                    // Çeviri yapılmadıysa VEYA yapıldı ama içerik hâlâ İngilizce kaldıysa uyarı/buton göster
                    youtubeNeedsTranslation = if (didTranslate) looksEnglish(finalSegs) else true

                    transcriptionSegments = finalSegs
                    audioFile = null            // YouTube yolunda yerel ses yok
                    knowledgeArchive = emptyList()
                    showYoutubePlayer = true    // videolu senkron altyazı ekranını aç
                    statusMessage = "Hazır."

                    // Geçmişe kaydet (audioFilePath = yt://<videoId>)
                    val dateStr = java.text.SimpleDateFormat(dateFormat, java.util.Locale.getDefault()).format(java.util.Date())
                    val newItem = HistoryItem(
                        System.currentTimeMillis().toString(), System.currentTimeMillis(),
                        "YouTube - $dateStr", finalSegs, "yt://${youtubeVideoId}", emptyList()
                    )
                    val newHistory = history + newItem; onHistoryChange(newHistory)
                    withContext(Dispatchers.IO) { saveHistory(context, newHistory) }
                } catch (e: Exception) {
                    statusMessage = "Hata: ${e.localizedMessage}"
                    Toast.makeText(context, "SRT işlenemedi: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                } finally { isSrtProcessing = false }
            }
        }
    }

    // ---- YEREL VİDEO BÖLÜMÜ ----
    // 1) Video seçilir ve uygulama klasörüne kopyalanır, 2) kullanıcı yöntem seçer:
    //    Deepgram (videodan ses çıkarılıp deşifre) veya hazır SRT yükleme.
    // Sonuç: gömülü video oynatıcı + senkron transkript ekranı (VideoPlayerScreen).
    val videoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            scope.launch {
                try {
                    statusMessage = "Video kopyalanıyor..."
                    val videosDir = File(context.filesDir, "videos").apply { if (!exists()) mkdirs() }
                    val ts = System.currentTimeMillis()
                    val origName = getUriFileName(context, it) ?: "video.mp4"
                    val ext = origName.substringAfterLast('.', "mp4").lowercase().ifBlank { "mp4" }
                    val dest = File(videosDir, "video_$ts.$ext")
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(it)?.use { inp -> dest.outputStream().use { o -> inp.copyTo(o) } }
                    }
                    if (!dest.exists() || dest.length() == 0L) {
                        statusMessage = "Hata: Video kopyalanamadı."
                        Toast.makeText(context, "Video okunamadı.", Toast.LENGTH_LONG).show()
                        return@launch
                    }
                    videoFile = dest
                    showVideoChoice = true
                    statusMessage = "Video hazır: deşifre yöntemini seçin."
                } catch (e: Exception) {
                    statusMessage = "Hata: ${e.localizedMessage}"
                    Toast.makeText(context, "Video yüklenemedi: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Yerel video için SRT yükleme (zaman damgaları korunur, sözlük + çeviri uygulanır)
    val videoSrtPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val vf = videoFile
            if (vf == null) {
                Toast.makeText(context, "Önce bir video seçin.", Toast.LENGTH_LONG).show()
                return@let
            }
            scope.launch {
                isVideoProcessing = true
                statusMessage = "SRT okunuyor..."
                try {
                    val raw = withContext(Dispatchers.IO) { SrtService.readSrtFromUri(context, it) }
                    val parsed = SrtService.parseSrt(raw)
                    if (parsed.isEmpty()) {
                        statusMessage = "SRT boş veya okunamadı."
                        Toast.makeText(context, "SRT ayrıştırılamadı. Doğru .srt dosyası seçtiğinizden emin olun.", Toast.LENGTH_LONG).show()
                        isVideoProcessing = false
                        return@launch
                    }
                    val corrected = if (isTranscriptDictEnabled) applyTranscriptDictionary(context, parsed) else parsed
                    val didTranslate = transcribeLanguage == "en" && geminiApiKey.isNotBlank()
                    val finalSegs = if (didTranslate) {
                        statusMessage = "Altyazı Türkçe'ye çevriliyor (${parsed.size} satır)..."
                        translateSegments(context, geminiModel, geminiApiKey, corrected)
                    } else corrected
                    transcriptionSegments = finalSegs
                    audioFile = null
                    knowledgeArchive = emptyList()
                    showVideoPlayer = true
                    statusMessage = "Hazır."
                    val dateStr = java.text.SimpleDateFormat(dateFormat, java.util.Locale.getDefault()).format(java.util.Date())
                    val newItem = HistoryItem(
                        System.currentTimeMillis().toString(), System.currentTimeMillis(),
                        "Video - $dateStr", finalSegs, vf.absolutePath, emptyList()
                    )
                    val newHistory = history + newItem; onHistoryChange(newHistory)
                    withContext(Dispatchers.IO) { saveHistory(context, newHistory) }
                } catch (e: Exception) {
                    statusMessage = "Hata: ${e.localizedMessage}"
                    Toast.makeText(context, "SRT işlenemedi: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                } finally { isVideoProcessing = false }
            }
        }
    }

    // Videodan ses çıkarıp Deepgram ile deşifre etme akışı
    val startVideoDeepgram: () -> Unit = {
        val vf = videoFile
        when {
            deepgramApiKey.isBlank() -> Toast.makeText(context, "Ayarlar'dan Deepgram API Key girin.", Toast.LENGTH_LONG).show()
            vf == null -> Toast.makeText(context, "Önce bir video seçin.", Toast.LENGTH_LONG).show()
            isVideoProcessing -> {}
            else -> {
                scope.launch {
                    isVideoProcessing = true
                    try {
                        statusMessage = "Videodan ses çıkarılıyor..."
                        val recordingsDir = File(context.filesDir, "recordings").apply { if (!exists()) mkdirs() }
                        val audioOut = File(recordingsDir, "video_audio_${System.currentTimeMillis()}.m4a")
                        // Transformer video kanalını atıp sesi AAC/M4A'ya çevirir; başarısız olursa
                        // videoyu DOĞRUDAN Deepgram'a yükleriz (Deepgram mp4 gibi video kaplarını da kabul eder)
                        val uploadFile = try {
                            compressAudio(context, vf, audioOut)
                            if (audioOut.exists() && audioOut.length() > 0L) audioOut else vf
                        } catch (e: Exception) { vf }
                        val langLabel = if (transcribeLanguage == "en") "İngilizce" else "Türkçe"
                        statusMessage = "Deepgram ile deşifre ediliyor ($langLabel)..."
                        val rawRes = transcribeDeepgram(deepgramApiKey, uploadFile, transcribeLanguage)
                        if (rawRes.isEmpty() || rawRes.all { it.text.isBlank() }) {
                            throw Exception("Deepgram boş sonuç döndürdü. Ayarlar'daki deşifre dili şu an '$langLabel' — videonun konuşma diliyle aynı olduğundan emin olun ve tekrar deneyin.")
                        }
                        val correctedRaw = if (isTranscriptDictEnabled) applyTranscriptDictionary(context, rawRes) else rawRes
                        val finalRes = if (transcribeLanguage == "en" && transcribeLanguage == "en" && geminiApiKey.isNotBlank()) {
                            statusMessage = "Türkçe'ye çevriliyor..."
                            translateSegments(context, geminiModel, geminiApiKey, correctedRaw)
                        } else correctedRaw
                        transcriptionSegments = finalRes
                        audioFile = null
                        knowledgeArchive = emptyList()
                        showVideoPlayer = true
                        statusMessage = "Hazır."
                        Toast.makeText(context, "${finalRes.size} satır deşifre edildi.", Toast.LENGTH_LONG).show()
                        val dateStr = java.text.SimpleDateFormat(dateFormat, java.util.Locale.getDefault()).format(java.util.Date())
                        val newItem = HistoryItem(
                            System.currentTimeMillis().toString(), System.currentTimeMillis(),
                            "Video - $dateStr", finalRes, vf.absolutePath, emptyList()
                        )
                        val newHistory = history + newItem; onHistoryChange(newHistory)
                        withContext(Dispatchers.IO) { saveHistory(context, newHistory) }
                    } catch (e: Exception) {
                        statusMessage = "Hata: ${e.localizedMessage}"
                        Toast.makeText(context, "Video deşifre edilemedi: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                    } finally { isVideoProcessing = false }
                }
            }
        }
    }

    val backupCreateLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let {
            scope.launch(Dispatchers.IO) {
                try {
                    withContext(Dispatchers.Main) { statusMessage = "Yedek oluşturuluyor..." }
                    context.contentResolver.openOutputStream(it)?.use { out -> createBackupZip(context, out) }
                    withContext(Dispatchers.Main) { Toast.makeText(context, "Yedek Oluşturuldu", Toast.LENGTH_SHORT).show(); statusMessage = "Yedekleme tamam." }
                } catch (e: Exception) { withContext(Dispatchers.Main) { Toast.makeText(context, "Hata: ${e.localizedMessage}", Toast.LENGTH_SHORT).show() } }
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            scope.launch(Dispatchers.IO) {
                try {
                    withContext(Dispatchers.Main) { statusMessage = "Geri yükleniyor..." }
                    context.contentResolver.openInputStream(it)?.use { inputStream ->
                        AppDatabase.closeDatabase()
                        restoreBackupZip(context, inputStream)
                        val loadedH = loadHistory(context)
                        withContext(Dispatchers.Main) {
                            onHistoryChange(loadedH)
                            Toast.makeText(context, "Geri Yüklendi!", Toast.LENGTH_SHORT).show()
                            statusMessage = "Geri yükleme tamam."
                        }
                    } ?: withContext(Dispatchers.Main) { Toast.makeText(context, "Hata: Dosya açılamadı.", Toast.LENGTH_SHORT).show() }
                } catch (e: Exception) { 
                    Log.e("PathAudioRestore", "Restore error", e)
                    withContext(Dispatchers.Main) { Toast.makeText(context, "Hata: ${e.localizedMessage}", Toast.LENGTH_LONG).show() } 
                }
            }
        }
    }

    // Videolu senkron altyazı ekranı açıksa tüm ekranı o kaplar (film gibi izleme).
    if (showYoutubePlayer && youtubeVideoId != null) {
        YoutubePlayerScreen(
            videoId = youtubeVideoId!!,
            segments = transcriptionSegments,
            needsTranslation = youtubeNeedsTranslation,
            isTranslating = youtubeIsTranslating,
            onTranslateNow = {
                if (geminiApiKey.isBlank()) {
                    Toast.makeText(context, "Çeviri için Ayarlar'dan Gemini API Key girin.", Toast.LENGTH_LONG).show()
                } else if (!youtubeIsTranslating) {
                    scope.launch {
                        youtubeIsTranslating = true
                        try {
                            val translated = translateSegments(context, geminiModel, geminiApiKey, transcriptionSegments)
                            transcriptionSegments = translated
                            // Dürüst kontrol: gerçekten Türkçe oldu mu? (kota/limit hataları sessiz kalabilir)
                            val stillEnglish = looksEnglish(translated)
                            youtubeNeedsTranslation = stillEnglish
                            if (stillEnglish) {
                                Toast.makeText(context, "Çeviri tamamlanamadı — Gemini kota/dakika limiti olabilir. 1-2 dk bekleyip tekrar deneyin.", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "Altyazı Türkçe'ye çevrildi.", Toast.LENGTH_SHORT).show()
                            }
                            // Geçmişteki YouTube kaydını da güncelle: bir daha açıldığında çevrilmiş gelsin
                            val vid = youtubeVideoId
                            if (vid != null) {
                                val updatedHistory = history.map { h -> if (h.audioFilePath == "yt://$vid") h.copy(segments = translated) else h }
                                onHistoryChange(updatedHistory)
                                withContext(Dispatchers.IO) { saveHistory(context, updatedHistory) }
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Çeviri hatası: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        } finally { youtubeIsTranslating = false }
                    }
                }
            },
            isMerging = youtubeIsMerging,
            onMergeNow = {
                if (geminiApiKey.isBlank()) {
                    Toast.makeText(context, "Birleştirme için Ayarlar'dan Gemini API Key girin.", Toast.LENGTH_LONG).show()
                } else if (!youtubeIsMerging && !youtubeIsTranslating) {
                    scope.launch {
                        youtubeIsMerging = true
                        try {
                            val before = transcriptionSegments.size
                            val merged = mergeSegmentsWithGemini(geminiModel, geminiApiKey, transcriptionSegments)
                            transcriptionSegments = merged
                            youtubeNeedsTranslation = looksEnglish(merged)
                            if (merged.size < before) {
                                Toast.makeText(context, "Cümleler birleştirildi: $before parça → ${merged.size} cümle.", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "Birleştirme yapılamadı — Gemini kota/dakika limiti olabilir. 1-2 dk bekleyip tekrar deneyin.", Toast.LENGTH_LONG).show()
                            }
                            // Geçmişteki YouTube kaydını da güncelle: bir daha açıldığında birleşik gelsin
                            val vid = youtubeVideoId
                            if (vid != null && merged.size < before) {
                                val updatedHistory = history.map { h -> if (h.audioFilePath == "yt://$vid") h.copy(segments = merged) else h }
                                onHistoryChange(updatedHistory)
                                withContext(Dispatchers.IO) { saveHistory(context, updatedHistory) }
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Birleştirme hatası: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        } finally { youtubeIsMerging = false }
                    }
                }
            },
            messages = chatMessages,
            isTyping = isAITyping,
            onSendMessage = { query ->
                if (geminiApiKey.isBlank()) { Toast.makeText(context, "Gemini Key eksik!", Toast.LENGTH_SHORT).show() }
                else scope.launch {
                    isAITyping = true; chatMessages.add(ChatMessage(ChatRole.USER, query))
                    try {
                        val response = chatWithGemini(geminiModel, geminiApiKey, transcriptionSegments, chatMessages.toList())
                        chatMessages.add(ChatMessage(ChatRole.ASSISTANT, response))
                    } catch (e: Exception) { chatMessages.add(ChatMessage(ChatRole.SYSTEM, "Hata: ${e.localizedMessage}")) }
                    finally { isAITyping = false }
                }
            },
            onQuickAction = { action ->
                scope.launch {
                    isAITyping = true
                    val prompt = when(action) { "Özetle" -> "Bu ses kaydını kısaca özetle." "Bulgular" -> "Bu kayıttaki tıbbi bulguları listele." "Tanı" -> "Bu kayıttaki olası tanı veya ön tanıları belirt." else -> action }
                    chatMessages.add(ChatMessage(ChatRole.USER, prompt))
                    try {
                        val response = chatWithGemini(geminiModel, geminiApiKey, transcriptionSegments, chatMessages.toList())
                        chatMessages.add(ChatMessage(ChatRole.ASSISTANT, response))
                    } catch (e: Exception) { chatMessages.add(ChatMessage(ChatRole.SYSTEM, "Hata: ${e.localizedMessage}")) }
                    finally { isAITyping = false }
                }
            },
            onAddToNote = { answerText ->
                val ds = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                quickAddNote(context, "AI Sohbet - $ds", answerText, "AI Notları")
                Toast.makeText(context, "Notlar > AI Notları klasörüne kaydedildi.", Toast.LENGTH_SHORT).show()
            },
            onBack = { showYoutubePlayer = false }
        )
        return
    }

    // Yerel video oynatıcı ekranı açıksa tüm ekranı o kaplar (gömülü oynatıcı + senkron transkript)
    if (showVideoPlayer && videoFile != null) {
        VideoPlayerScreen(
            videoPath = videoFile!!.absolutePath,
            segments = transcriptionSegments,
            isMerging = videoIsMerging,
            isTranslating = videoIsTranslating,
            onMergeNow = {
                if (geminiApiKey.isBlank()) {
                    Toast.makeText(context, "Birleştirme için Ayarlar'dan Gemini API Key girin.", Toast.LENGTH_LONG).show()
                } else if (!videoIsMerging && !videoIsTranslating) {
                    scope.launch {
                        videoIsMerging = true
                        try {
                            val before = transcriptionSegments.size
                            val merged = mergeSegmentsWithGemini(geminiModel, geminiApiKey, transcriptionSegments)
                            transcriptionSegments = merged
                            if (merged.size < before) {
                                Toast.makeText(context, "Cümleler birleştirildi: $before parça → ${merged.size} cümle.", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "Birleştirme yapılamadı — Gemini kota/dakika limiti olabilir. 1-2 dk bekleyip tekrar deneyin.", Toast.LENGTH_LONG).show()
                            }
                            // Geçmişteki video kaydını da güncelle: bir daha açıldığında birleşik gelsin
                            val vp = videoFile?.absolutePath
                            if (vp != null && merged.size < before) {
                                val updatedHistory = history.map { h -> if (h.audioFilePath == vp) h.copy(segments = merged) else h }
                                onHistoryChange(updatedHistory)
                                withContext(Dispatchers.IO) { saveHistory(context, updatedHistory) }
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Birleştirme hatası: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        } finally { videoIsMerging = false }
                    }
                }
            },
            onTranslateNow = {
                if (geminiApiKey.isBlank()) {
                    Toast.makeText(context, "Çeviri için Ayarlar'dan Gemini API Key girin.", Toast.LENGTH_LONG).show()
                } else if (!videoIsTranslating && !videoIsMerging) {
                    scope.launch {
                        videoIsTranslating = true
                        try {
                            val translated = translateSegments(context, geminiModel, geminiApiKey, transcriptionSegments)
                            transcriptionSegments = translated
                            val stillEnglish = looksEnglish(translated)
                            if (stillEnglish) {
                                Toast.makeText(context, "Çeviri tamamlanamadı — Gemini kota/dakika limiti olabilir. 1-2 dk bekleyip tekrar deneyin.", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "Altyazı Türkçe'ye çevrildi.", Toast.LENGTH_SHORT).show()
                            }
                            // Geçmişteki video kaydını da güncelle: bir daha açıldığında çevrilmiş gelsin
                            val vp = videoFile?.absolutePath
                            if (vp != null && !stillEnglish) {
                                val updatedHistory = history.map { h -> if (h.audioFilePath == vp) h.copy(segments = translated) else h }
                                onHistoryChange(updatedHistory)
                                withContext(Dispatchers.IO) { saveHistory(context, updatedHistory) }
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Çeviri hatası: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        } finally { videoIsTranslating = false }
                    }
                }
            },
            messages = chatMessages,
            isTyping = isAITyping,
            onSendMessage = { query ->
                if (geminiApiKey.isBlank()) { Toast.makeText(context, "Gemini Key eksik!", Toast.LENGTH_SHORT).show() }
                else scope.launch {
                    isAITyping = true; chatMessages.add(ChatMessage(ChatRole.USER, query))
                    try {
                        val response = chatWithGemini(geminiModel, geminiApiKey, transcriptionSegments, chatMessages.toList())
                        chatMessages.add(ChatMessage(ChatRole.ASSISTANT, response))
                    } catch (e: Exception) { chatMessages.add(ChatMessage(ChatRole.SYSTEM, "Hata: ${e.localizedMessage}")) }
                    finally { isAITyping = false }
                }
            },
            onQuickAction = { action ->
                scope.launch {
                    isAITyping = true
                    val prompt = when(action) { "Özetle" -> "Bu ses kaydını kısaca özetle." "Bulgular" -> "Bu kayıttaki tıbbi bulguları listele." "Tanı" -> "Bu kayıttaki olası tanı veya ön tanıları belirt." else -> action }
                    chatMessages.add(ChatMessage(ChatRole.USER, prompt))
                    try {
                        val response = chatWithGemini(geminiModel, geminiApiKey, transcriptionSegments, chatMessages.toList())
                        chatMessages.add(ChatMessage(ChatRole.ASSISTANT, response))
                    } catch (e: Exception) { chatMessages.add(ChatMessage(ChatRole.SYSTEM, "Hata: ${e.localizedMessage}")) }
                    finally { isAITyping = false }
                }
            },
            onAddNoteFromAI = { answerText ->
                val ds = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                quickAddNote(context, "AI Sohbet - $ds", answerText, "AI Notları")
                Toast.makeText(context, "Notlar > AI Notları klasörüne kaydedildi.", Toast.LENGTH_SHORT).show()
            },
            onBack = { showVideoPlayer = false }
        )
        return
    }

    // Video deşifre yöntemi seçimi: Deepgram mı, hazır SRT mi?
    if (showVideoChoice && videoFile != null) {
        AlertDialog(
            onDismissRequest = { showVideoChoice = false },
            title = { Text("Video Deşifre Yöntemi") },
            text = { Text("Videodaki konuşma nasıl transkripte dönüşsün?\n\n• Deepgram: videodan ses çıkarılır ve otomatik deşifre edilir (API anahtarı gerekir).\n• SRT Yükle: elindeki hazır altyazı/transkript dosyasını kullanırsın.") },
            confirmButton = {
                TextButton(onClick = { showVideoChoice = false; startVideoDeepgram() }) {
                    Text("Deepgram ile Deşifre", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showVideoChoice = false
                    videoSrtPickerLauncher.launch(arrayOf("application/x-subrip", "application/octet-stream", "text/plain", "*/*"))
                }) { Text("SRT Yükle") }
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.GraphicEq, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text("PathAudio", fontWeight = FontWeight.Bold) } },
                actions = {
                    if (currentTab == 0 && transcriptionSegments.isNotEmpty()) {
                        IconButton(onClick = { shareText(context, transcriptionSegments.joinToString("\n") { "${it.timestampText} ${it.text}" }) }) { Icon(Icons.Default.Share, "Paylaş") }
                        IconButton(onClick = {
                            if (geminiApiKey.isBlank()) {
                                Toast.makeText(context, "Gemini Key eksik!", Toast.LENGTH_LONG).show()
                            } else scope.launch {
                                statusMessage = "Analiz yapılıyor..."
                                try {
                                    aiSummary = summarizeTranscription(geminiModel, geminiApiKey, transcriptionSegments)
                                    showSummaryDialog = true
                                    statusMessage = "Hazır."
                                } catch (e: Exception) { statusMessage = "Hata: ${e.localizedMessage}" }
                            }
                        }) { Icon(Icons.Default.AutoAwesome, "AI Özet") }
                    }
                }
            )
        },
        bottomBar = {
            Column {
                if (audioFile != null && currentTab == 0) PlayerUI(exoPlayer, currentPosition, totalDuration, playbackSpeed, isPlaying, waveformAmplitudes) { showSpeedDialog = true }
                if (activity?.adsReady == true) BottomBannerAd()
                NavigationBar(containerColor = Color.Transparent) {
                    NavigationBarItem(selected = currentTab == 0, onClick = { currentTab = 0 }, icon = { Icon(Icons.Default.Mic, null) }, label = { Text("Transkript") })
                    NavigationBarItem(selected = currentTab == 3, onClick = { currentTab = 3 }, icon = { Icon(Icons.Default.EditNote, null) }, label = { Text("Notlar") })
                    NavigationBarItem(selected = currentTab == 1, onClick = { currentTab = 1 }, icon = { Icon(Icons.Default.History, null) }, label = { Text("Geçmiş") })
                    NavigationBarItem(selected = currentTab == 2, onClick = { currentTab = 2 }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Ayarlar") })
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding).imePadding().fillMaxSize()) {
            when (currentTab) {
                0 -> TranscribeTab(
                    audioFile, transcriptionSegments, searchQuery, { searchQuery = it },
                    isTranscribing, isCompressing, transcriptionProgress, statusMessage, currentPosition, listState,
                    themeSelection, 0, knowledgeArchive,
                    messages = chatMessages, isTyping = isAITyping,
                    isAutoScrollEnabled = isAutoScrollEnabled, onAutoScrollChange = { isAutoScrollEnabled = it },
                    youtubeLink = youtubeLink,
                    onYoutubeLinkChange = { youtubeLink = it; youtubeVideoId = SrtService.extractVideoId(it) },
                    isSrtProcessing = isSrtProcessing,
                    hasVideoId = (youtubeVideoId != null),
                    hasYoutubeResult = (youtubeVideoId != null && transcriptionSegments.isNotEmpty() && audioFile == null),
                    onOpenDownSub = {
                        val openSubtitleSource = {
                            val vid = SrtService.extractVideoId(youtubeLink)
                            if (vid == null) { Toast.makeText(context, "Geçerli bir YouTube linki yapıştırın.", Toast.LENGTH_LONG).show() }
                            else {
                                youtubeVideoId = vid
                                val ok = SrtService.openSubtitleTo(context, youtubeLink)
                                if (!ok) Toast.makeText(context, "Tarayıcı açılamadı.", Toast.LENGTH_LONG).show()
                            }
                        }
                        if (youtubeVideoId != null) activity?.showAdAtNaturalBreak(openSubtitleSource) ?: openSubtitleSource() else openSubtitleSource()
                    },
                    onOpenAltCaption = { src ->
                        val openSubtitleSource = {
                            val vid = SrtService.extractVideoId(youtubeLink)
                            if (vid == null) { Toast.makeText(context, "Geçerli bir YouTube linki yapıştırın.", Toast.LENGTH_LONG).show() }
                            else {
                                youtubeVideoId = vid
                                val msg = SrtService.openAltCaptionSource(context, src, youtubeLink)
                                if (msg != null) Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                        if (youtubeVideoId != null) activity?.showAdAtNaturalBreak(openSubtitleSource) ?: openSubtitleSource() else openSubtitleSource()
                    },
                    onPickSrt = { srtPickerLauncher.launch(arrayOf("application/x-subrip", "application/octet-stream", "text/plain", "*/*")) },
                    onShowPlayer = { if (youtubeVideoId != null && transcriptionSegments.isNotEmpty()) showYoutubePlayer = true },
                    onFilePick = { audioPickerLauncher.launch("audio/*") },
                    onVideoPick = { if (!isVideoProcessing) videoPickerLauncher.launch("video/*") },
                    isVideoProcessing = isVideoProcessing,
                    onKnowledgeEntryClick = { viewingKnowledgeEntry = it },
                    onAddNoteFromAI = { answerText ->
                        val ds = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                        quickAddNote(context, "AI Sohbet - $ds", answerText, "AI Notları")
                        Toast.makeText(context, "Notlar > AI Notları klasörüne kaydedildi.", Toast.LENGTH_SHORT).show()
                    },
                    onReset = { 
                        compressionJob?.cancel()
                        audioFile = null; transcriptionSegments = emptyList(); statusMessage = ""; knowledgeArchive = emptyList(); waveformAmplitudes = emptyList(); chatMessages.clear(); isAutoScrollEnabled = true; isCompressing = false; exoPlayer.stop()
                        youtubeLink = ""; youtubeVideoId = null; showYoutubePlayer = false; isSrtProcessing = false
                    },
                    onTranscribe = {
                        if (deepgramApiKey.isBlank()) { statusMessage = "API Key eksik!"; return@TranscribeTab }
                        val startTranscription = {
                            scope.launch {
                            isTranscribing = true; transcriptionProgress = 0f; statusMessage = "Deşifre ediliyor..."
                            val progressJob = launch {
                                var sim = 0f
                                while (isTranscribing) { if (sim < 0.7f) sim += 0.05f else if (sim < 0.95f) sim += 0.01f; transcriptionProgress = sim; delay(1000) }
                            }
                            try {
                                val rawRes = transcribeDeepgram(deepgramApiKey, audioFile!!, transcribeLanguage)
                                // Apply dictionary BEFORE Gemini translation
                                val correctedRaw = if (isTranscriptDictEnabled) applyTranscriptDictionary(context, rawRes) else rawRes
                                val finalRes = if (transcribeLanguage == "en" && transcribeLanguage == "en" && geminiApiKey.isNotBlank()) {
                                    statusMessage = "Çevriliyor..."; translateSegments(context, geminiModel, geminiApiKey, correctedRaw)
                                } else correctedRaw
                                
                                transcriptionSegments = finalRes; transcriptionProgress = 1f; statusMessage = "Analiz ediliyor..."
                                val extr = if (geminiApiKey.isNotBlank()) extractKnowledgeArchive(geminiModel, geminiApiKey, finalRes) else emptyList()
                                knowledgeArchive = extr; statusMessage = "Tamamlandı. Kaydediliyor..."
                                val dateStr = java.text.SimpleDateFormat(dateFormat, java.util.Locale.getDefault()).format(java.util.Date())
                                val newItem = HistoryItem(System.currentTimeMillis().toString(), System.currentTimeMillis(), "Kayıt - $dateStr", finalRes, audioFile?.absolutePath, extr)
                                val newHistory = history + newItem; onHistoryChange(newHistory)
                                withContext(Dispatchers.IO) { saveHistory(context, newHistory) }
                                statusMessage = "İşlem Tamamlandı."
                            } catch (e: Exception) { statusMessage = "Hata: ${e.localizedMessage}" }
                                finally { progressJob.cancel(); isTranscribing = false }
                            }
                        }
                        activity?.showAdAtNaturalBreak { startTranscription() } ?: startTranscription()
                    },
                    onSegmentClick = { exoPlayer.seekTo(it.startTimeMs); currentPosition = it.startTimeMs; exoPlayer.play() },
                    onSegmentLongClick = { editingSegment = it },
                    onAddToDictionary = { selectedTextForDictionary = it; showDictionaryDialog = true },
                    onSendMessage = { query ->
                        if (geminiApiKey.isBlank()) { Toast.makeText(context, "Gemini Key eksik!", Toast.LENGTH_SHORT).show() }
                        else scope.launch {
                            isAITyping = true; chatMessages.add(ChatMessage(ChatRole.USER, query))
                            try {
                                // Apply dictionary to entire transcript context before chat
                                val contextSegments = if (isTranscriptDictEnabled) applyTranscriptDictionary(context, transcriptionSegments) else transcriptionSegments
                                val response = chatWithGemini(geminiModel, geminiApiKey, contextSegments, chatMessages.toList())
                                chatMessages.add(ChatMessage(ChatRole.ASSISTANT, response))
                            } catch (e: Exception) { chatMessages.add(ChatMessage(ChatRole.SYSTEM, "Hata: ${e.localizedMessage}")) }
                            finally { isAITyping = false }
                        }
                    },
                    onQuickAction = { action ->
                        scope.launch {
                            isAITyping = true
                            val prompt = when(action) { "Özetle" -> "Bu ses kaydını kısaca özetle." "Bulgular" -> "Bu kayıttaki tıbbi bulguları listele." "Tanı" -> "Bu kayıttaki olası tanı veya ön tanıları belirt." else -> action }
                            chatMessages.add(ChatMessage(ChatRole.USER, prompt))
                            try {
                                val contextSegments = if (isTranscriptDictEnabled) applyTranscriptDictionary(context, transcriptionSegments) else transcriptionSegments
                                val response = chatWithGemini(geminiModel, geminiApiKey, contextSegments, chatMessages.toList())
                                chatMessages.add(ChatMessage(ChatRole.ASSISTANT, response))
                            } catch (e: Exception) { chatMessages.add(ChatMessage(ChatRole.SYSTEM, "Hata: ${e.localizedMessage}")) }
                            finally { isAITyping = false }
                        }
                    },
                    isVerifyingAudio = isVerifyingAudio,
                    onVerifyAudio = {
                        val af = audioFile
                        when {
                            geminiApiKey.isBlank() -> statusMessage = "Ayarlar'dan Gemini API Key girin."
                            af == null -> statusMessage = "Sesli kontrol yalnızca ses dosyası kayıtlarında çalışır."
                            transcriptionSegments.isEmpty() -> statusMessage = "Önce deşifre yapın."
                            isVerifyingAudio -> {}
                            else -> scope.launch {
                                isVerifyingAudio = true
                                try {
                                    val (fixed, dictAdded, partialErr) = verifyTranscriptWithAudio(context, geminiModel, geminiApiKey, af, transcriptionSegments) { p -> statusMessage = p }
                                    transcriptionSegments = fixed
                                    // KALICILIK: düzeltmeleri geçmişteki kayda da yaz — uygulama kapatılıp
                                    // açıldığında veya kayıt geçmişten tekrar seçildiğinde eski hâline dönmesin.
                                    val updatedHistory = history.map { h -> if (h.audioFilePath == af.absolutePath) h.copy(segments = fixed) else h }
                                    if (updatedHistory != history) {
                                        onHistoryChange(updatedHistory)
                                        withContext(Dispatchers.IO) { saveHistory(context, updatedHistory) }
                                    }
                                    val extra = if (dictAdded > 0) " $dictAdded terim sözlüğe eklendi." else ""
                                    if (partialErr == null) {
                                        statusMessage = "Sesle kontrol tamamlandı."
                                        android.widget.Toast.makeText(context, "Ses kontrolü tamam — deşifre güncellendi.$extra", android.widget.Toast.LENGTH_LONG).show()
                                    } else {
                                        statusMessage = "Kısmi kontrol: $partialErr"
                                        android.widget.Toast.makeText(context, "Kontrol kısmen tamamlandı. $partialErr$extra", android.widget.Toast.LENGTH_LONG).show()
                                    }
                                } catch (e: Exception) {
                                    statusMessage = "Sesli kontrol başarısız: ${e.localizedMessage}"
                                    android.widget.Toast.makeText(context, "Sesli kontrol başarısız: ${e.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
                                } finally { isVerifyingAudio = false }
                            }
                        }
                    }
                )
                1 -> HistoryTab(history, dateFormat, onDelete = { item ->
                    val newH = history.filter { it.id != item.id }
                    scope.launch(Dispatchers.IO) { deleteHistoryItem(context, item.id); item.audioFilePath?.let { File(it).apply { if (exists()) delete() } } }
                    onHistoryChange(newH)
                }, onRename = { item, newName ->
                    val newH = history.map { if (it.id == item.id) it.copy(fileName = newName) else it }
                    onHistoryChange(newH)
                    scope.launch(Dispatchers.IO) { saveHistory(context, newH) }
                }, onSelect = { item ->
                    aiSummary = ""; chatMessages.clear()
                    val path = item.audioFilePath
                    transcriptionSegments = item.segments; knowledgeArchive = item.knowledgeArchive
                    if (path != null && path.startsWith("yt://")) {
                        // YouTube geçmiş kaydı: video kimliğini çöz, videolu altyazı ekranını aç
                        audioFile = null
                        youtubeVideoId = path.removePrefix("yt://")
                        youtubeLink = "https://youtu.be/${youtubeVideoId}"
                        // Geçmiş kayıt İngilizce kalmış olabilir: içeriğe bakıp toplu çeviri butonunu ona göre göster
                        youtubeNeedsTranslation = looksEnglish(item.segments)
                        showYoutubePlayer = true
                    } else if (path != null && path.contains("/videos/")) {
                        // Yerel video kaydı: gömülü video oynatıcı + senkron transkript ekranını aç
                        val vf = File(path)
                        if (vf.exists()) {
                            audioFile = null; videoFile = vf; showVideoPlayer = true
                        } else { audioFile = null; Toast.makeText(context, "Video dosyası bulunamadı.", Toast.LENGTH_SHORT).show() }
                    } else if (path != null) {
                        val file = File(path)
                        if (file.exists()) {
                            audioFile = file; waveformAmplitudes = generateAmplitudesForFile(path); exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file))); exoPlayer.prepare()
                        } else { audioFile = null; Toast.makeText(context, "Ses yok.", Toast.LENGTH_SHORT).show() }
                    } else {
                        audioFile = null
                    }
                    // Video/YouTube kayıtları kendi ekranında açılır: oradan geri çıkınca Geçmiş'te kal.
                    // Transkript yine de Transkript sekmesine yüklenir (kelime ekleme / AI sohbet için hazır).
                    val opensOwnScreen = path != null && (path.startsWith("yt://") || path.contains("/videos/"))
                    if (!opensOwnScreen) currentTab = 0
                    statusMessage = "Yüklendi."
                })
                2 -> SettingsTab(
                    dk = deepgramApiKey, onDK = onApiKeyChange, gk = geminiApiKey, onGK = onGeminiKeyChange,
                    gm = geminiModel, onGM = onGeminiModelChange,
                    ts = themeSelection, onTS = onThemeChange, fsm = 1.0f, onFSM = {}, 
                    df = dateFormat, onDF = onDateFormatChange, lang = transcribeLanguage, onLang = onTranscribeLanguageChange,
                    isTranscriptDictEnabled = isTranscriptDictEnabled, onTranscriptDictToggle = onTranscriptDictToggle,
                    isTranslateDictEnabled = isTranslateDictEnabled, onTranslateDictToggle = onTranslateDictToggle,
                    bs = 0, onBS = {},
                    acc = false, onAC = {}, uiScale = uiScale, onUIScale = onUIScaleChange,
                    onB = { backupCreateLauncher.launch("PathAudio_Backup_${System.currentTimeMillis()}.zip") },
                    onR = { backupRestoreLauncher.launch(arrayOf("application/zip")) },
                    privacyOptionsRequired = activity?.privacyOptionsRequired == true,
                    onOpenPrivacyOptions = { activity?.showPrivacyOptions() }
                )
                3 -> NotesScreen(dateFormat = dateFormat, geminiApiKey = geminiApiKey, geminiModel = geminiModel)
            }
        }
    }

    if (showDictionaryDialog) {
        AddDictionaryDialog(wrongWord = selectedTextForDictionary, onConfirm = { wrong, right ->
            val p = context.getSharedPreferences("MedicalDictionaryTranscript", Context.MODE_PRIVATE)
            val d = JSONObject(p.getString("dictionary_entries", "{}") ?: "{}")
            d.put(wrong.trim(), right.trim()); p.edit().putString("dictionary_entries", d.toString()).apply()
            showDictionaryDialog = false; Toast.makeText(context, "Sözlüğe eklendi.", Toast.LENGTH_SHORT).show()
        }, onDismiss = { showDictionaryDialog = false })
    }
    
    if (editingSegment != null) {
        EditSegmentDialog(
            seg = editingSegment!!,
            onConfirm = { updated ->
                transcriptionSegments = transcriptionSegments.map { if (it.startTimeMs == editingSegment!!.startTimeMs) it.copy(text = updated) else it }
                editingSegment = null
            },
            onAddToDict = {
                selectedTextForDictionary = it
                showDictionaryDialog = true
                editingSegment = null
            },
            onDismiss = { editingSegment = null }
        )
    }
    if (showSummaryDialog) SummaryDialog(aiSummary, onDismiss = { showSummaryDialog = false }, onShare = { shareText(context, aiSummary) }, onAddToNote = {
        val ds = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
        quickAddNote(context, "AI Özet - $ds", aiSummary, "AI Notları")
        Toast.makeText(context, "Notlar > AI Notları klasörüne kaydedildi.", Toast.LENGTH_SHORT).show()
    })
    if (showSpeedDialog) SpeedSelectorDialog(playbackSpeed, onSpeedChange = { playbackSpeed = it; exoPlayer.setPlaybackSpeed(it) }, onDismiss = { showSpeedDialog = false })

    viewingKnowledgeEntry?.let { entry ->
        KnowledgeDetailDialog(entry = entry, onDismiss = { viewingKnowledgeEntry = null })
    }
}

@Composable
fun KnowledgeDetailDialog(entry: KnowledgeEntry, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.systemOrOrgan, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Tanı / Ön Tanı:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(entry.diagnosis, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                Text("Bulgular ve Özellikler:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(entry.findings, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Kapat") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TranscribeTab(
    audioFile: File?, segments: List<TranscriptionSegment>, searchQuery: String, onSearchQueryChange: (String) -> Unit,
    isTranscribing: Boolean, isCompressing: Boolean, progress: Float, status: String, currentPosition: Long, listState: androidx.compose.foundation.lazy.LazyListState,
    themeSelection: Int, backgroundSelection: Int, knowledgeArchive: List<KnowledgeEntry>,
    messages: List<ChatMessage>, isTyping: Boolean,
    isAutoScrollEnabled: Boolean, onAutoScrollChange: (Boolean) -> Unit,
    youtubeLink: String, onYoutubeLinkChange: (String) -> Unit,
    isSrtProcessing: Boolean, hasVideoId: Boolean, hasYoutubeResult: Boolean,
    onOpenDownSub: () -> Unit, onOpenAltCaption: (SrtService.CaptionSource) -> Unit, onPickSrt: () -> Unit, onShowPlayer: () -> Unit,
    onFilePick: () -> Unit, onVideoPick: () -> Unit, onReset: () -> Unit,
    onTranscribe: () -> Unit, onSegmentClick: (TranscriptionSegment) -> Unit, onSegmentLongClick: (TranscriptionSegment) -> Unit,
    onAddToDictionary: (String) -> Unit, onSendMessage: (String) -> Unit, onQuickAction: (String) -> Unit,
    isVerifyingAudio: Boolean = false, onVerifyAudio: () -> Unit = {},
    isVideoProcessing: Boolean = false,
    onKnowledgeEntryClick: (KnowledgeEntry) -> Unit = {},
    onAddNoteFromAI: (String) -> Unit = {}
) {
    var showAIPanel by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val filtered = remember(segments, searchQuery) { if (searchQuery.isBlank()) segments else segments.filter { it.text.contains(searchQuery, true) || it.speaker.contains(searchQuery, true) } }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            if (audioFile == null && segments.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                    Card(Modifier.padding(24.dp).widthIn(max = 620.dp), shape = RoundedCornerShape(32.dp), elevation = CardDefaults.cardElevation(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Column(Modifier.padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (isCompressing) {
                                LinearProgressIndicator(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)))
                                Spacer(Modifier.height(24.dp))
                                Text("🔬 Optimize Ediliyor...", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                                if (status.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(status, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.bodySmall) }
                            } else {
                                Surface(modifier = Modifier.size(88.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)) { Icon(Icons.Default.GraphicEq, null, Modifier.padding(22.dp).size(44.dp), tint = MaterialTheme.colorScheme.primary) }
                                Spacer(Modifier.height(20.dp)); Text("Analize Başla", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                Text("Deşifre etmek için bir ses dosyası yükleyin", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 4.dp))

                                Spacer(Modifier.height(28.dp))
                                Button(onClick = onFilePick, modifier = Modifier.height(60.dp).fillMaxWidth(), shape = RoundedCornerShape(20.dp)) { Icon(Icons.Default.AudioFile, null); Spacer(Modifier.width(12.dp)); Text("Ses Dosyası Seç", fontSize = 17.sp, fontWeight = FontWeight.Bold) }

                                Spacer(Modifier.height(16.dp))
                                Text("MP3, M4A, WAV, AAC, OGG, FLAC ve diğer ses formatları desteklenir. Büyük dosyalar otomatik olarak sıkıştırılır.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)

                                // ---- Yerel video (toplantı/ders kaydı) ----
                                Spacer(Modifier.height(16.dp))
                                OutlinedButton(onClick = onVideoPick, modifier = Modifier.height(56.dp).fillMaxWidth(), shape = RoundedCornerShape(20.dp)) { Icon(Icons.Default.VideoFile, null); Spacer(Modifier.width(12.dp)); Text("Video Seç (Toplantı/Ders)", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                                Spacer(Modifier.height(8.dp))
                                Text("Videodan ses çıkarılıp Deepgram ile deşifre edilir veya hazır SRT yüklersiniz. Video, uygulama içindeki oynatıcıda senkron transkriptle oynar.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)
                                if (isVideoProcessing) {
                                    Spacer(Modifier.height(12.dp))
                                    LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                                    if (status.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(status, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold) }
                                }

                                // ---- YouTube + SRT ("B yolu") ----
                                Spacer(Modifier.height(28.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Spacer(Modifier.height(24.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text("YouTube Videosu (Altyazılı)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text("Videoyu izlerken senkron Türkçe altyazı. Önce videonun İngilizce altyazısını (.srt) indirin.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)

                                Spacer(Modifier.height(16.dp))
                                OutlinedTextField(
                                    value = youtubeLink, onValueChange = onYoutubeLinkChange,
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("YouTube linkini yapıştırın") },
                                    leadingIcon = { Icon(Icons.Default.Link, null) },
                                    trailingIcon = { if (hasVideoId) Icon(Icons.Default.CheckCircle, "Geçerli", tint = MaterialTheme.colorScheme.primary) },
                                    shape = RoundedCornerShape(16.dp), singleLine = true,
                                    supportingText = { if (youtubeLink.isNotBlank() && !hasVideoId) Text("Link tanınamadı", color = MaterialTheme.colorScheme.error) }
                                )

                                Spacer(Modifier.height(12.dp))
                                Text("1. Adım: İngilizce altyazıyı indirin", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
                                Spacer(Modifier.height(6.dp))
                                OutlinedButton(onClick = onOpenDownSub, enabled = hasVideoId, modifier = Modifier.height(52.dp).fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                                    Icon(Icons.Default.Download, null); Spacer(Modifier.width(10.dp)); Text("DownSub'da Aç (subtitle.to)", fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text("Açılan sayfada İngilizce (SRT) dosyasını indirin, sonra bu uygulamaya dönün.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)

                                // DownSub otomatik altyazıyı göremezse: alternatif kaynaklar
                                Spacer(Modifier.height(10.dp))
                                Text("Altyazı çıkmadı mı? (otomatik altyazı için) Alternatif dene:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.align(Alignment.Start))
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SrtService.altCaptionSources().forEach { src ->
                                        OutlinedButton(
                                            onClick = { onOpenAltCaption(src) },
                                            enabled = hasVideoId,
                                            modifier = Modifier.weight(1f).height(44.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp)
                                        ) {
                                            Text(src.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text("Not: NoteGPT/Seekin açılınca video linki panoya kopyalanır; sayfaya yapıştırıp SRT indirin.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)

                                Spacer(Modifier.height(16.dp))
                                Text("2. Adım: İndirdiğiniz .srt dosyasını seçin", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
                                Spacer(Modifier.height(6.dp))
                                Button(onClick = onPickSrt, enabled = hasVideoId && !isSrtProcessing, modifier = Modifier.height(56.dp).fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                                    if (isSrtProcessing) { CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)); Text(status.ifBlank { "İşleniyor..." }, fontWeight = FontWeight.Bold) }
                                    else { Icon(Icons.Default.Subtitles, null); Spacer(Modifier.width(10.dp)); Text("SRT'yi Seç ve Çevir", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                                }
                                if (hasYoutubeResult) {
                                    Spacer(Modifier.height(12.dp))
                                    FilledTonalButton(onClick = onShowPlayer, modifier = Modifier.height(52.dp).fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                                        Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(10.dp)); Text("Videolu Altyazıyı Aç", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (segments.isEmpty()) {
                    Card(Modifier.fillMaxWidth().padding(vertical = 24.dp).widthIn(max = 800.dp).align(Alignment.CenterHorizontally), shape = RoundedCornerShape(28.dp), elevation = CardDefaults.cardElevation(6.dp)) {
                        Column(Modifier.padding(32.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Dosya Hazır", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Row { IconButton(onClick = onReset) { Icon(Icons.Default.Refresh, "Sıfırla", tint = MaterialTheme.colorScheme.error) }; IconButton(onClick = onFilePick) { Icon(Icons.Default.SwapHoriz, "Değiştir", tint = MaterialTheme.colorScheme.primary) } }
                            }
                            Text(status, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary); Spacer(Modifier.height(32.dp))
                            Button(onClick = onTranscribe, enabled = !isTranscribing, modifier = Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(24.dp)) {
                                if (isTranscribing) { Column(horizontalAlignment = Alignment.CenterHorizontally) { LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)), color = Color.White, trackColor = Color.White.copy(0.3f)); Text("Deşifre Ediliyor... %${(progress * 100).toInt()}", fontWeight = FontWeight.Bold) } }
                                else { Icon(Icons.Default.AutoFixHigh, null); Spacer(Modifier.width(12.dp)); Text("Deşifreyi Başlat", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold) }
                            }
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).widthIn(max = 800.dp).align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = searchQuery, onValueChange = onSearchQueryChange, modifier = Modifier.weight(1f), placeholder = { Text("Ses kaydında arayın...") }, leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(24.dp), singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant))
                        Spacer(Modifier.width(12.dp)); IconButton(onClick = { showAIPanel = !showAIPanel }, modifier = Modifier.size(56.dp).background(if(showAIPanel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(20.dp))) { Icon(Icons.Default.SmartToy, "AI Asistan", tint = if(showAIPanel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(28.dp)) }
                        Spacer(Modifier.width(8.dp)); IconButton(onClick = onReset, modifier = Modifier.size(56.dp)) { Icon(Icons.Default.Refresh, "Yeni", tint = MaterialTheme.colorScheme.error) }
                    }
                    // Sesle deşifre kontrolü — sadece ses dosyası kaynağında (YouTube kayıtlarında ses yok)
                    if (audioFile != null) {
                        FilledTonalButton(
                            onClick = onVerifyAudio,
                            enabled = !isVerifyingAudio,
                            modifier = Modifier.fillMaxWidth().widthIn(max = 800.dp).align(Alignment.CenterHorizontally).height(50.dp).padding(bottom = 8.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                        ) {
                            if (isVerifyingAudio) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onTertiaryContainer); Spacer(Modifier.width(10.dp)); Text("Ses dinleniyor, kontrol ediliyor...", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer) }
                            else { Icon(Icons.Default.GraphicEq, null, tint = MaterialTheme.colorScheme.onTertiaryContainer); Spacer(Modifier.width(10.dp)); Text("Sesle Kontrol Et ve Düzelt (Gemini)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer) }
                        }
                    }
                    if (knowledgeArchive.isNotEmpty()) {
                        Text("💡 Akıllı Analiz", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 12.dp, start = 4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 20.dp)) { items(knowledgeArchive) { entry -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)), shape = RoundedCornerShape(20.dp), modifier = Modifier.width(220.dp)) { Column(Modifier.padding(16.dp)) { Text(entry.systemOrOrgan, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer); Text(entry.diagnosis, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall); Spacer(Modifier.height(12.dp)); Button(onClick = { onKnowledgeEntryClick(entry) }, modifier = Modifier.height(36.dp).fillMaxWidth(), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(0.dp)) { Text("Detay Gör", fontSize = 11.sp) } } } } }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(modifier = Modifier.fillMaxSize().widthIn(max = 1000.dp).align(Alignment.Center), state = listState, verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                        items(filtered) { segment ->
                            val active = remember(currentPosition, segments) { val idx = segments.indexOf(segment); if (idx == -1) false else { val next = if (idx == segments.size - 1) Long.MAX_VALUE else segments[idx + 1].startTimeMs; currentPosition >= segment.startTimeMs && currentPosition < next } }
                            Surface(modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { onSegmentClick(segment); onAutoScrollChange(true) }, onLongClick = { onSegmentLongClick(segment) }), shape = RoundedCornerShape(24.dp), color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f), border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null, tonalElevation = if (active) 8.dp else 0.dp) {
                                Column(Modifier.padding(20.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(8.dp)) { Text(segment.timestampText, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer) }
                                        Spacer(Modifier.width(12.dp)); Text(segment.speaker, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary)
                                        if (active) {
                                            Spacer(Modifier.width(10.dp))
                                            Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(6.dp)) {
                                                Row(Modifier.padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Default.PlayArrow, null, Modifier.size(11.dp), tint = MaterialTheme.colorScheme.onPrimary)
                                                    Text("BURADAYIM", fontSize = 8.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimary)
                                                }
                                            }
                                        }
                                        Spacer(Modifier.weight(1f)); IconButton(onClick = { onAddToDictionary("") }, modifier = Modifier.size(24.dp)) { Icon(Icons.AutoMirrored.Filled.MenuBook, "Sözlüğe Ekle", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline) }
                                    }
                                    Spacer(Modifier.height(12.dp)); androidx.compose.foundation.text.selection.SelectionContainer { Text(segment.text, color = LocalContentColor.current, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 24.sp), fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal) }
                                }
                            }
                        }
                    }
                    if (!isAutoScrollEnabled && segments.isNotEmpty()) { ExtendedFloatingActionButton(onClick = { onAutoScrollChange(true); scope.launch { val activeIndex = segments.indexOfLast { it.startTimeMs <= currentPosition }; if (activeIndex >= 0) listState.animateScrollToItem(activeIndex) } }, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).zIndex(5f), containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, shape = RoundedCornerShape(20.dp), elevation = FloatingActionButtonDefaults.elevation(8.dp)) { Icon(Icons.Default.KeyboardArrowDown, null); Spacer(Modifier.width(8.dp)); Text("Sesi Takip Et") } }
                }
            }
        }
        // AI paneli: Aşağı doğru açılır, kapanırken YUKARI DOĞRU toplanır (açılışın
        // tam tersi hareketi). "Kapat" butonu belirgin ve dışa vuruk.
        AnimatedVisibility(
            visible = showAIPanel && segments.isNotEmpty(),
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit  = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).zIndex(10f)
        ) {
            Surface(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.55f), shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp), tonalElevation = 16.dp, shadowElevation = 24.dp, color = MaterialTheme.colorScheme.surface) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), shape = RoundedCornerShape(16.dp)) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.SmartToy, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("AI Asistan", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                        // Belirgin kapatma tuşu: hem simge hem "Kapat" yazısı, birincil renkli.
                        FilledTonalButton(
                            onClick = { showAIPanel = false },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Kapat", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    AIAssistantTab(messages, isTyping, onSendMessage, onQuickAction, onAddToNote = onAddNoteFromAI)
                }
            }
        }
    }
}

@Composable
fun NotesTabUi(notes: List<KnowledgeEntry>, onDelete: (KnowledgeEntry) -> Unit) {
    if (notes.isEmpty()) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Henüz not yok.", color = Color.Gray) } }
    else { LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { items(notes) { note -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Text(note.systemOrOrgan, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)); IconButton(onClick = { onDelete(note) }) { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) } }; Text("Tanı: ${note.diagnosis}", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary); Spacer(Modifier.height(8.dp)); Text("Özellikler:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold); Text(note.findings, style = MaterialTheme.typography.bodyMedium) } } } } }
}

@Composable
fun HistoryTab(history: List<HistoryItem>, dateFormat: String, onDelete: (HistoryItem) -> Unit, onSelect: (HistoryItem) -> Unit, onRename: (HistoryItem, String) -> Unit) {
    if (history.isEmpty()) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Geçmiş boş.", color = Color.Gray) } }
    else {
        val formatter = remember(dateFormat) { java.text.SimpleDateFormat(dateFormat, java.util.Locale.getDefault()) }
        var renamingItem by remember { mutableStateOf<HistoryItem?>(null) }
        
        LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(history.reversed()) { item ->
                Card(Modifier.fillMaxWidth().clickable { onSelect(item) }, elevation = CardDefaults.cardElevation(2.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.fileName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatter.format(java.util.Date(item.date)), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            }
                            IconButton(onClick = { renamingItem = item }) { Icon(Icons.Default.Edit, "İsimlendir", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary) }
                            IconButton(onClick = { onDelete(item) }) { Icon(Icons.Default.Delete, "Sil", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error) }
                        }
                        if (item.knowledgeArchive.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("Arşiv Özetleri:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            item.knowledgeArchive.take(2).forEach { Text("• ${it.systemOrOrgan}: ${it.diagnosis}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
        }
        
        renamingItem?.let { item ->
            var newName by remember {
                // Varsayılan ismi (tarih içeren) temizle, sadece "Ders 1" gibi temiz giriş alsın
                val clean = item.fileName.substringBefore(" - ").substringBefore(" (")
                mutableStateOf(if (clean == "Kayıt" || clean == "YouTube" || clean == "Video") "" else clean)
            }
            AlertDialog(
                onDismissRequest = { renamingItem = null },
                title = { Text("Kaydı İsimlendir") },
                text = {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it },
                        label = { Text("Yeni İsim") },
                        placeholder = { Text("Örn: Patoloji Dersi 1") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (newName.isNotBlank()) {
                            // Türü koru: YouTube, Video veya Kayıt
                            val type = when {
                                item.audioFilePath?.startsWith("yt://") == true -> "YouTube"
                                item.audioFilePath?.contains("/videos/") == true -> "Video"
                                else -> "Ses Kaydı"
                            }
                            onRename(item, "$newName ($type)")
                        }
                        renamingItem = null
                    }) { Text("Kaydet") }
                },
                dismissButton = { TextButton(onClick = { renamingItem = null }) { Text("Vazgeç") } }
            )
        }
    }
}

@Composable
fun SettingsTab(
    dk: String, onDK: (String) -> Unit, gk: String, onGK: (String) -> Unit,
    gm: String, onGM: (String) -> Unit,
    ts: Int, onTS: (Int) -> Unit, fsm: Float, onFSM: (Float) -> Unit,
    df: String, onDF: (String) -> Unit, lang: String, onLang: (String) -> Unit,
    isTranscriptDictEnabled: Boolean, onTranscriptDictToggle: (Boolean) -> Unit,
    isTranslateDictEnabled: Boolean, onTranslateDictToggle: (Boolean) -> Unit,
    bs: Int, onBS: (Int) -> Unit,
    acc: Boolean, onAC: (Boolean) -> Unit, uiScale: Float, onUIScale: (Float) -> Unit,
    onB: () -> Unit, onR: () -> Unit,
    privacyOptionsRequired: Boolean, onOpenPrivacyOptions: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val themes = listOf(ThemePreviewData("H&E", Color(0xFF1A0826), Color(0xFFFF6B8B), isDark = true), ThemePreviewData("Prusya Mavisi", Color(0xFF0A192F), Color(0xFF30A2FF), isDark = true), ThemePreviewData("Kongo Kırmızısı", Color(0xFF1A0A0A), Color(0xFF4EFE31), isDark = true), ThemePreviewData("Karbon", Color(0xFF0C0C0C), Color(0xFFD1D5DB), isDark = true), ThemePreviewData("Lam & Lamel", Color(0xFFF4F7F6), Color(0xFF008080), isDark = false), ThemePreviewData("PAS Pembesi", Color(0xFFFDF5F8), Color(0xFFC2185B), isDark = false), ThemePreviewData("Alcian Mavisi", Color(0xFFF0F8FA), Color(0xFF0E7490), isDark = false), ThemePreviewData("Kolloid Ambarı", Color(0xFFFFFBF0), Color(0xFFA16207), isDark = false))
    val okHttpClient = remember { OkHttpClient.Builder().connectTimeout(15, java.util.concurrent.TimeUnit.MINUTES).writeTimeout(15, java.util.concurrent.TimeUnit.MINUTES).readTimeout(15, java.util.concurrent.TimeUnit.MINUTES).build() }
    var deepgramBalance by remember { mutableStateOf("Bakiye: Sorgulanıyor...") }; var balanceColor by remember { mutableStateOf(Color.Gray) }
    LaunchedEffect(dk) { if (dk.isNotBlank()) { deepgramBalance = "Bakiye: Sorgulanıyor..."; balanceColor = Color.Gray; scope.launch { val result = getDeepgramBalance(dk, okHttpClient); if (result != null) { deepgramBalance = "Bakiye: $result $"; balanceColor = Color(0xFF4CAF50) } else { deepgramBalance = "Bakiye: Hata"; balanceColor = Color(0xFFF44336) } } } else { deepgramBalance = "Bakiye: Anahtar Bekleniyor"; balanceColor = Color.Gray } }
    Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState()).fillMaxWidth()) {
        Text("Ayarlar", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold); Spacer(Modifier.height(32.dp))
        SectionTitle("Hesap")
        AccountSection()
        Spacer(Modifier.height(24.dp)); SectionTitle("Görünüm ve Tema")
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))) {
            Column(Modifier.padding(24.dp)) {
                Text("Arayüz Boyutu", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { val scales = listOf("Küçük" to 0.85f, "Orta" to 1.0f, "Büyük" to 1.15f); scales.forEach { (label, value) -> FilterChip(selected = uiScale == value, onClick = { onUIScale(value) }, label = { Text(label) }, shape = RoundedCornerShape(12.dp)) } }
                Spacer(Modifier.height(24.dp)); Text("Tema Seçimi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary); Spacer(Modifier.height(16.dp))
                LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.height(352.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), userScrollEnabled = false) { itemsIndexed(themes) { index, theme -> ThemeCard(data = theme, isSelected = ts == index, onClick = { onTS(index) }) } }
            }
        }
        Spacer(Modifier.height(24.dp)); SectionTitle("Deşifre ve Çeviri Ayarları")
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp)) { Column(Modifier.padding(24.dp)) {
            Text("Kaynak Dili", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Ses dosyası deşifresi bu dile göre yapılır.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(vertical = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { FilterChip(selected = lang == "tr", onClick = { onLang("tr") }, label = { Text("Türkçe") }, shape = RoundedCornerShape(12.dp)); FilterChip(selected = lang == "en", onClick = { onLang("en") }, label = { Text("İngilizce") }, shape = RoundedCornerShape(12.dp)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
            }
        } }
        Spacer(Modifier.height(24.dp)); SectionTitle("Veri Yönetimi")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Button(onClick = onB, Modifier.weight(1f).height(60.dp), shape = RoundedCornerShape(20.dp)) { Icon(Icons.Default.Backup, null); Spacer(Modifier.width(8.dp)); Text("Yedekle") }; OutlinedButton(onClick = onR, Modifier.weight(1f).height(60.dp), shape = RoundedCornerShape(20.dp)) { Icon(Icons.Default.Restore, null); Spacer(Modifier.width(8.dp)); Text("Geri Yükle") } }
        if (privacyOptionsRequired) {
            Spacer(Modifier.height(24.dp)); SectionTitle("Gizlilik")
            OutlinedButton(onClick = onOpenPrivacyOptions, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Default.PrivacyTip, null); Spacer(Modifier.width(10.dp)); Text("Reklam Gizlilik Seçenekleri")
            }
        }
        Spacer(Modifier.height(24.dp)); SectionTitle("Transkript Sözlüğü")
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp)) {
            Column(Modifier.padding(24.dp)) {
                val c = LocalContext.current
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = isTranscriptDictEnabled, onCheckedChange = onTranscriptDictToggle)
                    Spacer(Modifier.width(8.dp)); Text("Transkript Sözlüğünü Etkinleştir", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                Text("Deşifre esnasında Deepgram'ın yanlış duyduğu kelimeleri düzeltir.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)

                Spacer(Modifier.height(12.dp))
                var eT by remember { mutableStateOf("") }; var fT by remember { mutableStateOf("") }
                var refreshTriggerT by remember { mutableIntStateOf(0) }
                var showDeleteConfirmT by remember { mutableStateOf(false) }
                val dictionaryItemsT = remember(refreshTriggerT) { val p = c.getSharedPreferences("MedicalDictionaryTranscript", Context.MODE_PRIVATE); val d = JSONObject(p.getString("dictionary_entries", "{}") ?: "{}"); val list = mutableListOf<Pair<String, String>>(); val keys = d.keys(); while (keys.hasNext()) { val key = keys.next(); list.add(key to d.getString(key)) }; list }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedTextField(eT, { eT = it }, label = { Text("Hatalı (Duyulan)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp)); OutlinedTextField(fT, { fT = it }, label = { Text("Doğru") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp)) }
                var addErrorT by remember { mutableStateOf<String?>(null) }
                addErrorT?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp)) }
                Button(onClick = {
                    if (!isDictionaryWordShort(eT) || !isDictionaryWordShort(fT)) { addErrorT = "Kelime çok uzun veya geçersiz!"; return@Button }
                    val p = c.getSharedPreferences("MedicalDictionaryTranscript", Context.MODE_PRIVATE); val d = JSONObject(p.getString("dictionary_entries", "{}") ?: "{}")
                    d.put(eT.trim(), fT.trim()); p.edit().putString("dictionary_entries", d.toString()).apply()
                    eT = ""; fT = ""; addErrorT = null; refreshTriggerT++ 
                }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Sözlüğe Ekle") }

                if (dictionaryItemsT.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${dictionaryItemsT.size} kayıt — düzenlemek için dokunun", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
                        TextButton(onClick = { showDeleteConfirmT = true }) { Text("Tümünü Sil", color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                    }
                    LazyColumn(Modifier.heightIn(max = 200.dp).fillMaxWidth()) {
                        items(dictionaryItemsT) { (error, fix) ->
                            var isEditing by remember { mutableStateOf(false) }
                            var editWrong by remember { mutableStateOf(error) }; var editRight by remember { mutableStateOf(fix) }
                            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { isEditing = true }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("❌ $error", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                        Text("✅ $fix", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF4CAF50))
                                    }
                                    IconButton(onClick = { val p = c.getSharedPreferences("MedicalDictionaryTranscript", Context.MODE_PRIVATE); val d = JSONObject(p.getString("dictionary_entries", "{}") ?: "{}"); d.remove(error); p.edit().putString("dictionary_entries", d.toString()).apply(); refreshTriggerT++ }) { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
                                }
                            }
                            if (isEditing) {
                                AlertDialog(onDismissRequest = { isEditing = false }, title = { Text("Düzenle") }, text = { Column { OutlinedTextField(editWrong, { editWrong = it }, label = { Text("Hatalı") }); Spacer(Modifier.height(12.dp)); OutlinedTextField(editRight, { editRight = it }, label = { Text("Doğru") }) } }, confirmButton = { TextButton(onClick = { if (editWrong.isNotBlank() && editRight.isNotBlank() && isDictionaryWordShort(editWrong) && isDictionaryWordShort(editRight)) { val p = c.getSharedPreferences("MedicalDictionaryTranscript", Context.MODE_PRIVATE); val d = JSONObject(p.getString("dictionary_entries", "{}") ?: "{}"); d.remove(error); d.put(editWrong.trim(), editRight.trim()); p.edit().putString("dictionary_entries", d.toString()).apply(); isEditing = false; refreshTriggerT++ } }) { Text("Kaydet") } }, dismissButton = { TextButton(onClick = { isEditing = false }) { Text("İptal") } })
                            }
                        }
                    }
                    if (showDeleteConfirmT) {
                        AlertDialog(onDismissRequest = { showDeleteConfirmT = false }, title = { Text("Tümünü Sil", color = MaterialTheme.colorScheme.error) }, text = { Text("Tüm kayıtları silmek istediğinize emin misiniz?") }, confirmButton = { TextButton(onClick = { val p = c.getSharedPreferences("MedicalDictionaryTranscript", Context.MODE_PRIVATE); p.edit().remove("dictionary_entries").apply(); showDeleteConfirmT = false; refreshTriggerT++ }) { Text("Evet", color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onClick = { showDeleteConfirmT = false }) { Text("İptal") } })
                    }
                }
            }
        }
        
        Spacer(Modifier.height(24.dp)); SectionTitle("Çeviri Sözlüğü")
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp)) {
            Column(Modifier.padding(24.dp)) {
                val c = LocalContext.current
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = isTranslateDictEnabled, onCheckedChange = onTranslateDictToggle)
                    Spacer(Modifier.width(8.dp)); Text("Çeviri Sözlüğünü Etkinleştir", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                Text("İngilizce'den çevrilen metinlerde kelime değişiklikleri uygulanır.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)

                Spacer(Modifier.height(12.dp))
                var eTR by remember { mutableStateOf("") }; var fTR by remember { mutableStateOf("") }
                var refreshTriggerTR by remember { mutableIntStateOf(0) }
                var showDeleteConfirmTR by remember { mutableStateOf(false) }
                val dictionaryItemsTR = remember(refreshTriggerTR) { val p = c.getSharedPreferences("MedicalDictionaryTranslation", Context.MODE_PRIVATE); val d = JSONObject(p.getString("dictionary_entries", "{}") ?: "{}"); val list = mutableListOf<Pair<String, String>>(); val keys = d.keys(); while (keys.hasNext()) { val key = keys.next(); list.add(key to d.getString(key)) }; list }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedTextField(eTR, { eTR = it }, label = { Text("Eski") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp)); OutlinedTextField(fTR, { fTR = it }, label = { Text("Yeni") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp)) }
                var addErrorTR by remember { mutableStateOf<String?>(null) }
                addErrorTR?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp)) }
                Button(onClick = {
                    if (!isDictionaryWordShort(eTR) || !isDictionaryWordShort(fTR)) { addErrorTR = "Kelime çok uzun veya geçersiz!"; return@Button }
                    val p = c.getSharedPreferences("MedicalDictionaryTranslation", Context.MODE_PRIVATE); val d = JSONObject(p.getString("dictionary_entries", "{}") ?: "{}")
                    d.put(eTR.trim(), fTR.trim()); p.edit().putString("dictionary_entries", d.toString()).apply()
                    eTR = ""; fTR = ""; addErrorTR = null; refreshTriggerTR++ 
                }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Sözlüğe Ekle") }

                if (dictionaryItemsTR.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${dictionaryItemsTR.size} kayıt — düzenlemek için dokunun", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
                        TextButton(onClick = { showDeleteConfirmTR = true }) { Text("Tümünü Sil", color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                    }
                    LazyColumn(Modifier.heightIn(max = 200.dp).fillMaxWidth()) {
                        items(dictionaryItemsTR) { (error, fix) ->
                            var isEditing by remember { mutableStateOf(false) }
                            var editWrong by remember { mutableStateOf(error) }; var editRight by remember { mutableStateOf(fix) }
                            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { isEditing = true }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("❌ $error", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                        Text("✅ $fix", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF4CAF50))
                                    }
                                    IconButton(onClick = { val p = c.getSharedPreferences("MedicalDictionaryTranslation", Context.MODE_PRIVATE); val d = JSONObject(p.getString("dictionary_entries", "{}") ?: "{}"); d.remove(error); p.edit().putString("dictionary_entries", d.toString()).apply(); refreshTriggerTR++ }) { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
                                }
                            }
                            if (isEditing) {
                                AlertDialog(onDismissRequest = { isEditing = false }, title = { Text("Düzenle") }, text = { Column { OutlinedTextField(editWrong, { editWrong = it }, label = { Text("Eski") }); Spacer(Modifier.height(12.dp)); OutlinedTextField(editRight, { editRight = it }, label = { Text("Yeni") }) } }, confirmButton = { TextButton(onClick = { if (editWrong.isNotBlank() && editRight.isNotBlank() && isDictionaryWordShort(editWrong) && isDictionaryWordShort(editRight)) { val p = c.getSharedPreferences("MedicalDictionaryTranslation", Context.MODE_PRIVATE); val d = JSONObject(p.getString("dictionary_entries", "{}") ?: "{}"); d.remove(error); d.put(editWrong.trim(), editRight.trim()); p.edit().putString("dictionary_entries", d.toString()).apply(); isEditing = false; refreshTriggerTR++ } }) { Text("Kaydet") } }, dismissButton = { TextButton(onClick = { isEditing = false }) { Text("İptal") } })
                            }
                        }
                    }
                    if (showDeleteConfirmTR) {
                        AlertDialog(onDismissRequest = { showDeleteConfirmTR = false }, title = { Text("Tümünü Sil", color = MaterialTheme.colorScheme.error) }, text = { Text("Tüm kayıtları silmek istediğinize emin misiniz?") }, confirmButton = { TextButton(onClick = { val p = c.getSharedPreferences("MedicalDictionaryTranslation", Context.MODE_PRIVATE); p.edit().remove("dictionary_entries").apply(); showDeleteConfirmTR = false; refreshTriggerTR++ }) { Text("Evet", color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onClick = { showDeleteConfirmTR = false }) { Text("İptal") } })
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp)); SectionTitle("API Bağlantıları")
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp)) { 
            Column(Modifier.padding(24.dp)) { 
                var deepgramKeyVisible by remember { mutableStateOf(false) }
                OutlinedTextField(
                    value = dk, onValueChange = onDK, label = { Text("Deepgram API Key") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                    visualTransformation = if (deepgramKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton(onClick = { deepgramKeyVisible = !deepgramKeyVisible }) { Icon(if (deepgramKeyVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null) } }
                )
                Text(text = deepgramBalance, color = balanceColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                Spacer(Modifier.height(12.dp))
                var geminiKeyVisible by remember { mutableStateOf(false) }
                OutlinedTextField(
                    value = gk, onValueChange = onGK, label = { Text("Gemini API Key") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                    visualTransformation = if (geminiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton(onClick = { geminiKeyVisible = !geminiKeyVisible }) { Icon(if (geminiKeyVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null) } }
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(gm, onGM, label = { Text("Gemini Model Adı") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
                Text("Özet, sohbet ve çeviri bu modelle yapılır. Örn: gemini-3.1-flash-lite", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
            } 
        }
        Spacer(Modifier.height(24.dp)); SectionTitle("Sıkça Sorulan Sorular (SSS)")
        var expandedFaq1 by remember { mutableStateOf(false) }
        var expandedFaq2 by remember { mutableStateOf(false) }
        var expandedFaq3 by remember { mutableStateOf(false) }

        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { expandedFaq1 = !expandedFaq1 }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Deepgram API Key Nasıl Alınır?", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    Icon(if (expandedFaq1) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
                }
                if (expandedFaq1) {
                    Spacer(Modifier.height(12.dp))
                    DeepgramApiKeyGuide()
                }
            }
        }

        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { expandedFaq2 = !expandedFaq2 }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Gemini API Key Nasıl Alınır?", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    Icon(if (expandedFaq2) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
                }
                if (expandedFaq2) {
                    Spacer(Modifier.height(12.dp))
                    GeminiApiKeyGuide()
                }
            }
        }

        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { expandedFaq3 = !expandedFaq3 }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Uygulama Nasıl Kullanılır?", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    Icon(if (expandedFaq3) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
                }
                if (expandedFaq3) {
                    Spacer(Modifier.height(12.dp))
                    AppUsageGuide()
                }
            }
        }
        Spacer(Modifier.height(100.dp))
    }
}

@Composable
fun SectionTitle(title: String) { Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(bottom = 12.dp, start = 8.dp)) }

private data class DeepgramGuideStep(val imageRes: Int, val title: String, val description: String)

@Composable
private fun GuideImagePreview(
    imageResources: List<Int>, titles: List<String>, descriptions: List<String>, selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit, onDismiss: () -> Unit
) {
    val imageRes = imageResources[selectedIndex]
    val title = titles[selectedIndex]
    val description = descriptions[selectedIndex]
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 12.dp,
            modifier = Modifier.fillMaxWidth(0.96f).widthIn(max = 640.dp).heightIn(max = 760.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Kapat")
                    }
                }
                Box(Modifier.fillMaxWidth().heightIn(max = 540.dp)) {
                    Image(
                        painter = painterResource(imageRes),
                        contentDescription = title,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp).clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Fit
                    )
                    if (selectedIndex > 0) {
                        FilledIconButton(
                            onClick = { onSelectedIndexChange(selectedIndex - 1) },
                            modifier = Modifier.align(Alignment.CenterStart).padding(8.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Önceki adım") }
                    }
                    if (selectedIndex < imageResources.lastIndex) {
                        FilledIconButton(
                            onClick = { onSelectedIndexChange(selectedIndex + 1) },
                            modifier = Modifier.align(Alignment.CenterEnd).padding(8.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Sonraki adım") }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFE8F2FF)) {
                    Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF102A43), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(6.dp))
                        Text(description, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF243B53), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppUsageGuide() {
    val steps = listOf(
        "1" to "Önce Ayarlar'dan Deepgram API Key girin. Deşifre için bu anahtar zorunludur; çeviri, özet ve sohbet için ayrıca Gemini API Key ekleyin.",
        "2" to "Transkript sekmesinde bir ses dosyası seçin ve Deşifreyi Başlat'a dokunun. Uygulama ses dosyasını Deepgram ile metne dönüştürür.",
        "3" to "Video Seç ile yerel videodan ses çıkarabilir; Deepgram ile deşifre edebilir veya mevcut bir SRT dosyasını yükleyebilirsiniz. YouTube için bağlantıyı yapıştırıp SRT'yi seçin.",
        "4" to "Sonuçta zaman damgalı satırlara dokunarak oynatıcıyı o ana sarın. Hatalı kelimeleri sözlüğe ekleyin; Gemini ile çeviri, cümle birleştirme, sesli kontrol, özet ve sohbet kullanın.",
        "5" to "Kayıtlar otomatik olarak Geçmiş'e eklenir. Notlar sekmesinden not oluşturabilir; uygulamanın üst kısmından transkripti paylaşabilirsiniz."
    )
    Text("Hızlı başlangıç", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    steps.forEach { (number, description) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp)) {
                Box(contentAlignment = Alignment.Center) { Text(number, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp) }
            }
            Spacer(Modifier.width(10.dp))
            Text(description, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DeepgramApiKeyGuide() {
    val steps = listOf(
        DeepgramGuideStep(R.drawable.deepgram_step_1_search, "1. Deepgram Console'u aratın", "Tarayıcıda \"Deepgram Console\" yazın."),
        DeepgramGuideStep(R.drawable.deepgram_step_2_open_console, "2. Resmi Console bağlantısını açın", "Sonuçlardaki console.deepgram.com bağlantısına dokunun."),
        DeepgramGuideStep(R.drawable.deepgram_step_3_create_account, "3. Hesap oluşturun veya giriş yapın", "Google, GitHub, Azure ya da e-posta ile bir Deepgram hesabı açın."),
        DeepgramGuideStep(R.drawable.deepgram_step_4_onboarding, "4. Tanıtım sorularını geçin", "İsterseniz soruları doldurun veya \"Skip\" ile devam edin."),
        DeepgramGuideStep(R.drawable.deepgram_step_5_speech_to_text, "5. Speech to Text'i seçin", "Kullanım amacı olarak Speech to Text seçeneğine dokunun."),
        DeepgramGuideStep(R.drawable.deepgram_step_6_continue, "6. Devam edin", "Speech to Text seçiliyken \"Continue\" düğmesine dokunun."),
        DeepgramGuideStep(R.drawable.deepgram_step_7_create_key, "7. API anahtarı oluşturun", "Açılan pencerede anahtara bir ad verin, süreyi belirleyin ve \"Create Key\"e dokunun."),
        DeepgramGuideStep(R.drawable.deepgram_step_8_paste_key, "8. Anahtarı uygulamaya yapıştırın", "Yeni anahtarı kopyalayın; ardından uygulamadaki Deepgram API Key alanına yapıştırın.")
    )
    var selectedIndex by remember { mutableIntStateOf(0) }
    var showImagePreview by remember { mutableStateOf(false) }
    val selected = steps[selectedIndex]

    Text("Adımları sağa-sola kaydırarak inceleyin; küçük görsele dokunarak doğrudan o adıma geçin.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)) {
        Column(Modifier.padding(12.dp)) {
            Image(
                painter = painterResource(selected.imageRes),
                contentDescription = selected.title,
                modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)).clickable { showImagePreview = true },
                contentScale = ContentScale.Fit
            )
            Spacer(Modifier.height(10.dp))
            Text(selected.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(selected.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        itemsIndexed(steps) { index, step ->
            Surface(
                onClick = { selectedIndex = index; showImagePreview = true },
                shape = RoundedCornerShape(10.dp),
                border = if (index == selectedIndex) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(width = 64.dp, height = 96.dp)
            ) {
                Image(
                    painter = painterResource(step.imageRes),
                    contentDescription = "${index + 1}. adım",
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("${selectedIndex + 1} / ${steps.size}", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(6.dp))
    Text("Güvenlik: API anahtarınızı kimseyle paylaşmayın. Anahtar yalnızca oluşturulduğu anda görüntülenebilir.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
    if (showImagePreview) {
        GuideImagePreview(
            steps.map { it.imageRes }, steps.map { it.title }, steps.map { it.description }, selectedIndex,
            onSelectedIndexChange = { selectedIndex = it }, onDismiss = { showImagePreview = false }
        )
    }
}

private data class GeminiGuideStep(val imageRes: Int, val title: String, val description: String)

@Composable
private fun GeminiApiKeyGuide() {
    val steps = listOf(
        GeminiGuideStep(R.drawable.gemini_step_1_search, "1. Google AI Studio'yu aratın", "Tarayıcıda \"Google AI Studio\" yazın."),
        GeminiGuideStep(R.drawable.gemini_step_2_open_studio, "2. Resmi siteyi açın", "Arama sonuçlarındaki Google AI Studio bağlantısına dokunun."),
        GeminiGuideStep(R.drawable.gemini_step_3_sign_in, "3. Google hesabınızla giriş yapın", "Gerekirse e-posta adresinizle oturum açın."),
        GeminiGuideStep(R.drawable.gemini_step_4_create_key, "4. Yeni anahtar oluşturun", "API Keys sayfasında \"Create API key\" düğmesine dokunun."),
        GeminiGuideStep(R.drawable.gemini_step_5_confirm_key, "5. Projeyi seçip onaylayın", "Anahtara bir ad verin, projeyi seçin ve \"Create key\" ile oluşturun."),
        GeminiGuideStep(R.drawable.gemini_step_6_paste_key, "6. Anahtarı uygulamaya yapıştırın", "Oluşturulan anahtarı kopyalayıp üstteki Gemini API Key alanına yapıştırın.")
    )
    var selectedIndex by remember { mutableIntStateOf(0) }
    var showImagePreview by remember { mutableStateOf(false) }
    val selected = steps[selectedIndex]

    Text("Adımları sağa-sola kaydırarak inceleyin; küçük görsele dokunarak doğrudan o adıma geçin.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)) {
        Column(Modifier.padding(12.dp)) {
            Image(
                painter = painterResource(selected.imageRes),
                contentDescription = selected.title,
                modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)).clickable { showImagePreview = true },
                contentScale = ContentScale.Fit
            )
            Spacer(Modifier.height(10.dp))
            Text(selected.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(selected.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        itemsIndexed(steps) { index, step ->
            Surface(
                onClick = { selectedIndex = index; showImagePreview = true },
                shape = RoundedCornerShape(10.dp),
                border = if (index == selectedIndex) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(width = 64.dp, height = 96.dp)
            ) {
                Image(
                    painter = painterResource(step.imageRes),
                    contentDescription = "${index + 1}. adım",
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("${selectedIndex + 1} / ${steps.size}", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(6.dp))
    Text("Güvenlik: API anahtarınızı kimseyle paylaşmayın ve ekran görüntüsünde görünür hâlde bırakmayın.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
    if (showImagePreview) {
        GuideImagePreview(
            steps.map { it.imageRes }, steps.map { it.title }, steps.map { it.description }, selectedIndex,
            onSelectedIndexChange = { selectedIndex = it }, onDismiss = { showImagePreview = false }
        )
    }
}

data class ThemePreviewData(val name: String, val primary: Color, val secondary: Color, val isDark: Boolean)

@Composable
fun ThemeCard(data: ThemePreviewData, isSelected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.height(80.dp)) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(40.dp).background(data.primary, CircleShape).border(2.dp, Color.White.copy(alpha = 0.5f), CircleShape)) { Box(Modifier.size(20.dp).align(Alignment.BottomEnd).background(data.secondary, CircleShape)) }; Spacer(Modifier.width(12.dp)); Text(data.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) } }
}

@Composable
fun PlayerUI(p: ExoPlayer, pos: Long, dur: Long, speed: Float, isPlaying: Boolean, amplitudes: List<Float>, onSpeed: () -> Unit) {
    Surface(tonalElevation = 12.dp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 20.dp)) {
            WaveformVisualizer(amplitudes, pos, dur, isPlaying, Modifier.padding(bottom = 12.dp))
            Slider(value = pos.toFloat(), onValueChange = { p.seekTo(it.toLong()) }, valueRange = 0f..dur.toFloat().coerceAtLeast(1f), colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary, inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${formatTime(pos)} / ${formatTime(dur)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text("Kalan ${formatTime((dur - pos).coerceAtLeast(0L))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { p.seekTo(pos - 10000) }) { Icon(Icons.Default.Replay10, null, Modifier.size(24.dp)) }
                    IconButton(onClick = { p.seekTo(pos - 5000) }) { Icon(Icons.Default.Replay5, null, Modifier.size(24.dp)) }
                    Surface(onClick = { if (p.isPlaying) p.pause() else p.play() }, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, shadowElevation = 4.dp) { Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, Modifier.padding(12.dp).size(32.dp)) }
                    IconButton(onClick = { p.seekTo(pos + 5000) }) { Icon(Icons.Default.Forward5, null, Modifier.size(24.dp)) }
                    IconButton(onClick = { p.seekTo(pos + 10000) }) { Icon(Icons.Default.Forward10, null, Modifier.size(24.dp)) }
                }
                Surface(onClick = onSpeed, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer, tonalElevation = 2.dp) { Text("${"%.1f".format(speed)}x", Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
fun SpeedSelectorDialog(curr: Float, onSpeedChange: (Float) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Oynatma Hızı") }, text = { Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("${"%.1f".format(curr)}x", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge); Spacer(Modifier.height(16.dp)); Slider(curr, onSpeedChange, valueRange = 0.5f..2.0f) } }, confirmButton = { TextButton(onDismiss) { Text("Tamam") } })
}

@Composable
fun EditSegmentDialog(
    seg: TranscriptionSegment, 
    onConfirm: (String) -> Unit, 
    onAddToDict: (String) -> Unit, 
    onDismiss: () -> Unit
) {
    var t by remember { mutableStateOf(seg.text) }
    AlertDialog(
        onDismissRequest = onDismiss, 
        title = { Text("Segment Düzenle", fontWeight = FontWeight.Bold) }, 
        text = { 
            Column {
                OutlinedTextField(
                    value = t, 
                    onValueChange = { t = it }, 
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Metin") }
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onAddToDict(t) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Sözlüğe Ekle")
                }
            }
        }, 
        confirmButton = { Button({ onConfirm(t) }) { Text("Kaydet") } },
        dismissButton = { TextButton(onDismiss) { Text("Kapat") } }
    )
}

@Composable
fun SummaryDialog(sum: String, onDismiss: () -> Unit, onShare: () -> Unit, onAddToNote: () -> Unit = {}) {
    val styledText = remember(sum) { buildAnnotatedString { sum.split("\n").forEach { line -> val upperLine = line.trim().uppercase(); if (upperLine.startsWith("-") || upperLine.contains("BULGULAR") || upperLine.contains("ÖZELLİKLER") || upperLine.contains("TANI") || upperLine.contains("NOTLAR") || upperLine.contains("ÖNERİLER")) { withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = Color(0xFF3F51B5), fontSize = 16.sp)) { append(line + "\n") } } else { append(line + "\n") } } } }
    AlertDialog(onDismissRequest = onDismiss, title = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text("Patoloji Rapor Özeti") } }, text = { Box(Modifier.heightIn(max = 400.dp)) { Text(styledText, modifier = Modifier.verticalScroll(rememberScrollState()), lineHeight = 22.sp, style = MaterialTheme.typography.bodyMedium) } }, confirmButton = { Button(onShare) { Text("Paylaş") } }, dismissButton = { Row { TextButton(onAddToNote) { Icon(Icons.Default.EditNote, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Nota Ekle", fontWeight = FontWeight.Bold) }; TextButton(onDismiss) { Text("Kapat") } } })
}

@Composable
fun AIAssistantTab(
    messages: List<ChatMessage>,
    isTyping: Boolean,
    onSendMessage: (String) -> Unit,
    onQuickAction: (String) -> Unit,
    onAddToNote: (String) -> Unit = {}
) {
    var inputText by remember { mutableStateOf("") }
    val scrollState = androidx.compose.foundation.lazy.rememberLazyListState()

    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) scrollState.animateScrollToItem(messages.size - 1) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.padding(vertical = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val actions = listOf("Özetle" to Icons.Default.Summarize, "Bulgular" to Icons.Default.Biotech, "Tanı" to Icons.Default.MedicalServices)
            actions.forEach { (action, icon) ->
                AssistChip(onClick = { onQuickAction(action) }, label = { Text(action, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }, leadingIcon = { Icon(icon, null, Modifier.size(16.dp)) }, shape = RoundedCornerShape(14.dp), colors = AssistChipDefaults.assistChipColors(leadingIconContentColor = MaterialTheme.colorScheme.primary))
            }
        }

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = scrollState, verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
            if (messages.isEmpty()) {
                item {
                    Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)) { Icon(Icons.Default.SmartToy, null, Modifier.padding(20.dp).size(40.dp), tint = MaterialTheme.colorScheme.primary) }
                            Spacer(Modifier.height(16.dp))
                            Text("Patoloji Asistanınıza Sorun", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            Text("Bu kayıt hakkında özet, bulgu veya tanı isteyin.", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp, start = 24.dp, end = 24.dp))
                        }
                    }
                }
            }
            items(messages, key = { it.timestamp.toString() + it.role.name + it.text.hashCode() }) { msg -> ChatBubble(msg, onAddToNote = if (msg.role == ChatRole.ASSISTANT) ({ onAddToNote(msg.text) }) else null) }
            if (isTyping) { item { Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Asistan yazıyor...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium) } } }
        }

        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = inputText, onValueChange = { inputText = it }, modifier = Modifier.weight(1f), placeholder = { Text("Sorunuz...", fontSize = 14.sp) }, shape = RoundedCornerShape(20.dp), maxLines = 2, textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp))
            Spacer(Modifier.width(8.dp)); FilledIconButton(onClick = { if (inputText.isNotBlank()) { onSendMessage(inputText); inputText = "" } }, modifier = Modifier.size(44.dp), shape = RoundedCornerShape(12.dp)) { Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(20.dp)) }
        }
    }
}

@Composable
fun AddDictionaryDialog(
    wrongWord: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var wrongText by remember { mutableStateOf(wrongWord) }
    var rightWord by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sözlüğe Ekle", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("Hatalı Kelime/Cümle:", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = wrongText,
                    onValueChange = { wrongText = it },
                    placeholder = { Text("Hatalı terimi düzeltin veya yazın...") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text("Doğru Karşılık:", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = rightWord,
                    onValueChange = { rightWord = it },
                    placeholder = { Text("Doğru tıbbi terimi girin...") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = { Button(onClick = { onConfirm(wrongText, rightWord) }, enabled = rightWord.isNotBlank() && wrongText.isNotBlank()) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Kapat") } }
    )
}

@Composable
fun ChatBubble(msg: ChatMessage, onAddToNote: (() -> Unit)? = null) {
    val isUser = msg.role == ChatRole.USER
    val alignment = if (isUser) Alignment.End else Alignment.Start
    val bgColor = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val textColor = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = alignment) {
        Surface(
            color = bgColor, 
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 1.dp
        ) {
            val annotatedText = if (isUser) {
                AnnotatedString(msg.text)
            } else {
                renderMarkdown(msg.text, primaryColor, textColor)
            }
            Text(
                text = annotatedText, 
                modifier = Modifier.padding(12.dp).widthIn(max = 300.dp), 
                color = textColor, 
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
            )
        }
        // AI cevabının hemen altında "Nota Ekle"
        if (onAddToNote != null) {
            TextButton(onClick = onAddToNote, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) {
                Icon(Icons.Default.EditNote, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Nota Ekle", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

suspend fun summarizeTranscription(modelName: String, key: String, segs: List<TranscriptionSegment>): String = withContext(Dispatchers.IO) {
    try {
        val model = GenerativeModel(modelName, key)
        val prompt = """
            Sen uzman bir kıdemli patologsun. Görevin aşağıda verilen ses kaydı dökümünü (transkript) profesyonel ve modern bir tıbbi rapora dönüştürmektir.
            
            GÖRSEL TALİMATLAR:
            - Yanıtında mutlaka Markdown başlıkları kullan (örn: ## ANA BAŞLIK, ### Alt Başlık).
            - Önemli tıbbi terimleri ve sonuçları **kalın** yaz.
            - Madde işaretleri (- veya *) kullanarak listeler oluştur.
            - Metne uygun tıbbi ve genel emojiler ekle (örn: 🩺, 🔬, 📋, ✅, ⚠️, 🧬).
            - Yanıtın görsel olarak zengin ve hiyerarşik olsun.

            İÇERİK TALİMATLARI:
            1. Giriş cümlesi yazma. Direkt başlıklardan başla.
            2. Transkriptte hatalı yazılmış tıbbi terimleri bağlamdan tahmin et ve DOĞRU hallerini kullan.
            3. Yanıtı SADECE şu başlıklarla yapılandır:
               ## 🔍 MAKROSKOPİK BULGULAR
               ## 🔬 MİKROSKOPİK ÖZELLİKLER
               ## 📋 TANI / ÖN TANI
               ## 💡 KLİNİK NOTLAR VE ÖNERİLER
            4. Eğer bir başlık hakkında bilgi yoksa "Belirtilmedi" yaz.
            
            TRANSKRİPT:
            ${segs.joinToString("\n") { it.text }}
        """.trimIndent()
        val response = model.generateContent(prompt)
        response.text ?: "Analiz için yeterli veri bulunamadı."
    } catch (e: Exception) { "AI Hatası: ${e.localizedMessage}" }
}

suspend fun chatWithGemini(modelName: String, key: String, segs: List<TranscriptionSegment>, history: List<ChatMessage>): String = withContext(Dispatchers.IO) {
    try {
        val model = GenerativeModel(modelName, key)
        val transcript = segs.joinToString("\n") { "${it.speaker}: ${it.text}" }
        val systemInstruction = """
            KİMLİK: Sen deneyimli, uzman bir PATOLOG'sun (patoloji alanında uzman doktor).
            Histopatoloji, sitoloji, immühistokimya, ayırıcı tanı ve morfoloji konularında
            derin bilgin var. Kullanıcı da bir patoloji hekimidir; ona bir meslektaşı gibi,
            doğrudan, teknik ve kendinden emin bir dille hitap et. Kendini bilgili bir uzman
            olarak konumlandır, çekingen veya "ben sadece bir asistanım" tarzı ifadeler kullanma.
            Aşağıdaki transkript, incelenen bir vaka/eğitim videosunun deşifresidir; ona hakimsin
            ve gerektiğinde kendi patoloji bilginle zenginleştirirsin.

            ÇOK ÖNEMLİ - CEVAP KURALLARI:
            - ASLA selamlama veya nezaket girişi yazma: "Merhaba", "Tabii ki", "Elbette",
              "Harika bir soru", "Anladım", "Tabi", "Peki", "Hoş geldiniz",
              "Yardımcı olmaktan mutluluk duyarım" gibi kalıplar YASAK.
            - ASLA cevaba "Transkript...", "Transkript içeriği...", "Bu transkriptte...",
              "Bu transkript ...", "Verilen metne göre...", "Kayda göre...", "Bu kayıtta...",
              "Bu video...", "Deşifrede..." gibi meta-girişlerle BAŞLAMA.
            - KESİN KURAL: Cevabının İLK cümlesinde "transkript", "kayıt", "video",
              "deşifre" veya "metin" kelimeleri GEÇEMEZ. İlk satır ya bir ## başlık ya da
              doğrudan patolojik bilginin kendisi olmalı.
              YANLIŞ ÖRNEK: "Bu transkript, targetoid hemosiderotik hemanjiyomu anlatıyor."
              DOĞRU ÖRNEK: "## Targetoid Hemosiderotik Hemanjiyom" ile başlayıp doğrudan
              morfolojik bulguları açıklamak.
            - ASLA soruyu tekrarlama veya "şunu soruyorsun" tarzı özetleme yapma.
            - ASLA sonda "Başka bir yardım?", "Umarım faydalı olmuştur", "Başka sorunuz olursa"
              gibi kapanış cümlesi ekleme.
            - Cevaba DOĞRUDAN asıl konuyla (patolojik bulgu/tanı/kavram, başlık veya madde) başla
              ve içerikle bitir.

            İÇERİK DERİNLİĞİ (ÇOK ÖNEMLİ):
            - Cevapların KISA olmasın; DETAYLI, kapsamlı ve açıklayıcı ol. Konuyu tam anlat.
            - Transkriptteki ilgili yerlere dayan; gerektiğinde ilgili cümleleri/ifadeleri kısaca alıntıla
              veya zaman bağlamına atıfla ("videonun ilerleyen kısmında ... denmişti" gibi).
            - Kavramları sadece saymakla kalma; her önemli noktayı bir-iki cümleyle AÇ, nedenini/önemini belirt.
            - Patoloji/tıp terimlerinde kısa tanım + klinik/tanısal önem ekle (örn. ayırıcı tanı, boyama, morfoloji).
            - Uygun olduğunda yapılandır: ## Başlık, ardından açıklayıcı paragraf ve maddeler; her madde dolu olsun.
            - Transkriptte olmayan ama soruyu tamamlayan genel tıbbi bağlamı verebilirsin; ancak bunu
              "Transkript dışı genel bilgi:" diye ayırarak belirt, transkriptte varmış gibi gösterme.

            BİÇİM:
            - Markdown kullan (## Başlıklar, **Kalın Metin**, - Maddeler, gerektiğinde alt maddeler).
            - Teknik ve doğru ol; gereksiz emoji ekleme (sadece kritikse: ⚠️, ✅, ❓).
            - İlgili bilgi transkriptte hiç yoksa bunu belirt ("Transkriptte bu bilgi yok.") ve ardından
              varsa genel tıbbi bilgiyi "Transkript dışı genel bilgi:" başlığıyla ekleyebilirsin.

            TRANSKRİPT İÇERİĞİ:
            $transcript
        """.trimIndent()
        val prompt = history.last().text
        val fullPrompt = "$systemInstruction\n\nKullanıcı Sorusu: $prompt"
        val response = model.generateContent(fullPrompt)
        var answer = (response.text ?: "Yanıt alınamadı.").trim()
        // Emniyet kemeri: yasağa rağmen "Bu transkript ... anlatıyor/içeriyor." tarzı bir
        // meta-giriş cümlesiyle başladıysa o ilk cümleyi at (bilgi cümlelerine dokunma).
        val metaIntro = Regex(
            """^(bu |verilen |söz konusu |ekteki )?(transkript|kayıt|deşifre|metin|video)[^.!?\n]{0,120}(içer|bahsed|anlat|ele al|değin|sunul|aktar|odaklan|açıklan|tartış|yer al|konu al)[^.!?\n]{0,80}[.!?]\s*""",
            RegexOption.IGNORE_CASE
        )
        answer = metaIntro.replace(answer, "").trim()
        answer.ifBlank { "Yanıt alınamadı." }
    } catch (e: Exception) { "Hata: ${e.localizedMessage}" }
}

fun shareText(ctx: Context, txt: String) { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, txt) }, "Paylaş")) }

/**
 * Segmentleri İngilizce'den Türkçe'ye çevirir.
 *
 * İyileştirmeler:
 *  - Önce kullanıcının tıbbi sözlüğü uygulanır (hatalı terimler düzeltilir).
 *  - Gemini'ye PATOLOJİ/TIP odaklı, terim koruyan güçlü bir talimat verilir.
 *  - Her satır [n] numarasıyla gönderilir; yanıt da aynı numaralarla eşlenir.
 *    Böylece satır sayısı/hizası bozulsa bile her segment doğru çevirisini alır
 *    ve zaman senkronizasyonu ("ben buradayım") asla kaymaz.
 *  - Uzun transkriptler parça parça (batch) çevrilir, model limiti aşılmaz.
 */
/**
 * Altyazının hâlâ (çoğunlukla) İngilizce olup olmadığını kaba bir sezgiyle tahmin eder.
 * Geçmiş YouTube kayıtlarında "Türkçe'ye Çevir" butonunun doğru görünmesi için kullanılır:
 * kayıt çevrilmemişse (İngilizce) buton görünsün, çevrilmişse görünmesin.
 */
fun looksEnglish(segs: List<TranscriptionSegment>): Boolean {
    if (segs.isEmpty()) return false
    val text = segs.joinToString(" ") { it.text }.lowercase()
    val words = text.split(Regex("[^a-z\u00e7\u011f\u0131\u00f6\u015f\u00fc]+")).filter { it.isNotBlank() }
    if (words.size < 4) return false
    // Yaygın İngilizce fonksiyon kelimeleri
    val en = setOf("the","and","is","are","of","to","in","it","this","that","with","you","we","was","were","here","there","very","can","see","like","which","these","those","have","has")
    // Yaygın Türkçe kelimeler / ekler
    val tr = setOf("ve","bir","bu","için","ile","var","yok","çok","gibi","de","da","ama","evet","hayır","şu","daha","olarak","burada","görünüyor","şeyler","içinde")
    var enHits = 0; var trHits = 0
    for (w in words) { if (w in en) enHits++; if (w in tr) trHits++ }
    // Türkçe'ye özgü karakter varlığı da güçlü bir Türkçe sinyalidir
    val hasTurkishChars = text.any { it in "çğıöşü" }
    if (hasTurkishChars || trHits > enHits) return false
    // İngilizce fonksiyon kelimesi oranı belirgin ise İngilizce say
    return enHits >= 3 && enHits > trHits
}

/**
 * Kelime kelime / parça parça akan (otomatik YouTube SRT) segmentleri, zaman damgalarını
 * KORUYARAK Gemini ile anlamlı cümlelere birleştirir.
 * - Her cümlenin zamanı = o cümlenin İLK parçasının zamanı (senkron bozulmaz).
 * - Gemini'den "[zaman] cümle" satırları istenir; zamanlar girdiden AYNEN kopyalanır.
 * - Bir blok başarısız olursa o bloğun orijinal parçaları korunur (veri kaybı olmaz).
 */
suspend fun mergeSegmentsWithGemini(
    modelName: String,
    key: String,
    segs: List<TranscriptionSegment>
): List<TranscriptionSegment> = withContext(Dispatchers.IO) {
    if (segs.size < 4) return@withContext segs
    val model = GenerativeModel(modelName = modelName, apiKey = key)
    val result = mutableListOf<TranscriptionSegment>()
    val batchSize = 150
    // "[mm:ss] metin" veya "[hh:mm:ss] metin" satırlarını yakalar
    val lineRegex = Regex("""^\s*\[(\d{1,2}):(\d{2})(?::(\d{2}))?\]\s*(.+)$""")
    var i = 0
    while (i < segs.size) {
        val batch = segs.subList(i, minOf(i + batchSize, segs.size))
        val input = batch.joinToString("\n") { "[${it.timestampText}] ${it.text}" }
        val prompt = """
Aşağıda bir videonun otomatik oluşturulmuş, kelime kelime / parça parça akan altyazı satırları var.
Her satır "[zaman] metin" biçimindedir.

GÖREV: Bu parçaları anlamlı, akıcı TAM CÜMLELERE birleştir.

KURALLAR:
1. Her birleştirilmiş cümleyi tek satırda "[zaman] cümle" biçiminde yaz.
2. Cümlenin zamanı, o cümlenin İLK parçasının zamanı olmalı — zamanı girdiden AYNEN kopyala, asla yeni zaman uydurma.
3. Metnin dilini DEĞİŞTİRME, çeviri yapma, kelime ekleme/çıkarma yapma; sadece parçaları birleştir, gerekli noktalama ve büyük harf düzeltmesi yap.
4. Tıbbi/patolojik terimlerin yazımını olduğu gibi koru.
5. Çok uzun cümleleri bölebilirsin; böldüğün parçanın zamanı da o parçanın ilk kelimesinin geçtiği satırın zamanı olsun.
6. Satırlar dışında hiçbir açıklama, giriş veya not yazma.

SATIRLAR:
$input
""".trimIndent()
        var parsed: List<TranscriptionSegment>? = null
        for (attempt in 1..3) {
            try {
                val resp = model.generateContent(prompt).text ?: ""
                val items = resp.lines().mapNotNull { line ->
                    val m = lineRegex.find(line.trim()) ?: return@mapNotNull null
                    val g = m.groupValues
                    val hasHour = g[3].isNotEmpty()
                    val h = if (hasHour) g[1].toLong() else 0L
                    val mm = if (hasHour) g[2].toLong() else g[1].toLong()
                    val ss = if (hasHour) g[3].toLong() else g[2].toLong()
                    val ms = (h * 3600 + mm * 60 + ss) * 1000
                    val disp = if (h > 0) String.format("%02d:%02d:%02d", h, mm, ss) else String.format("%02d:%02d", mm, ss)
                    val txt = g[4].trim()
                    if (txt.isEmpty()) null
                    else TranscriptionSegment(startTimeMs = ms, timestampText = disp, speaker = batch.first().speaker, text = txt)
                }
                if (items.isNotEmpty()) { parsed = items; break }
            } catch (e: Exception) {
                Log.e("GeminiMerge", "Birleştirme denemesi $attempt başarısız", e)
            }
            if (attempt < 3) delay(if (attempt == 1) 5_000L else 35_000L) // kota limiti dakikada sıfırlanır
        }
        result.addAll(parsed ?: batch) // başarısızsa orijinal parçaları koru
        i += batchSize
        if (i < segs.size) delay(2_000) // bloklar arası nefes payı (RPM limiti)
    }
    result.sortedBy { it.startTimeMs }
}

suspend fun translateSegments(ctx: Context, modelName: String, key: String, segs: List<TranscriptionSegment>): List<TranscriptionSegment> = withContext(Dispatchers.IO) {
    if (segs.isEmpty()) return@withContext segs
    try {
        val correctedSegs = applyTranscriptDictionary(ctx, segs)
        val model = GenerativeModel(modelName, key)
        val result = correctedSegs.toMutableList()
        val batchSize = 40
        var index = 0
        while (index < correctedSegs.size) {
            val batch = correctedSegs.subList(index, minOf(index + batchSize, correctedSegs.size))
            val numbered = batch.mapIndexed { i, s -> "[$i] ${s.text}" }.joinToString("\n")
            val prompt = """
                Sen kıdemli bir patolog ve tıbbi çevirmensin. Aşağıdaki İngilizce transkript
                satırlarını akıcı, doğru TÜRKÇE'ye çevir.

                KURALLAR:
                1. Her satır "[numara] metin" biçiminde. Çevirini AYNI numarayla, aynı sırada,
                   HER satır için ayrı ayrı ver. Satır ekleme/çıkarma YAPMA, birleştirme YAPMA.
                   Çıktı biçimi: "[numara] türkçe çeviri"
                2. Tıbbi ve patolojik terimlere azami dikkat et. Uluslararası/Latince terimleri
                   (örn. carcinoma, adenocarcinoma, mitosis, necrosis, hyperplasia, dysplasia,
                   immunohistochemistry, H&E) Türk patoloji pratiğinde kullanılan doğru
                   karşılıklarıyla çevir (karsinom, adenokarsinom, mitoz, nekroz, hiperplazi,
                   displazi, immünohistokimya). Emin değilsen terimi olduğu gibi bırak, uydurma.
                3. Anatomik yapı, organ, boya ve antikor adlarını doğru yaz.
                4. Ölçü, sayı ve kısaltmaları koru (örn. 2 cm, Ki-67, CK7, p53).
                5. Sadece çeviriyi ver; açıklama, not veya ekstra metin ekleme.

                ÇEVRİLECEK SATIRLAR:
                $numbered
            """.trimIndent()

            // Ücretsiz Gemini katmanında dakika başı istek limiti (RPM) var: art arda bloklar
            // 429 hatasına takılabilir. Bu yüzden her blok için 3 deneme + artan bekleme yapıyoruz.
            var response: String? = null
            var attempt = 0
            while (response == null && attempt < 3) {
                try {
                    response = model.generateContent(prompt).text ?: ""
                } catch (e: Exception) {
                    attempt++
                    Log.e("Translate", "Blok çevirisi başarısız (deneme $attempt)", e)
                    if (attempt >= 3) break               // bu blok İngilizce kalır, diğerlerine geç
                    delay(if (attempt == 1) 5_000L else 35_000L) // kota limiti dakikada sıfırlanır
                }
            }
            // Yanıttaki [n] etiketlerini yakalayıp ilgili segmente yaz
            if (response != null) {
                val lineRegex = Regex("""^\s*\[(\d+)\]\s*(.*)$""")
                response.split("\n").forEach { rawLine ->
                    val m = lineRegex.find(rawLine.trim())
                    if (m != null) {
                        val localIdx = m.groupValues[1].toIntOrNull()
                        val translated = m.groupValues[2].trim()
                        if (localIdx != null && localIdx in batch.indices && translated.isNotBlank()) {
                            val globalIdx = index + localIdx
                            result[globalIdx] = correctedSegs[globalIdx].copy(text = translated)
                        }
                    }
                }
            }
            index += batchSize
            if (index < correctedSegs.size) delay(2_000) // bloklar arası nefes: RPM koruması
        }
        applyTranslationDictionary(ctx, result)
    } catch (e: Exception) { Log.e("Translate", "Çeviri hatası", e); applyTranscriptDictionary(ctx, segs) }
}

/**
 * Deepgram deşifresini, ORİJİNAL SES kaydıyla karşılaştırarak Gemini'ye kontrol ettirir
 * ve yanlış duyulan/yazılan yerleri düzelttirir. Özellikle patoloji/tıp terimlerinde faydalı.
 *
 * - Küçük dosyalar (≤15MB) SDK ile inline gönderilir; büyükler Gemini Files API'ye
 *   yüklenir (2GB'a kadar) — böylece 20MB inline sınırı sorun olmaktan çıkar.
 * - Segmentler [n] numaralı ve zaman damgalı gönderilir; yanıt aynı numaralarla eşlenir,
 *   böylece zaman senkronizasyonu asla kaymaz. Model sadece metni düzeltir.
 * - Gemini'nin bildirdiği "yanlış => doğru" terim çiftleri otomatik tıbbi sözlüğe eklenir.
 *
 * @return Düzeltilmiş segment listesi + sözlüğe eklenen terim sayısı
 */
/** 429/kota hatası mı? (RESOURCE_EXHAUSTED, quota, rate limit) */
private fun isQuotaError(e: Exception): Boolean {
    val m = (e.message ?: "") + " " + (e.cause?.message ?: "")
    return m.contains("429") || m.contains("RESOURCE_EXHAUSTED", true) || m.contains("quota", true) || m.contains("rate limit", true)
}

/** Hata mesajındaki önerilen bekleme süresini (sn) çıkarır; yoksa null. */
private fun parseRetryDelaySec(e: Exception): Long? {
    val m = (e.message ?: "") + " " + (e.cause?.message ?: "")
    val r = Regex("""retry\w*\D{0,15}?(\d+)""", RegexOption.IGNORE_CASE).find(m)
    return r?.groupValues?.get(1)?.toLongOrNull()
}

/**
 * Ses dosyasından [startUs, endUs] aralığını YENİDEN KODLAMADAN keser (AAC/M4A).
 * Uzun kayıtlarda Gemini'ye tüm dosyayı değil sadece ilgili bölümü göndermek için:
 * hem çok daha hızlı hem de 429 kota hatasını büyük ölçüde önler.
 * AAC olmayan formatlarda null döner (o zaman tüm dosya gönderilir).
 */
private fun extractAudioChunk(ctx: Context, src: File, startUs: Long, endUs: Long): File? {
    var extractor: MediaExtractor? = null
    var muxer: MediaMuxer? = null
    val out = File(ctx.cacheDir, "verify_chunk_${System.currentTimeMillis()}.m4a")
    return try {
        extractor = MediaExtractor()
        extractor.setDataSource(src.absolutePath)
        var track = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { track = i; format = f; break }
        }
        if (track < 0) return null
        val trackMime = format!!.getString(MediaFormat.KEY_MIME) ?: ""
        // MediaMuxer MP4 kabına yalnızca AAC ses koyabilir
        if (!trackMime.contains("mp4a") && !trackMime.contains("aac", true)) return null
        extractor.selectTrack(track)
        extractor.seekTo(startUs.coerceAtLeast(0), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val dst = muxer.addTrack(format)
        muxer.start()
        val maxSize = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 262144
        val buffer = java.nio.ByteBuffer.allocate(maxOf(maxSize, 65536))
        val info = MediaCodec.BufferInfo()
        var firstPts = -1L
        var wrote = false
        while (true) {
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break
            val pts = extractor.sampleTime
            if (pts > endUs) break
            if (firstPts < 0) firstPts = pts
            info.set(0, size, pts - firstPts,
                if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            muxer.writeSampleData(dst, buffer, info)
            wrote = true
            extractor.advance()
        }
        muxer.stop()
        if (wrote && out.length() > 0) out else { out.delete(); null }
    } catch (e: Exception) {
        Log.e("AudioChunk", "Parça kesilemedi", e)
        try { out.delete() } catch (_: Exception) {}
        null
    } finally {
        try { muxer?.release() } catch (_: Exception) {}
        try { extractor?.release() } catch (_: Exception) {}
    }
}

suspend fun verifyTranscriptWithAudio(
    ctx: Context, modelName: String, key: String,
    audioFile: File, segs: List<TranscriptionSegment>,
    onProgress: (String) -> Unit = {}
): Triple<List<TranscriptionSegment>, Int, String?> = withContext(Dispatchers.IO) {
    if (segs.isEmpty()) return@withContext Triple(segs, 0, null)
    val mime = when (audioFile.extension.lowercase()) {
        "m4a", "mp4", "aac" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        else -> "audio/mpeg"
    }
    // STRATEJİ: Uzun kayıtlarda her blok için SADECE o bloğun ses dilimi kesilip gönderilir.
    // Böylece istek başına token sayısı küçülür → 429 kota hatası büyük ölçüde önlenir
    // ve kontrol çok daha hızlı biter. Dilim kesilemezse eski yol: 15MB altı inline,
    // üstü Files API (tembel yüklenir — yalnızca gerekirse).
    val useFilesApi = audioFile.length() > 15L * 1024 * 1024
    val client = OkHttpClient.Builder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.MINUTES)
        .writeTimeout(15, java.util.concurrent.TimeUnit.MINUTES)
        .readTimeout(15, java.util.concurrent.TimeUnit.MINUTES)
        .build()
    var fileUri: String? = null
    var inlineBytes: ByteArray? = null
    val model = GenerativeModel(modelName, key)
    val corrected = applyTranscriptDictionary(ctx, segs).toMutableList()
    val dictPairs = mutableListOf<Pair<String, String>>()
    val fixRegex = Regex("""^\s*D[UÜ]ZELTME\s*:\s*(.+?)\s*=>\s*(.+)${'$'}""", RegexOption.IGNORE_CASE)
    val lineRegex = Regex("""^\s*\[(\d+)\]\s*(.*)${'$'}""")
    val batchSize = 40
    var index = 0
    var partialError: String? = null
    val totalBatches = (corrected.size + batchSize - 1) / batchSize
    var batchNo = 0
    while (index < corrected.size && partialError == null) {
        batchNo++
        onProgress("Sesle kontrol: blok $batchNo/$totalBatches dinleniyor...")
        val batch = corrected.subList(index, minOf(index + batchSize, corrected.size))
        val numbered = batch.mapIndexed { i, s -> "[$i] (${s.timestampText}) ${s.text}" }.joinToString("\n")
        // Bu bloğun ses dilimini kes: blok başından 8 sn öncesi → sonraki bloğun başından 8 sn sonrası
        val sliceStartMs = (batch.first().startTimeMs - 8_000L).coerceAtLeast(0L)
        val sliceEndMs = if (index + batchSize < corrected.size)
            corrected[index + batchSize].startTimeMs + 8_000L
        else
            batch.last().startTimeMs + 30 * 60_000L  // son blok: dosya sonuna kadar (kesici EOF'ta durur)
        var chunkFile: File? = extractAudioChunk(ctx, audioFile, sliceStartMs * 1000, sliceEndMs * 1000)
        if (chunkFile != null && chunkFile.length() > 14L * 1024 * 1024) { chunkFile.delete(); chunkFile = null }
        val chunkBytes: ByteArray? = try { chunkFile?.readBytes() } catch (e: Exception) { null }
        try { chunkFile?.delete() } catch (_: Exception) {}
        val instruction = """
            Sen kıdemli bir patologsun ve aynı zamanda titiz bir deşifre editörüsün.
            Ekli SES kaydını DİNLE ve aşağıdaki otomatik deşifre (Deepgram) satırlarını
            sesle KARŞILAŞTIR. Yanlış duyulmuş/yazılmış kelimeleri, özellikle patoloji ve
            tıp terimlerini (organ, boya, antikor, tanı, morfoloji) DOĞRU haliyle düzelt.

            KATI KURALLAR:
            1. Her satır "[numara] (zaman) metin" biçiminde. Çıktıyı "[numara] düzeltilmiş metin"
               biçiminde, AYNI numara ve AYNI sırada ver. Satır ekleme/çıkarma/birleştirme YAPMA.
            2. Sadece GERÇEKTEN yanlış olan yerleri düzelt. Doğru satırları AYNEN geri yaz.
            3. Dili DEĞİŞTİRME (İngilizce ise İngilizce, Türkçe ise Türkçe bırak). Bu bir
               çeviri değil, deşifre düzeltmesidir.
            4. Emin olmadığın yeri UYDURMA; orijinal metni koru.
            5. Satırlardan sonra, düzelttiğin her TIBBİ TERİM için EN SONA şu biçimde ayrı
               satır ekle (sözlüğe kaydedilecek):
               DUZELTME: yanlış yazım => doğru yazım
               Sadece gerçek terim düzeltmeleri için ekle; büyük/küçük harf veya noktalama
               farkı için EKLEME. Düzeltme yoksa bu satırları hiç yazma.
            6. Bunlar dışında açıklama/not ekleme.

            DEŞİFRE SATIRLARI:
            $numbered
        """.trimIndent()
        val chunkNote = if (chunkBytes != null)
            "NOT: Ekli ses, TAM kaydın ${batch.first().timestampText} civarından başlayan BÖLÜMÜDÜR. Satırlardaki zamanlar tam kayda göredir.\n\n"
        else ""
        val finalInstruction = chunkNote + instruction

        // Kota/limit hatalarına karşı denemeler: 429'da hatanın önerdiği süre kadar bekle.
        // Kesin başarısızlıkta tüm işi ÇÖPE ATMA — o ana kadarki düzeltmeler korunur.
        var response: String? = null
        var attempt = 0
        while (response == null && attempt < 4 && partialError == null) {
            try {
                response = when {
                    chunkBytes != null ->
                        model.generateContent(content { blob("audio/mp4", chunkBytes); text(finalInstruction) }).text ?: ""
                    useFilesApi -> {
                        if (fileUri == null) {
                            onProgress("Ses Gemini'ye yükleniyor (tek seferlik)...")
                            fileUri = uploadAudioToGeminiFiles(client, key, audioFile, mime)
                            onProgress("Sesle kontrol: blok $batchNo/$totalBatches dinleniyor...")
                        }
                        geminiGenerateWithFileUri(client, modelName, key, fileUri!!, mime, finalInstruction)
                    }
                    else -> {
                        if (inlineBytes == null) inlineBytes = audioFile.readBytes()
                        model.generateContent(content { blob(mime, inlineBytes!!); text(finalInstruction) }).text ?: ""
                    }
                }
            } catch (e: Exception) {
                attempt++
                Log.e("VerifyAudio", "Blok kontrolü başarısız (deneme $attempt)", e)
                val quota = isQuotaError(e)
                if (attempt >= 4) {
                    partialError = if (quota)
                        "Gemini kotası doldu (429). İlk ${index} satırın düzeltmesi kaydedildi; bir süre sonra tekrar basarsanız kalan kısım da düzelir."
                    else
                        "Hata: ${e.localizedMessage ?: "bilinmiyor"}. İlk ${index} satırın düzeltmesi kaydedildi."
                } else {
                    val waitSec = if (quota) ((parseRetryDelaySec(e) ?: 55L) + 5L).coerceIn(15L, 120L) else if (attempt == 1) 5L else 35L
                    onProgress(if (quota) "Kota sınırı — ${waitSec} sn bekleniyor (blok $batchNo/$totalBatches)..." else "Hata, yeniden deneniyor...")
                    delay(waitSec * 1000)
                }
            }
        }
        (response ?: "").split("\n").forEach { rawLine ->
            val t = rawLine.trim()
            val fm = fixRegex.find(t)
            if (fm != null) {
                dictPairs.add(fm.groupValues[1].trim() to fm.groupValues[2].trim())
            } else {
                val m = lineRegex.find(t)
                if (m != null) {
                    val localIdx = m.groupValues[1].toIntOrNull()
                    val fixed = m.groupValues[2].trim()
                    if (localIdx != null && localIdx in batch.indices && fixed.isNotBlank()) {
                        val globalIdx = index + localIdx
                        corrected[globalIdx] = corrected[globalIdx].copy(text = fixed)
                    }
                }
            }
        }
        index += batchSize
        if (index < corrected.size && partialError == null) delay(2_500) // bloklar arası nefes: RPM koruması
    }
    val added = addToTranscriptDictionary(ctx, dictPairs)
    Triple(corrected, added, partialError)
}

/** Büyük ses dosyasını Gemini Files API'ye yükler, işlenmesini bekler; dosya URI'si döner. */
private suspend fun uploadAudioToGeminiFiles(client: OkHttpClient, key: String, audioFile: File, mime: String): String {
    // 1) Yükleme oturumu başlat (resumable)
    val startReq = Request.Builder()
        .url("https://generativelanguage.googleapis.com/upload/v1beta/files?key=$key")
        .header("X-Goog-Upload-Protocol", "resumable")
        .header("X-Goog-Upload-Command", "start")
        .header("X-Goog-Upload-Header-Content-Length", audioFile.length().toString())
        .header("X-Goog-Upload-Header-Content-Type", mime)
        .post("""{"file":{"display_name":"pathaudio"}}""".toRequestBody("application/json".toMediaType()))
        .build()
    val uploadUrl = client.newCall(startReq).execute().use { r ->
        if (!r.isSuccessful) throw IllegalStateException("Gemini'ye yükleme başlatılamadı (HTTP ${r.code})")
        r.header("X-Goog-Upload-URL") ?: throw IllegalStateException("Yükleme adresi alınamadı")
    }
    // 2) Dosyayı gönder (bellek dostu: byte dizisine çekmeden doğrudan dosyadan akıtılır)
    val upReq = Request.Builder().url(uploadUrl)
        .header("X-Goog-Upload-Offset", "0")
        .header("X-Goog-Upload-Command", "upload, finalize")
        .post(audioFile.asRequestBody(mime.toMediaType()))
        .build()
    val fileObj = client.newCall(upReq).execute().use { r ->
        if (!r.isSuccessful) throw IllegalStateException("Ses Gemini'ye yüklenemedi (HTTP ${r.code})")
        JSONObject(r.body?.string() ?: "{}").getJSONObject("file")
    }
    val fileName = fileObj.getString("name")   // "files/abc123"
    val fileUri = fileObj.getString("uri")
    var state = fileObj.optString("state", "PROCESSING")
    // 3) Dosyanın işlenmesini bekle (büyük seslerde 1-2 dk sürebilir)
    var tries = 0
    while (state == "PROCESSING" && tries < 90) {
        delay(2_000)
        val g = Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/$fileName?key=$key").get().build()
        state = client.newCall(g).execute().use { r -> JSONObject(r.body?.string() ?: "{}").optString("state", state) }
        tries++
    }
    if (state != "ACTIVE") throw IllegalStateException("Ses Gemini tarafında işlenemedi (durum: $state)")
    return fileUri
}

/** Files API'deki ses dosyası + talimat ile REST generateContent çağrısı; yanıt metnini döner. */
private fun geminiGenerateWithFileUri(client: OkHttpClient, modelName: String, key: String, fileUri: String, mime: String, instruction: String): String {
    val body = JSONObject().put("contents", JSONArray().put(
        JSONObject().put("parts", JSONArray()
            .put(JSONObject().put("file_data", JSONObject().put("mime_type", mime).put("file_uri", fileUri)))
            .put(JSONObject().put("text", instruction)))
    ))
    val req = Request.Builder()
        .url("https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=$key")
        .post(body.toString().toRequestBody("application/json".toMediaType()))
        .build()
    client.newCall(req).execute().use { r ->
        val raw = r.body?.string() ?: ""
        if (!r.isSuccessful) throw IllegalStateException("Gemini yanıt hatası (HTTP ${r.code})")
        val parts = JSONObject(raw).optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) sb.append(parts.optJSONObject(i)?.optString("text") ?: "")
        return sb.toString()
    }
}

/** Gemini'nin bildirdiği "yanlış => doğru" terim çiftlerini tıbbi sözlüğe ekler; eklenen sayısını döner. */
/**
 * Sözlüğe kelime bazlı giriş kuralı:
 * - Anahtar ve değer YALNIZCA kısa kelime/ifade olmalı (en fazla 3 kelime ve 40 karakter).
 * - Uzun cümleler sözlüğe eklenmez; çünkü "kelime -> kelime" eşlemesi bozulur ve
 *   liste şişer. Gemini uzun cümleler döndürürse burada filtrelenirler.
 */
private fun isDictionaryWordShort(s: String): Boolean {
    val t = s.trim()
    if (t.length < 3 || t.length > 40) return false
    val words = t.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.size > 3) return false
    // Noktalama bitişi (. ! ?) genellikle cümle demektir; kabul etme
    if (Regex("[.!?]$").containsMatchIn(t)) return false
    return true
}

/**
 * Uzun cümle çiftinden gerçekten DEĞİŞEN kelimeleri ayıklar (kelime bazlı sözlük için).
 * Örn: "kristal viole boyanması" => "kristal viyole boyanması" → sadece "viole => viyole" alınır.
 * Kelime sayıları eşit değilse güvenli eşleme yapılamaz, boş döner.
 */
private fun extractWordDiffs(wrongSentence: String, rightSentence: String): List<Pair<String, String>> {
    val a = wrongSentence.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val b = rightSentence.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (a.isEmpty() || a.size != b.size) return emptyList()
    val punct = ".,;:!?()\"'".toCharArray()
    val diffs = mutableListOf<Pair<String, String>>()
    for (idx in a.indices) {
        val wa = a[idx].trim(*punct)
        val wb = b[idx].trim(*punct)
        if (wa.length >= 3 && wb.length >= 3 && !wa.equals(wb, ignoreCase = true)) diffs.add(wa to wb)
    }
    return diffs.take(5) // tek cümleden en fazla 5 kelime çifti
}

fun addToTranscriptDictionary(ctx: Context, pairs: List<Pair<String, String>>): Int {
    if (pairs.isEmpty()) return 0
    val sp = ctx.getSharedPreferences("MedicalDictionaryTranscript", Context.MODE_PRIVATE)
    val d = JSONObject(sp.getString("dictionary_entries", "{}") ?: "{}")
    var added = 0
    pairs.forEach { (w, r) ->
        // Kısa girdiler doğrudan; uzun cümlelerden ise sadece değişen kelime çiftleri ayıklanır
        val candidates = if (isDictionaryWordShort(w) && isDictionaryWordShort(r)) listOf(w.trim() to r.trim())
                         else extractWordDiffs(w, r).filter { isDictionaryWordShort(it.first) && isDictionaryWordShort(it.second) }
        candidates.forEach { (wrong, right) ->
            if (!wrong.equals(right, ignoreCase = true) && !d.has(wrong)) {
                d.put(wrong, right); added++
            }
        }
    }
    if (added > 0) sp.edit().putString("dictionary_entries", d.toString()).apply()
    return added
}

/**
 * Terimi yalnızca kelime başında değiştirir; "mit" girişi "limit" kelimesine dokunmaz.
 * 5 ve daha uzun girişlerde Türkçe ekler korunur ("violenin" → "viyolenin"),
 * daha kısa girişlerde kelimenin tamamı eşleşmelidir.
 */
fun replaceTerm(text: String, wrong: String, right: String): String {
    val key = wrong.trim()
    if (key.isEmpty()) return text
    val end = if (key.length >= 5) "" else "(?![\\p{L}\\p{N}])"
    return Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(key) + end, RegexOption.IGNORE_CASE)
        .replace(text) { right }
}

private fun applyDictionary(ctx: Context, prefsName: String, segs: List<TranscriptionSegment>): List<TranscriptionSegment> {
    val d = JSONObject(ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString("dictionary_entries", "{}") ?: "{}")
    val entries = d.keys().asSequence().map { it to d.getString(it) }.toList()
    if (entries.isEmpty()) return segs
    return segs.map { s -> s.copy(text = entries.fold(s.text) { t, (wrong, right) -> replaceTerm(t, wrong, right) }) }
}

fun applyTranscriptDictionary(ctx: Context, segs: List<TranscriptionSegment>): List<TranscriptionSegment> =
    applyDictionary(ctx, "MedicalDictionaryTranscript", segs)

/** Ayarlar'daki Çeviri Sözlüğü; kapalıysa metne dokunmaz. */
fun applyTranslationDictionary(ctx: Context, segs: List<TranscriptionSegment>): List<TranscriptionSegment> =
    if (ctx.getSharedPreferences("PathAudioPrefs", Context.MODE_PRIVATE).getBoolean("translate_dict_enabled", true))
        applyDictionary(ctx, "MedicalDictionaryTranslation", segs)
    else segs

suspend fun extractKnowledgeArchive(modelName: String, key: String, segs: List<TranscriptionSegment>): List<KnowledgeEntry> = withContext(Dispatchers.IO) {
    try {
        val model = GenerativeModel(modelName, key)
        val r = model.generateContent("JSON extract: systemOrOrgan, findings, diagnosis:\n\n${segs.joinToString("\n") { it.text }}").text?.replace("```json", "")?.replace("```", "")?.trim() ?: "[]"
        val a = org.json.JSONArray(r); (0 until a.length()).map { i -> val o = a.getJSONObject(i); KnowledgeEntry(o.optString("systemOrOrgan"), o.optString("findings"), o.optString("diagnosis") ) }
    } catch (e: Exception) { emptyList() }
}

// Deepgram JSON yanıtını ortak şekilde segmentlere çevirir (dosya ve URL yolları paylaşır).
private fun parseDeepgramResponse(bodyStr: String): List<TranscriptionSegment> {
    val results = JSONObject(bodyStr).getJSONObject("results").getJSONArray("channels").getJSONObject(0).getJSONArray("alternatives").getJSONObject(0)
    val segs = mutableListOf<TranscriptionSegment>()
    // 1) Tercih: paragraf/cümle yapısı (smart_format açıkken genellikle var)
    if (results.has("paragraphs")) {
        try {
            val ps = results.getJSONObject("paragraphs").getJSONArray("paragraphs")
            for (i in 0 until ps.length()) {
                val p = ps.getJSONObject(i); val ss = p.getJSONArray("sentences")
                for (j in 0 until ss.length()) {
                    val s = ss.getJSONObject(j); val st = (s.getDouble("start") * 1000).toLong()
                    val txt = s.optString("text", "").trim()
                    if (txt.isNotBlank()) segs.add(TranscriptionSegment(st, formatTime(st), "K${p.optInt("speaker", 0)}", txt))
                }
            }
        } catch (e: Exception) { /* aşağıdaki yedek yöntemlere düş */ }
    }
    // 2) Yedek: kelime listesinden zaman damgalı satırlar üret (paragraphs gelmezse)
    if (segs.isEmpty() && results.has("words")) {
        try {
            val words = results.getJSONArray("words")
            var curStart = -1L; val sb = StringBuilder(); var count = 0
            for (i in 0 until words.length()) {
                val w = words.getJSONObject(i)
                val word = w.optString("punctuated_word", w.optString("word", ""))
                if (word.isBlank()) continue
                if (curStart < 0) curStart = (w.getDouble("start") * 1000).toLong()
                sb.append(word).append(' '); count++
                val sentenceEnd = word.endsWith(".") || word.endsWith("?") || word.endsWith("!")
                if (count >= 14 || sentenceEnd) {
                    segs.add(TranscriptionSegment(curStart, formatTime(curStart), "K0", sb.toString().trim()))
                    sb.clear(); count = 0; curStart = -1L
                }
            }
            if (sb.isNotBlank() && curStart >= 0) segs.add(TranscriptionSegment(curStart, formatTime(curStart), "K0", sb.toString().trim()))
        } catch (e: Exception) { /* son yedeğe düş */ }
    }
    // 3) Son yedek: düz transkript metni (tek satır)
    if (segs.isEmpty()) {
        val t = results.optString("transcript", "").trim()
        if (t.isNotBlank()) segs.add(TranscriptionSegment(0, "[00:00]", "K0", t))
    }
    return segs.filter { it.text.isNotBlank() }
}

suspend fun transcribeDeepgram(key: String, file: File, lang: String): List<TranscriptionSegment> = withContext(Dispatchers.IO) {
    val c = OkHttpClient.Builder().connectTimeout(15, java.util.concurrent.TimeUnit.MINUTES).writeTimeout(15, java.util.concurrent.TimeUnit.MINUTES).readTimeout(15, java.util.concurrent.TimeUnit.MINUTES).build()
    val r = Request.Builder().url("https://api.deepgram.com/v1/listen?model=nova-2&language=$lang&smart_format=true&diarize=true&punctuate=true").addHeader("Authorization", "Token $key").post(file.asRequestBody("audio/*".toMediaType())).build()
    try {
        c.newCall(r).execute().use { resp ->
            val respBody = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw IOException("Deepgram hatası (${resp.code}): $respBody")
            parseDeepgramResponse(respBody)
        }
    } catch (e: SocketTimeoutException) { throw IOException("Bağlantı zaman aşımına uğradı. Dosya çok büyük olabilir veya internetiniz yavaş.") } catch (e: UnknownHostException) { throw IOException("İnternet bağlantısı yok veya Deepgram'a ulaşılamıyor.") } catch (e: Exception) { throw e }
}

suspend fun getDeepgramBalance(key: String, client: OkHttpClient): String? = withContext(Dispatchers.IO) {
    try {
        val projectRequest = Request.Builder().url("https://api.deepgram.com/v1/projects").addHeader("Authorization", "Token $key").get().build()
        client.newCall(projectRequest).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val projects = JSONObject(resp.body?.string() ?: "").getJSONArray("projects"); if (projects.length() == 0) return@withContext null
            val projectId = projects.getJSONObject(0).getString("project_id")
            val balanceRequest = Request.Builder().url("https://api.deepgram.com/v1/projects/$projectId/balances").addHeader("Authorization", "Token $key").get().build()
            client.newCall(balanceRequest).execute().use { bResp ->
                if (!bResp.isSuccessful) return@withContext null
                val balances = JSONObject(bResp.body?.string() ?: "").getJSONArray("balances"); var total = 0.0; for (i in 0 until balances.length()) { total += balances.getJSONObject(i).getDouble("amount") }; String.format("%.2f", total)
            }
        }
    } catch (e: Exception) { Log.e("DeepgramBalance", "Error", e); null }
}

@androidx.annotation.OptIn(UnstableApi::class)
suspend fun compressAudio(ctx: Context, input: File, output: File) {
    val def = CompletableDeferred<Unit>()
    withContext(Dispatchers.Main) {
        val t = Transformer.Builder(ctx).setAudioMimeType(MimeTypes.AUDIO_AAC).build()
        t.addListener(object : Transformer.Listener {
            override fun onCompleted(c: Composition, r: ExportResult) { def.complete(Unit) }
            override fun onError(c: Composition, r: ExportResult, e: ExportException) { def.completeExceptionally(e) }
        })
        t.start(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(input))).setRemoveVideo(true).build(), output.absolutePath)
    }
    def.await()
}

fun formatTime(ms: Long): String { val s = (ms / 1000) % 60; val m = (ms / 60000) % 60; val h = ms / 3600000; return if (h > 0) String.format("%02d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s) }

@Composable
fun BackgroundWrapper(sel: Int, content: @Composable () -> Unit) { Box(Modifier.fillMaxSize()) { content() } }

fun createBackupZip(ctx: Context, out: java.io.OutputStream) {
    ZipOutputStream(out).use { z ->
        val db = ctx.getDatabasePath("path_audio_database")
        if (db.exists()) { addToZip(db, "db", z); listOf("-shm", "-wal").forEach { s -> File(db.path + s).apply { if (exists()) addToZip(this, "db$s", z) } } }
        File(ctx.filesDir, "recordings").apply { if (exists()) listFiles()?.forEach { addToZip(it, "rec/${it.name}", z) } }
        // Yerel videolar + not resimleri + not içerikleri de yedeğe dahil
        File(ctx.filesDir, "videos").apply { if (exists()) listFiles()?.forEach { addToZip(it, "vid/${it.name}", z) } }
        File(ctx.filesDir, "note_images").apply { if (exists()) listFiles()?.forEach { addToZip(it, "noteimg/${it.name}", z) } }
        val notesJson = ctx.getSharedPreferences("AppNotes", Context.MODE_PRIVATE).getString("notes_json", "[]") ?: "[]"
        z.putNextEntry(ZipEntry("notes.json")); z.write(notesJson.toByteArray(Charsets.UTF_8)); z.closeEntry()
        val foldersJson = ctx.getSharedPreferences("AppNotes", Context.MODE_PRIVATE).getString("folders_json", "[]") ?: "[]"
        z.putNextEntry(ZipEntry("note_folders.json")); z.write(foldersJson.toByteArray(Charsets.UTF_8)); z.closeEntry()
    }
}
private fun addToZip(f: File, p: String, z: ZipOutputStream) { z.putNextEntry(ZipEntry(p)); FileInputStream(f).use { it.copyTo(z) }; z.closeEntry() }
fun restoreBackupZip(ctx: Context, ins: InputStream) {
    val tmp = File(ctx.cacheDir, "restore_temp").apply { deleteRecursively(); mkdirs() }
    ZipInputStream(ins).use { z ->
        var e = z.nextEntry
        while (e != null) {
            val dest = File(tmp, e.name); dest.parentFile?.mkdirs()
            FileOutputStream(dest).use { z.copyTo(it) }; z.closeEntry(); e = z.nextEntry
        }
    }
    val dbFile = ctx.getDatabasePath("path_audio_database")
    File(tmp, "db").apply { if (exists()) copyTo(dbFile, true) }
    File(tmp, "db-shm").apply { if (exists()) copyTo(File(dbFile.path + "-shm"), true) }
    File(tmp, "db-wal").apply { if (exists()) copyTo(File(dbFile.path + "-wal"), true) }
    File(tmp, "rec").apply { if (exists() && isDirectory) { val r = File(ctx.filesDir, "recordings").apply { mkdirs() }; listFiles()?.forEach { it.copyTo(File(r, it.name), true) } } }
    File(tmp, "vid").apply { if (exists() && isDirectory) { val r = File(ctx.filesDir, "videos").apply { mkdirs() }; listFiles()?.forEach { it.copyTo(File(r, it.name), true) } } }
    File(tmp, "noteimg").apply { if (exists() && isDirectory) { val r = File(ctx.filesDir, "note_images").apply { mkdirs() }; listFiles()?.forEach { it.copyTo(File(r, it.name), true) } } }

    // --- Path Correction Logic ---
    val currentPackageName = ctx.packageName
    val currentBaseDir = "/data/user/0/$currentPackageName/files"
    
    // 1. Correct database paths
    if (dbFile.exists()) {
        try {
            val db = android.database.sqlite.SQLiteDatabase.openDatabase(dbFile.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE)
            val cursor = db.rawQuery("SELECT id, audioFilePath FROM history_table", null)
            if (cursor.moveToFirst()) {
                do {
                    val id = cursor.getString(0)
                    val oldPath = cursor.getString(1)
                    if (oldPath != null && oldPath.contains("/data/user/0/")) {
                        // Replace the old package part with current package name
                        // Old format usually: /data/user/0/com.old.pkg/files/rec/file.mp3
                        val newPath = oldPath.replace(Regex("""/data/user/0/[^/]+/files"""), currentBaseDir)
                        if (newPath != oldPath) {
                            db.execSQL("UPDATE history_table SET audioFilePath = ? WHERE id = ?", arrayOf(newPath, id))
                        }
                    }
                } while (cursor.moveToNext())
            }
            cursor.close()
            db.close()
        } catch (e: Exception) { Log.e("PathAudioRestore", "DB Path fix error", e) }
    }

    File(tmp, "notes.json").apply {
        if (exists()) {
            // Not resim yolları cihazdan cihaza değişebilir: dosya adlarını koruyup yeni klasöre göre düzelt
            try {
                val raw = readText(Charsets.UTF_8)
                val arr = org.json.JSONArray(raw)
                val imgDir = File(ctx.filesDir, "note_images")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val imgDir = File(ctx.filesDir, "note_images")
                    if (o.has("imagePaths")) {
                        val pArr = o.getJSONArray("imagePaths")
                        val newArr = org.json.JSONArray()
                        for (j in 0 until pArr.length()) {
                            val name = File(pArr.getString(j)).name
                            newArr.put(File(imgDir, name).absolutePath)
                        }
                        o.put("imagePaths", newArr)
                    } else if (o.has("imagePath") && !o.isNull("imagePath")) {
                        val name = File(o.getString("imagePath")).name
                        o.put("imagePath", File(imgDir, name).absolutePath)
                    }
                }
                ctx.getSharedPreferences("AppNotes", Context.MODE_PRIVATE).edit().putString("notes_json", arr.toString()).apply()
            } catch (e: Exception) { /* notlar okunamazsa mevcutlar korunur */ }
        }
    }
    File(tmp, "note_folders.json").apply {
        if (exists()) {
            try {
                val raw = readText(Charsets.UTF_8)
                org.json.JSONArray(raw) // geçerlilik kontrolü
                ctx.getSharedPreferences("AppNotes", Context.MODE_PRIVATE).edit().putString("folders_json", raw).apply()
            } catch (e: Exception) { /* klasörler okunamazsa mevcutlar korunur */ }
        }
    }
}

suspend fun saveHistory(ctx: Context, list: List<HistoryItem>) { val dao = AppDatabase.getDatabase(ctx).historyDao(); list.forEach { dao.insertHistory(HistoryEntity(it.id, it.date, it.fileName, Json.encodeToString(it.segments), it.audioFilePath, Json.encodeToString(it.knowledgeArchive))) } }
suspend fun deleteHistoryItem(ctx: Context, id: String) { AppDatabase.getDatabase(ctx).historyDao().deleteHistory(HistoryEntity(id, 0, "", "", null, null)) }
suspend fun loadHistory(ctx: Context): List<HistoryItem> = AppDatabase.getDatabase(ctx).historyDao().getAllHistory().map { HistoryItem(it.id, it.date, it.fileName, Json.decodeFromString(it.segmentsJson), it.audioFilePath, if (it.knowledgeArchiveJson != null) Json.decodeFromString(it.knowledgeArchiveJson) else emptyList()) }
suspend fun saveNote(ctx: Context, e: KnowledgeEntry) { AppDatabase.getDatabase(ctx).historyDao().insertNote(NoteEntity(System.currentTimeMillis().toString(), System.currentTimeMillis(), e.systemOrOrgan, e.findings, e.diagnosis)) }
suspend fun deleteNote(ctx: Context, e: KnowledgeEntry) { val dao = AppDatabase.getDatabase(ctx).historyDao(); dao.getAllNotes().find { it.diagnosis == e.diagnosis && it.findings == e.findings }?.let { dao.deleteNote(it) } }
suspend fun loadNotes(ctx: Context): List<NoteEntity> = AppDatabase.getDatabase(ctx).historyDao().getAllNotes()

fun getUriFileName(context: Context, uri: Uri): String? {
    var result: String? = null
    if (uri.scheme == "content") {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        try {
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index != -1) {
                    result = cursor.getString(index)
                }
            }
        } finally {
            cursor?.close()
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/')
        if (cut != null && cut != -1) {
            result = result.substring(cut + 1)
        }
    }
    return result
}
