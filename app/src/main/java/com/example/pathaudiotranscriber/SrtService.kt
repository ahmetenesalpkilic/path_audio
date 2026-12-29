package com.example.pathaudiotranscriber

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import java.io.InputStream

/**
 * YouTube + SRT ("B yolu") yardımcıları.
 *
 * Mantık:
 *  1. Kullanıcı YouTube linkini yapıştırır.
 *  2. "DownSub'da Aç" -> tarayıcıda https://subtitle.to/<youtube-linki> açılır,
 *     kullanıcı oradan İngilizce (veya Türkçe) .srt dosyasını indirir.
 *  3. Uygulamaya dönüp "SRT'yi Seç" ile o dosyayı seçer.
 *  4. SRT ayrıştırılır: ZAMAN DAMGALARI AYNEN KORUNUR, sadece metin çevrilir.
 *
 * Böylece YouTube'un 2025 PoToken/imza kısıtlamalarına takılmadan,
 * indirmeyi tarayıcı yaptığı için altyazı güvenilir şekilde alınır.
 */
object SrtService {

    /** subtitle.to açılış adresini üretir. */
    fun buildSubtitleToUrl(youtubeLink: String): String {
        val trimmed = youtubeLink.trim()
        return "https://subtitle.to/$trimmed"
    }

    /** subtitle.to sayfasını tarayıcıda açar. */
    fun openSubtitleTo(context: Context, youtubeLink: String): Boolean {
        return openUrl(context, buildSubtitleToUrl(youtubeLink))
    }

    /** Herhangi bir URL'yi tarayıcıda açar. */
    fun openUrl(context: Context, url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e("SrtService", "URL açılamadı: $url", e)
            false
        }
    }

    /**
     * Video linkini panoya kopyalar (alternatif araçta yapıştırmak için).
     */
    fun copyToClipboard(context: Context, text: String, label: String = "YouTube linki") {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
        } catch (e: Exception) {
            Log.e("SrtService", "Panoya kopyalanamadı", e)
        }
    }

    /**
     * DownSub otomatik altyazıyı göremediğinde denenecek alternatif SRT kaynakları.
     * label: butonda görülen ad.
     * takesLink: true ise URL'yi doğrudan linkle açar; false ise ana sayfayı açıp link panoya kopyalanır.
     */
    data class CaptionSource(val label: String, val urlTemplate: String, val takesLink: Boolean)

    fun altCaptionSources(): List<CaptionSource> = listOf(
        // Link'i doğrudan kabul edenler
        CaptionSource("DownSub", "https://downsub.com/?url=%s", true),
        CaptionSource("NoteGPT", "https://notegpt.io/youtube-subtitle-downloader", false),
        CaptionSource("Seekin", "https://www.seekin.ai/youtube-subtitle-downloader/", false)
    )

    /**
     * Seçilen alternatif kaynağı açar. Link kabul etmeyen araçlarda video linki panoya kopyalanır.
     * @return kullanıcıya gösterilecek kısa mesaj (null = mesaj gerekmez)
     */
    fun openAltCaptionSource(context: Context, source: CaptionSource, youtubeLink: String): String? {
        val url = if (source.takesLink)
            source.urlTemplate.format(Uri.encode(youtubeLink.trim()))
        else source.urlTemplate
        if (!source.takesLink) {
            copyToClipboard(context, youtubeLink.trim())
        }
        val ok = openUrl(context, url)
        return when {
            !ok -> "Tarayıcı açılamadı."
            !source.takesLink -> "Link panoya kopyalandı. ${source.label} sayfasına yapıştırın."
            else -> null
        }
    }

    /**
     * YouTube linkinden 11 karakterlik video kimliğini çıkarır.
     * Desteklenen biçimler:
     *   https://youtu.be/VIDEOID?...
     *   https://www.youtube.com/watch?v=VIDEOID&...
     *   https://www.youtube.com/embed/VIDEOID
     *   https://www.youtube.com/shorts/VIDEOID
     *   https://m.youtube.com/watch?v=VIDEOID
     */
    fun extractVideoId(link: String): String? {
        val l = link.trim()
        if (l.isEmpty()) return null
        val patterns = listOf(
            Regex("""youtu\.be/([A-Za-z0-9_-]{11})"""),
            Regex("""[?&]v=([A-Za-z0-9_-]{11})"""),
            Regex("""embed/([A-Za-z0-9_-]{11})"""),
            Regex("""shorts/([A-Za-z0-9_-]{11})"""),
            Regex("""live/([A-Za-z0-9_-]{11})""")
        )
        for (p in patterns) {
            val m = p.find(l)
            if (m != null) return m.groupValues[1]
        }
        // Sadece ham video kimliği yapıştırıldıysa
        val bare = Regex("""^[A-Za-z0-9_-]{11}$""")
        if (bare.matches(l)) return l
        return null
    }

    /**
     * SRT metnini TranscriptionSegment listesine çevirir.
     * - startTimeMs: altyazının başlangıç anı (senkron oynatma için).
     * - timestampText: SRT'deki başlangıç zamanı (00:01:23 gibi gösterim).
     * - speaker: "Altyazı" (SRT'de konuşmacı bilgisi yoktur).
     * - text: altyazı metni (çok satırlıysa boşlukla birleştirilir).
     *
     * ZAMAN DAMGALARI KORUNUR; sadece text alanı sonradan Gemini ile çevrilecek.
     */
    fun parseSrt(raw: String): List<TranscriptionSegment> {
        val segments = mutableListOf<TranscriptionSegment>()
        // BOM temizle, satır sonlarını normalize et
        val content = raw.replace("\uFEFF", "").replace("\r\n", "\n").replace("\r", "\n")
        // Bloklar boş satırla ayrılır
        val blocks = content.split(Regex("\n\\s*\n"))
        val timeRegex = Regex("""(\d{1,2}:\d{2}:\d{2}[,.]\d{1,3})\s*-->\s*(\d{1,2}:\d{2}:\d{2}[,.]\d{1,3})""")

        for (block in blocks) {
            val lines = block.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue

            // Zaman satırını bul (bazen ilk satır sıra numarasıdır)
            var timeLineIndex = -1
            var match: MatchResult? = null
            for (i in lines.indices) {
                val m = timeRegex.find(lines[i])
                if (m != null) { timeLineIndex = i; match = m; break }
            }
            if (match == null || timeLineIndex == -1) continue

            val startStr = match.groupValues[1]
            val startMs = srtTimeToMs(startStr)

            // Zaman satırından sonraki tüm satırlar metindir
            val textLines = lines.drop(timeLineIndex + 1)
            if (textLines.isEmpty()) continue
            val text = textLines.joinToString(" ")
                // SRT içindeki basit HTML/etiketleri temizle
                .replace(Regex("<[^>]+>"), "")
                .trim()
            if (text.isEmpty()) continue

            segments.add(
                TranscriptionSegment(
                    startTimeMs = startMs,
                    timestampText = srtTimeToDisplay(startStr),
                    speaker = "Altyazı",
                    text = text
                )
            )
        }
        // Başlangıç zamanına göre sırala (garanti olsun)
        return segments.sortedBy { it.startTimeMs }
    }

    /** "00:01:23,456" veya "00:01:23.456" -> milisaniye */
    private fun srtTimeToMs(t: String): Long {
        return try {
            val norm = t.replace(',', '.')
            val parts = norm.split(":")
            val hours = parts[0].toLong()
            val minutes = parts[1].toLong()
            val secParts = parts[2].split(".")
            val seconds = secParts[0].toLong()
            val millis = if (secParts.size > 1) secParts[1].padEnd(3, '0').take(3).toLong() else 0L
            ((hours * 3600 + minutes * 60 + seconds) * 1000) + millis
        } catch (e: Exception) { 0L }
    }

    /** Gösterim için sade zaman: saat varsa HH:MM:SS, yoksa MM:SS */
    private fun srtTimeToDisplay(t: String): String {
        return try {
            val norm = t.replace(',', '.')
            val parts = norm.split(":")
            val hours = parts[0].toInt()
            val minutes = parts[1].toInt()
            val seconds = parts[2].split(".")[0].toInt()
            if (hours > 0) String.format("%02d:%02d:%02d", hours, minutes, seconds)
            else String.format("%02d:%02d", minutes, seconds)
        } catch (e: Exception) { "00:00" }
    }

    /** SAF (OpenDocument) ile seçilen .srt dosyasını okur. */
    fun readSrtFromUri(context: Context, uri: Uri): String {
        val stream: InputStream = context.contentResolver.openInputStream(uri)
            ?: throw java.io.IOException("SRT dosyası açılamadı.")
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }
}
