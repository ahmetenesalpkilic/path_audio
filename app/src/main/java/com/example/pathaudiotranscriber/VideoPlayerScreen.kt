package com.example.pathaudiotranscriber

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import java.io.File

/**
 * Yerel video ekranı: üstte gömülü video oynatıcı (ExoPlayer), altta videoyla senkron
 * akan transkript. YouTube kısıtlamaları burada YOKTUR — video cihazda olduğu için
 * tam senkron çalışır: aktif satır vurgulanır, satıra dokununca video o ana atlar.
 * Video panelinin boyutu ayarlanabilir (Küçük / Orta / Büyük) ve tercih kalıcıdır.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    videoPath: String,
    segments: List<TranscriptionSegment>,
    isMerging: Boolean = false,          // Gemini cümle birleştirme sürüyor mu
    isTranslating: Boolean = false,      // Gemini Türkçe'ye çeviri sürüyor mu
    onMergeNow: () -> Unit = {},         // kelime kelime altyazıyı cümlelere birleştir
    onTranslateNow: () -> Unit = {},     // altyazıyı toplu Türkçe'ye çevir
    messages: List<ChatMessage> = emptyList(),
    isTyping: Boolean = false,
    onSendMessage: (String) -> Unit = {},
    onQuickAction: (String) -> Unit = {},
    onAddNoteFromAI: (String) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val exo = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(videoPath))))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(Unit) { onDispose { FloatingTranscript.hide(); exo.release() } }

    var showAIPanel by remember { mutableStateOf(false) }

    // Yüzen altyazı modu: transkript diğer uygulamaların üzerinde sürüklenebilir
    // bir pencerede gösterilir; açık olduğu sürece alttaki liste gizlenir, video büyür.
    var floatingMode by remember { mutableStateOf(false) }

    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            position = exo.currentPosition
            duration = if (exo.duration > 0) exo.duration else 0L
            playing = exo.isPlaying
            delay(300)
        }
    }

    // Video paneli boyutu (kalıcı tercih): 0 Küçük, 1 Orta, 2 Büyük
    val prefs = remember { context.getSharedPreferences("AppSettings", android.content.Context.MODE_PRIVATE) }
    var paneMode by remember { mutableIntStateOf(prefs.getInt("video_pane_mode", 1)) }
    val paneFrac = when (paneMode) { 0 -> 0.28f; 2 -> 0.55f; else -> 0.42f }

    var autoScroll by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()
    val activeIndex = remember(position, segments) { segments.indexOfLast { it.startTimeMs <= position } }
    LaunchedEffect(activeIndex, autoScroll) {
        if (autoScroll && activeIndex >= 0) listState.animateScrollToItem(activeIndex)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Üst bar: geri + başlık + panel boyutu + otomatik kaydırma
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
                Text(
                    "Video",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                // KOMPAKT: Cümlelere Birleştir + Türkçe'ye Çevir (Gemini) — az yer kaplayan ikonlar
                if (isMerging) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                } else {
                    IconButton(onClick = onMergeNow, enabled = !isTranslating, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.AutoFixHigh, "Cümlelere birleştir", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (isTranslating) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                } else {
                    IconButton(onClick = onTranslateNow, enabled = !isMerging, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Translate, "Türkçe'ye çevir", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                listOf("Küçük", "Orta", "Büyük").forEachIndexed { i, label ->
                    Box(
                        Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (paneMode == i) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .clickable { paneMode = i; prefs.edit().putInt("video_pane_mode", i).apply() }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(label, fontSize = 11.sp, fontWeight = if (paneMode == i) FontWeight.Bold else FontWeight.Normal,
                            color = if (paneMode == i) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.outline)
                    }
                }
                IconButton(onClick = { autoScroll = !autoScroll }) {
                    Icon(Icons.Default.SyncAlt, "Otomatik kaydırma",
                        tint = if (autoScroll) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                }
                IconButton(onClick = { showAIPanel = !showAIPanel }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.SmartToy, "AI Asistan", Modifier.size(20.dp), tint = if (showAIPanel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                }
                // Yüzen altyazı aç/kapat: diğer uygulamaların üzerinde sürüklenebilir pencere
                IconButton(onClick = {
                    if (floatingMode) {
                        FloatingTranscript.hide(); floatingMode = false
                    } else if (!Settings.canDrawOverlays(context)) {
                        Toast.makeText(context, "Önce 'Diğer uygulamaların üzerinde göster' iznini verin, sonra bu düğmeye tekrar basın.", Toast.LENGTH_LONG).show()
                        try {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                        } catch (e: Exception) {
                            Toast.makeText(context, "İzin ekranı açılamadı. Ayarlar > Uygulamalar'dan izni verin.", Toast.LENGTH_LONG).show()
                        }
                    } else if (segments.isEmpty()) {
                        Toast.makeText(context, "Gösterilecek altyazı yok.", Toast.LENGTH_SHORT).show()
                    } else {
                        FloatingTranscript.show(context, exo, segments) { floatingMode = false }
                        floatingMode = true
                        Toast.makeText(context, "Yüzen altyazı açık — parmakla sürükleyip videonun altına yerleştirebilirsin.", Toast.LENGTH_LONG).show()
                    }
                }) {
                    Icon(Icons.Default.PictureInPictureAlt, "Yüzen altyazı",
                        tint = if (floatingMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                }
            }

            // Gömülü video oynatıcı (ExoPlayer kendi kontrolleriyle: oynat/duraklat/sar)
            // Yüzen altyazı açıkken video kalan tüm alanı kaplar (film izleme modu)
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(if (floatingMode) 1f else paneFrac),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exo
                        useController = true
                        setShowRewindButton(true)
                        setShowFastForwardButton(true)
                    }
                }
            )

            // Hassas atlama tuşları + büyük oynat/duraklat
            Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VideoSeekButton("-10") { exo.seekTo((exo.currentPosition - 10_000).coerceAtLeast(0)) }
                        VideoSeekButton("-5") { exo.seekTo((exo.currentPosition - 5_000).coerceAtLeast(0)) }
                        VideoSeekButton("-1") { exo.seekTo((exo.currentPosition - 1_000).coerceAtLeast(0)) }
                        FilledIconButton(
                            onClick = { if (exo.isPlaying) exo.pause() else exo.play() },
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, Modifier.size(32.dp))
                        }
                        VideoSeekButton("+1") { exo.seekTo(exo.currentPosition + 1_000) }
                        VideoSeekButton("+5") { exo.seekTo(exo.currentPosition + 5_000) }
                        VideoSeekButton("+10") { exo.seekTo(exo.currentPosition + 10_000) }
                    }
                    Text(
                        "${formatTime(position)} / ${formatTime(duration)}  •  Kalan ${formatTime((duration - position).coerceAtLeast(0L))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)
                    )
                }
            }
            HorizontalDivider()

            if (floatingMode) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)) {
                    Text(
                        "Altyazı yüzen pencerede gösteriliyor — kapatmak için ✕ veya üstteki düğme.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            } else {
                // Senkron transkript: aktif satır vurgulanır, dokununca video o ana atlar
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f - paneFrac),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(segments) { seg ->
                        val active = segments.indexOf(seg) == activeIndex
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { exo.seekTo(seg.startTimeMs); exo.play() },
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            border = if (active) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                                Surface(
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        seg.timestampText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(seg.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            }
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
                    AIAssistantTab(messages, isTyping, onSendMessage, onQuickAction, onAddToNote = onAddNoteFromAI)
                }
            }
        }
    }
}

/** Kompakt ileri/geri atlama düğmesi (video için 1/5/10 sn) */
@Composable
private fun VideoSeekButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
