package com.example.pathaudiotranscriber

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Close
import android.provider.Settings
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Videosuz mod: YouTube'u UYGULAMA İÇİNDE oynatmayı bırakıyoruz (152 hatası ve YouTube ToS
 * nedeniyle güvenilir değil). Bunun yerine:
 *   - Kullanıcı split-screen'de YouTube'u üstte açar.
 *   - Bu ekran altta yalnızca Türkçe altyazıyı + kendi oynatma sayacını gösterir.
 *   - "YouTube'da Aç + Başlat" tek tuşla: videoyu YouTube uygulamasında açar VE 3 sn geri
 *     sayımın ardından dahili sayacı başlatır; böylece iki tuşa aynı anda basmaya gerek kalmaz.
 */
@Composable
fun YoutubePlayerScreen(
    videoId: String,
    segments: List<TranscriptionSegment>,
    needsTranslation: Boolean,   // altyazı hâlâ İngilizce mi (çeviri yapılmadı mı)
    isTranslating: Boolean,      // şu an çeviri sürüyor mu
    onTranslateNow: () -> Unit,  // toplu "Türkçe'ye Çevir" butonu
    isMerging: Boolean = false,          // Gemini cümle birleştirme sürüyor mu
    onMergeNow: () -> Unit = {},         // kelime kelime altyazıyı cümlelere birleştir
    messages: List<ChatMessage> = emptyList(),
    isTyping: Boolean = false,
    onSendMessage: (String) -> Unit = {},
    onQuickAction: (String) -> Unit = {},
    onAddToNote: (String) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current

    // Sistem geri tuşu ekranı kapatsın
    BackHandler(enabled = true) { onBack() }

    // AI Paneli durumu
    var showAIPanel by remember { mutableStateOf(false) }

    // Yüzen altyazı (iç saatli): ekran kapanırken pencereyi de kapat
    var floatingMode by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { FloatingTranscript.hide() } }

    // Dahili sayaç durumu (tamamen manuel; gerçek oynatıcı yok)
    var isPlaying by remember { mutableStateOf(false) }
    var currentSeconds by remember { mutableFloatStateOf(0f) }
    var countdown by remember { mutableIntStateOf(0) }  // 0 = geri sayım yok

    // Altyazının kapsadığı toplam süre (seekbar üst sınırı)
    val maxSec = remember(segments) {
        (segments.lastOrNull()?.startTimeMs ?: 0L) / 1000f + 5f
    }.coerceAtLeast(1f)

    // Manuel oynatma zamanlayıcısı
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            delay(200)
            currentSeconds += 0.2f
            if (currentSeconds >= maxSec) { isPlaying = false }
        }
    }

    // 3-2-1 geri sayım: bitince sayacı başlat (kullanıcı bu sürede YouTube'a geçip videoyu oynatır)
    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000)
            countdown -= 1
            if (countdown == 0) { currentSeconds = 0f; isPlaying = true }
        }
    }

    // Aktif altyazı indeksi
    val currentMs = (currentSeconds * 1000).toLong()
    val activeIndex by remember(currentMs, segments) {
        derivedStateOf { segments.indexOfLast { it.startTimeMs <= currentMs } }
    }

    // Aktif satıra otomatik kaydır
    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex) {
        if (activeIndex in segments.indices) {
            listState.animateScrollToItem(activeIndex.coerceAtLeast(0))
        }
    }

    fun seekTo(sec: Float) { currentSeconds = sec.coerceIn(0f, maxSec) }
    fun openYoutube() {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(i) }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Üst çubuk: geri + başlık + YouTube'da Aç
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = onBack,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
                Spacer(Modifier.width(6.dp))
                Text(
                    "Altyazı",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                // KOMPAKT ARAÇLAR: Birleştir + Çevir + Yüzen Altyazı + Tarayıcı + YouTube (az yer kaplar)
                if (isMerging) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                } else {
                    IconButton(onClick = onMergeNow, enabled = !isTranslating, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.AutoFixHigh, "Cümlelere birleştir", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (isTranslating) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                } else {
                    IconButton(onClick = onTranslateNow, enabled = !isMerging, modifier = Modifier.size(38.dp)) {
                        Icon(
                            Icons.Default.Translate, "Türkçe'ye çevir", Modifier.size(20.dp),
                            tint = if (needsTranslation) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
                // Yüzen altyazı: YouTube tam ekrandayken bile üstte duran, iç saatli pencere
                IconButton(onClick = {
                    if (floatingMode) {
                        FloatingTranscript.hide(); floatingMode = false
                    } else if (!Settings.canDrawOverlays(context)) {
                        Toast.makeText(context, "Önce 'Diğer uygulamaların üzerinde göster' iznini verin, sonra tekrar basın.", Toast.LENGTH_LONG).show()
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                        }
                    } else if (segments.isEmpty()) {
                        Toast.makeText(context, "Gösterilecek altyazı yok.", Toast.LENGTH_SHORT).show()
                    } else {
                        isPlaying = false  // ekrandaki sayaç dursun, saat artık yüzen pencerede
                        FloatingTranscript.showWithClock(
                            context, segments,
                            startMs = (currentSeconds * 1000).toLong(),
                            startPlaying = false
                        ) { lastMs, wasPlaying ->
                            currentSeconds = lastMs / 1000f
                            isPlaying = wasPlaying
                            floatingMode = false
                        }
                        floatingMode = true
                        Toast.makeText(context, "Yüzen altyazı açık. YouTube'a geç, videoyu başlat ve penceredeki ▶ ile eşle; ±1/5/10 tuşlarıyla ince ayar yap. ⚙ kontrolleri gizler.", Toast.LENGTH_LONG).show()
                    }
                }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.PictureInPictureAlt, "Yüzen altyazı", Modifier.size(20.dp),
                        tint = if (floatingMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                }
                IconButton(onClick = { openTranscriptInBrowser(context, videoId, segments) }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.Language, "Tarayıcıda aç", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
                }
                IconButton(onClick = { openYoutube() }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.OpenInNew, "YouTube'da aç", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
                }
                IconButton(onClick = { showAIPanel = !showAIPanel }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.SmartToy, "AI Asistan", Modifier.size(20.dp), tint = if (showAIPanel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                }
            }

            // Split ekran düzeni: kullanıcı YouTube penceresini ekranın üstüne yerleştirir.
            val spacePrefs = remember { context.getSharedPreferences("AppSettings", android.content.Context.MODE_PRIVATE) }
            var topSpaceMode by remember { mutableIntStateOf(spacePrefs.getInt("yt_top_space_mode", 2)) }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Üst boşluk:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.width(8.dp))
                listOf("Kapalı", "Küçük", "Orta", "Büyük").forEachIndexed { i, label ->
                    Box(
                        Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (topSpaceMode == i) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .clickable { topSpaceMode = i; spacePrefs.edit().putInt("yt_top_space_mode", i).apply() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(label, fontSize = 11.sp, fontWeight = if (topSpaceMode == i) FontWeight.Bold else FontWeight.Normal,
                            color = if (topSpaceMode == i) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.outline)
                    }
                }
            }
            val topWeight = when (topSpaceMode) { 1 -> 0.25f; 2 -> 0.5f; 3 -> 0.7f; else -> 0f }
            if (topWeight > 0f) Spacer(Modifier.weight(topWeight))

            // Kompakt durum ipuçları: büyük kartların yerine tek satırlık ince bilgiler
            if (needsTranslation && !isTranslating) {
                Text(
                    "Altyazı İngilizce — üstteki kırmızı çeviri tuşuyla Türkçe'ye çevir.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                )
            }
            if (isMerging || isTranslating) {
                Text(
                    if (isMerging) "Gemini cümleleri birleştiriyor... (uzun videoda 1-2 dk sürebilir)"
                    else "Gemini Türkçe'ye çeviriyor... (uzun videoda 1-2 dk sürebilir)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                )
            }

            // Senkron başlatma yardımcısı: "YouTube'da Aç + 3sn sonra Başlat"
            var showSplitInfo by remember { mutableStateOf(false) }
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (countdown > 0)
                            "YouTube'a geç ve videoyu oynat. Sayaç $countdown sn içinde başlıyor..."
                        else
                            "Videoyu YouTube'da açıp, aşağıdaki tuşla altyazıyı senkron başlat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { openYoutube(); countdown = 3 },
                        enabled = countdown == 0,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Aç + Başlat", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    IconButton(onClick = { showSplitInfo = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Info, "Nasıl kullanılır?", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
            }
            if (showSplitInfo) {
                AlertDialog(
                    onDismissRequest = { showSplitInfo = false },
                    title = { Text("Altyazıyı YouTube ile birlikte izleme") },
                    text = {
                        Text(
                            "Video YouTube uygulamasında oynadığı için altyazıyı birlikte görmenin iki yolu var:\n\n" +
                            "1) BÖLÜNMÜŞ EKRAN (split): Son uygulamalar tuşuna basın, bu uygulamanın simgesine dokunup " +
                            "\"Bölünmüş ekran\" seçin, alt yarıya YouTube'u açın. Üstte altyazı, altta video akar.\n\n" +
                            "2) YÜZEN ALTYAZI (önerilen): Üstteki pencere simgesine dokunun — altyazı küçük bir kutu olarak " +
                            "YouTube'un ÜZERİNDE durur; tam ekranda bile çalışır, sürükleyip boyutlandırabilirsiniz.\n\n" +
                            "Her iki yöntemde de \"Aç + Başlat\" ile senkron başlatabilir, -/+ tuşlarıyla ince ayar yapabilirsiniz."
                        )
                    },
                    confirmButton = { TextButton(onClick = { showSplitInfo = false }) { Text("Anladım") } }
                )
            }

            // Oynatma kontrol çubuğu (her zaman görünür — dahili sayaç)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        SeekButton("-10") { seekTo(currentSeconds - 10) }
                        SeekButton("-5") { seekTo(currentSeconds - 5) }
                        SeekButton("-1") { seekTo(currentSeconds - 1) }
                        FilledIconButton(
                            onClick = { isPlaying = !isPlaying },
                            modifier = Modifier.size(68.dp)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                if (isPlaying) "Duraklat" else "Oynat",
                                Modifier.size(40.dp)
                            )
                        }
                        SeekButton("+1") { seekTo(currentSeconds + 1) }
                        SeekButton("+5") { seekTo(currentSeconds + 5) }
                        SeekButton("+10") { seekTo(currentSeconds + 10) }
                        IconButton(onClick = { isPlaying = false; currentSeconds = 0f }) {
                            Icon(Icons.Default.RestartAlt, "Başa sar")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${fmt(currentSeconds)} / ${fmt(maxSec)}  •  Kalan ${fmt((maxSec - currentSeconds).coerceAtLeast(0f))}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = currentSeconds.coerceIn(0f, maxSec),
                            onValueChange = { seekTo(it) },
                            valueRange = 0f..maxSec,
                            modifier = Modifier.weight(1f).padding(start = 10.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // Altyazı listesi (ekranın alt yarısı)
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(0.5f).padding(horizontal = 16.dp),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 16.dp)
            ) {
                itemsIndexed(segments) { index, seg ->
                    val isActive = index == activeIndex
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isActive) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                        onClick = { seekTo(seg.startTimeMs / 1000f) }  // satıra dokununca o ana atla
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = if (isActive) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    seg.timestampText,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                    color = if (isActive) Color.White
                                            else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                seg.text,
                                fontSize = if (isActive) 18.sp else 15.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = LocalContentColor.current
                            )
                        }
                    }
                }
            }
        }

        // AI Paneli (AnimatedVisibility ile)
        androidx.compose.animation.AnimatedVisibility(
            visible = showAIPanel && segments.isNotEmpty(),
            enter = androidx.compose.animation.expandVertically(expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(),
            exit  = androidx.compose.animation.shrinkVertically(shrinkTowards = Alignment.Top) + androidx.compose.animation.fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).zIndex(20f)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.55f),
                shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
                tonalElevation = 16.dp,
                shadowElevation = 24.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.statusBarsPadding()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.SmartToy, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "AI Asistan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showAIPanel = false }) {
                            Icon(Icons.Default.Close, "Kapat")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    AIAssistantTab(messages, isTyping, onSendMessage, onQuickAction, onAddToNote = onAddToNote)
                }
            }
        }
    }
}

/** Saniyeyi mm:ss biçimine çevirir */
private fun fmt(totalSec: Float): String {
    val s = totalSec.toInt().coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

/** HTML özel karakterlerini güvenli hale getirir */
private fun escapeHtml(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

/**
 * Seekin tarzı yerel HTML sayfası üretir: üstte YouTube'un resmi gömme oynatıcısı (yapışkan),
 * altta tıklanabilir zaman damgalı altyazı listesi. Zamana dokununca video o saniyeden oynar.
 * Video indirilmez; YouTube'un resmi embed iframe'i kullanılır (kurallara uygun).
 */
private fun buildBrowserHtml(videoId: String, segments: List<TranscriptionSegment>): String {
    val rows = StringBuilder()
    segments.forEach { seg ->
        val sec = seg.startTimeMs / 1000.0
        rows.append("<div class=\"seg\" data-start=\"$sec\"><a class=\"t\" onclick=\"seek($sec)\">${escapeHtml(seg.timestampText)}</a>${escapeHtml(seg.text)}</div>\n")
    }
    return """
<!doctype html><html lang="tr"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>PathAudio — Video + Altyazı</title>
<style>
body{margin:0;background:#0f1115;color:#e6e6e6;font-family:sans-serif}
.video{position:sticky;top:0;background:#000;z-index:5;box-shadow:0 4px 16px rgba(0,0,0,.6)}
.video .box{position:relative;padding-top:56.25%}
.video iframe{position:absolute;top:0;left:0;width:100%;height:100%;border:0}
.bar{display:flex;align-items:center;justify-content:space-between;padding:8px 14px}
.hint{font-size:12px;margin:0;color:#9aa4b2}
#auto{border:0;border-radius:10px;padding:7px 12px;font-size:12px;font-weight:bold;cursor:pointer}
#auto.on{background:#2b4a86;color:#dbe7ff}
#auto.off{background:#2a2e38;color:#9aa4b2}
.list{padding:0 12px 24px 12px}
.seg{background:#1a1e27;border-radius:12px;padding:10px 12px;margin-bottom:8px;line-height:1.55;font-size:15px;border-left:4px solid transparent;transition:background .25s,border-color .25s}
.seg.active{background:#223354;border-left-color:#7fb0ff}
.t{color:#7fb0ff;font-weight:bold;margin-right:10px;cursor:pointer}
/* YATAY MOD: video solda sabit, altyazılar sağda kayar (aksi halde video tüm ekranı kaplıyordu) */
@media (orientation: landscape){
  .video{position:fixed;top:0;left:0;width:52vw;height:100vh;box-shadow:none}
  .video .box{padding-top:0;height:100vh}
  .bar{margin-left:52vw}
  .list{margin-left:52vw}
}
</style></head><body>
<div class="video"><div class="box"><div id="yt"></div></div></div>
<div class="bar">
<p class="hint">Video oynarken aktif satır vurgulanır. Zamana dokununca o saniyeye atlar.</p>
<button id="auto" class="on" onclick="toggleAuto()">Kaydırma: AÇIK</button>
</div>
<div class="list">
$rows
</div>
<script>
// YouTube resmi IFrame Player API — senkron vurgulama için oynatma zamanını okur (indirme yok)
var tag=document.createElement('script');tag.src='https://www.youtube.com/iframe_api';document.head.appendChild(tag);
var player=null;
function onYouTubeIframeAPIReady(){
  player=new YT.Player('yt',{videoId:'$videoId',playerVars:{playsinline:1,rel:0}});
}
var autoScroll=true;
function toggleAuto(){
  autoScroll=!autoScroll;
  var b=document.getElementById('auto');
  b.textContent='Kaydırma: '+(autoScroll?'AÇIK':'KAPALI');
  b.className=autoScroll?'on':'off';
}
var segs=document.getElementsByClassName('seg');
var current=-1;
setInterval(function(){
  if(!player||!player.getCurrentTime)return;
  var t=player.getCurrentTime();
  var idx=-1;
  for(var i=0;i<segs.length;i++){
    if(parseFloat(segs[i].getAttribute('data-start'))<=t){idx=i;}else{break;}
  }
  if(idx!==current){
    if(current>=0){segs[current].classList.remove('active');}
    if(idx>=0){
      segs[idx].classList.add('active');
      if(autoScroll){segs[idx].scrollIntoView({block:'center',behavior:'smooth'});}
    }
    current=idx;
  }
},400);
function seek(s){
  if(player&&player.seekTo){player.seekTo(s,true);player.playVideo();}
}
</script>
</body></html>
""".trimIndent()
}

/**
 * Mini yerel HTTP sunucusu (sadece 127.0.0.1).
 * NEDEN GEREKLİ: YouTube gömme oynatıcısı, geçerli bir HTTP adresinden (Referer) yüklenmeyen
 * sayfaları 153 hatasıyla engelliyor. Yerel dosya (content://) adres gönderemediği için 153 alındı.
 * Sayfayı http://127.0.0.1:port üzerinden verince tarayıcı geçerli Referer gönderir ve gömme çalışır
 * (geliştiricilerin localhost'ta embed test etmesiyle aynı yöntem; indirme yok, kurallara uygun).
 * Sunucu sadece uygulama açıkken çalışır ve yalnızca bu telefondan erişilebilir.
 */
private object LocalPageServer {
    private var serverSocket: java.net.ServerSocket? = null
    @Volatile private var html: String = ""
    private var port: Int = 0

    @Synchronized
    fun serve(newHtml: String): String {
        html = newHtml
        val existing = serverSocket
        if (existing == null || existing.isClosed) {
            val ss = java.net.ServerSocket(0, 8, java.net.InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            port = ss.localPort
            Thread {
                while (!ss.isClosed) {
                    try {
                        val client = ss.accept()
                        Thread {
                            try {
                                client.use { c ->
                                    c.soTimeout = 5000
                                    // İstek satırını oku (içeriği önemli değil, hep aynı sayfayı veririz)
                                    c.getInputStream().bufferedReader().readLine()
                                    val body = html.toByteArray(Charsets.UTF_8)
                                    val out = c.getOutputStream()
                                    out.write(("HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: text/html; charset=utf-8\r\n" +
                                        "Content-Length: ${body.size}\r\n" +
                                        "Cache-Control: no-store\r\n" +
                                        "Connection: close\r\n\r\n").toByteArray())
                                    out.write(body)
                                    out.flush()
                                }
                            } catch (_: Exception) { /* tek istek hatası sunucuyu durdurmaz */ }
                        }.apply { isDaemon = true }.start()
                    } catch (_: Exception) { /* socket kapandıysa döngü biter */ }
                }
            }.apply { isDaemon = true; name = "LocalPageServer" }.start()
        }
        return "http://127.0.0.1:$port/watch.html"
    }
}

/**
 * Sayfayı yerel sunucuya koyar ve tarayıcıda açar.
 * WebView KULLANILMAZ — sayfa doğrudan Chrome/varsayılan tarayıcıda açılır.
 */
private fun openTranscriptInBrowser(context: android.content.Context, videoId: String, segments: List<TranscriptionSegment>) {
    val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    // Soket açma işlemi ağ işlemi sayıldığı için ana thread'de yapılamaz — arka planda yapılır
    Thread {
        try {
            val url = LocalPageServer.serve(buildBrowserHtml(videoId, segments))
            mainHandler.post {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    Toast.makeText(context, "Tarayıcı bulunamadı: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        } catch (e: Exception) {
            mainHandler.post {
                Toast.makeText(context, "Tarayıcıda açılamadı: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }.apply { isDaemon = true }.start()
}

/** Kompakt ileri/geri atlama düğmesi (1/5/10 sn hassas senkron ayarı) */
@Composable
private fun SeekButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1
        )
    }
}
