package com.example.pathaudiotranscriber

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Not dışa aktarma / paylaşma yardımcıları:
 * - PDF   : android.graphics.pdf.PdfDocument ile (resimler gömülür)
 * - Word  : HTML tabanlı .doc (Word ve Google Dokümanlar açar; resimler base64 gömülür)
 * - Metin : Markdown işaretleriyle düz .txt
 * Kaydet → İndirilenler klasörü;  Paylaş → FileProvider + paylaşım menüsü.
 */

/** Markdown işaretlerini düz metne çevirir (PDF gövdesi için). */
fun stripNoteMarkdown(text: String): String {
    var t = text
    t = t.replace(Regex("""\{#[0-9A-Fa-f]{6}\|(.*?)\}"""), "$1")
    t = t.replace(Regex("""==(.+?)=="""), "$1")
    t = t.replace(Regex("""\*\*(.+?)\*\*"""), "$1")
    return t
}

private fun escapeHtml(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

/** Tek satır markdown'ı HTML'e çevirir (Word için). */
private fun mdLineToHtml(line: String): String {
    var t = escapeHtml(line)
    t = t.replace(Regex("""\{#([0-9A-Fa-f]{6})\|(.*?)\}""")) { m ->
        "<span style=\"color:#${m.groupValues[1]}\">${m.groupValues[2]}</span>"
    }
    t = t.replace(Regex("""==(.+?)==""")) { m ->
        "<span style=\"background:#fff176\">${m.groupValues[1]}</span>"
    }
    t = t.replace(Regex("""\*\*(.+?)\*\*""")) { m -> "<b>${m.groupValues[1]}</b>" }
    return when {
        line.startsWith("## ") -> "<h3>${t.removePrefix("## ").let { mdInline(it) }}</h3>"
        line.startsWith("# ") -> "<h2>${t.removePrefix("# ").let { mdInline(it) }}</h2>"
        line.startsWith("- ") -> "<p style=\"margin:2px 0 2px 16px\">&bull; ${t.removePrefix("- ")}</p>"
        line.isBlank() -> "<br/>"
        else -> "<p style=\"margin:2px 0\">$t</p>"
    }
}

private fun mdInline(t: String): String = t  // başlık içi işaretler zaten üstte çevrildi

/** Sözcük kaydırma: satırı paint ölçüsüne göre parçalara böler. */
private fun wrapLine(text: String, paint: Paint, maxWidth: Float): List<String> {
    if (text.isBlank()) return listOf("")
    val words = text.split(" ")
    val lines = mutableListOf<String>()
    var cur = StringBuilder()
    for (w in words) {
        val cand = if (cur.isEmpty()) w else "$cur $w"
        if (paint.measureText(cand) <= maxWidth) {
            cur = StringBuilder(cand)
        } else {
            if (cur.isNotEmpty()) lines.add(cur.toString())
            // Tek başına sığmayan çok uzun sözcüğü karakter bazında kır
            var piece = w
            while (paint.measureText(piece) > maxWidth && piece.length > 1) {
                var cut = piece.length
                while (cut > 1 && paint.measureText(piece.substring(0, cut)) > maxWidth) cut--
                lines.add(piece.substring(0, cut))
                piece = piece.substring(cut)
            }
            cur = StringBuilder(piece)
        }
    }
    if (cur.isNotEmpty()) lines.add(cur.toString())
    return lines
}

/** Bir veya birden çok notu tek PDF'e döker. */
fun buildNotesPdf(notes: List<AppNote>, docTitle: String, dateFormat: String): ByteArray {
    val fmt = java.text.SimpleDateFormat(dateFormat, java.util.Locale.getDefault())
    val doc = PdfDocument()
    val pageW = 595; val pageH = 842; val margin = 40f
    val maxW = pageW - margin * 2
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 16f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK }
    val h1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK }
    val h2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; color = Color.DKGRAY }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Color.BLACK }
    val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = Color.GRAY }

    var pageNo = 1
    var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
    var canvas: Canvas = page.canvas
    var y = margin + 4f

    fun newPage() {
        doc.finishPage(page)
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
        canvas = page.canvas
        y = margin + 4f
    }
    fun ensure(space: Float) { if (y + space > pageH - margin) newPage() }
    fun drawWrapped(text: String, paint: Paint, indent: Float = 0f, lineGap: Float = 4f) {
        for (l in wrapLine(text, paint, maxW - indent)) {
            ensure(paint.textSize + lineGap)
            canvas.drawText(l, margin + indent, y + paint.textSize, paint)
            y += paint.textSize + lineGap
        }
    }

    // Belge başlığı
    drawWrapped(docTitle, titlePaint); y += 6f

    notes.forEachIndexed { idx, note ->
        if (idx > 0) { y += 10f; ensure(30f); canvas.drawLine(margin, y, pageW - margin, y, metaPaint); y += 12f }
        if (note.title.isNotBlank()) drawWrapped(note.title, h1Paint)
        val meta = fmt.format(java.util.Date(note.date)) + (if (note.folder.isNotBlank()) "  •  ${note.folder}" else "")
        drawWrapped(meta, metaPaint); y += 4f
        // Resimler
        note.imagePaths.forEach { p ->
            val bmp = loadBitmapScaled(p, 1024)
            if (bmp != null) {
                val scale = minOf(maxW / bmp.width, 320f / bmp.height, 1f)
                val w = bmp.width * scale; val h = bmp.height * scale
                ensure(h + 8f)
                val dst = android.graphics.RectF(margin, y, margin + w, y + h)
                canvas.drawBitmap(bmp, null, dst, null)
                y += h + 8f
            }
        }
        // Gövde (markdown düzleştirilmiş, başlık/liste düzeni korunur)
        note.text.split("\n").forEach { raw ->
            val plain = stripNoteMarkdown(raw)
            when {
                raw.startsWith("# ") -> { y += 3f; drawWrapped(plain.removePrefix("# "), h1Paint) }
                raw.startsWith("## ") -> { y += 2f; drawWrapped(plain.removePrefix("## "), h2Paint) }
                raw.startsWith("- ") -> drawWrapped("•  " + plain.removePrefix("- "), bodyPaint, indent = 8f)
                raw.isBlank() -> y += 6f
                else -> drawWrapped(plain, bodyPaint)
            }
        }
    }
    doc.finishPage(page)
    val out = ByteArrayOutputStream()
    doc.writeTo(out)
    doc.close()
    return out.toByteArray()
}

/** Bir veya birden çok notu Word'ün açtığı HTML tabanlı .doc dosyasına döker. */
fun buildNotesWord(notes: List<AppNote>, docTitle: String, dateFormat: String): ByteArray {
    val fmt = java.text.SimpleDateFormat(dateFormat, java.util.Locale.getDefault())
    val sb = StringBuilder()
    sb.append("<html><head><meta charset=\"utf-8\"><title>").append(escapeHtml(docTitle)).append("</title></head>")
    sb.append("<body style=\"font-family:Calibri,Arial,sans-serif;font-size:11pt\">")
    sb.append("<h1>").append(escapeHtml(docTitle)).append("</h1>")
    notes.forEachIndexed { idx, note ->
        if (idx > 0) sb.append("<hr/>")
        if (note.title.isNotBlank()) sb.append("<h2>").append(escapeHtml(note.title)).append("</h2>")
        val meta = fmt.format(java.util.Date(note.date)) + (if (note.folder.isNotBlank()) " • ${note.folder}" else "")
        sb.append("<p style=\"color:#888;font-size:9pt\">").append(escapeHtml(meta)).append("</p>")
        note.imagePaths.forEach { p ->
            val bmp = loadBitmapScaled(p, 900)
            if (bmp != null) {
                val bos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, bos)
                val b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                sb.append("<p><img style=\"max-width:100%\" src=\"data:image/jpeg;base64,").append(b64).append("\"/></p>")
            }
        }
        note.text.split("\n").forEach { line -> sb.append(mdLineToHtml(line)) }
    }
    sb.append("</body></html>")
    return sb.toString().toByteArray(Charsets.UTF_8)
}

/** Notları düz metin (.txt) olarak döker. */
fun buildNotesText(notes: List<AppNote>, dateFormat: String): ByteArray {
    val fmt = java.text.SimpleDateFormat(dateFormat, java.util.Locale.getDefault())
    val sb = StringBuilder()
    notes.forEachIndexed { idx, note ->
        if (idx > 0) sb.append("\n\n----------------------------------------\n\n")
        if (note.title.isNotBlank()) sb.append(note.title).append("\n")
        sb.append(fmt.format(java.util.Date(note.date)))
        if (note.folder.isNotBlank()) sb.append(" • ").append(note.folder)
        sb.append("\n\n").append(stripNoteMarkdown(note.text))
    }
    return sb.toString().toByteArray(Charsets.UTF_8)
}

/** Dosyayı İndirilenler klasörüne kaydeder; başarılıysa true. */
fun saveToDownloads(ctx: Context, fileName: String, mime: String, bytes: ByteArray): Boolean {
    return try {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
            true
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            File(dir, fileName).writeBytes(bytes)
            true
        }
    } catch (e: Exception) { false }
}

/** Dosyayı geçici olarak önbelleğe yazar ve paylaşım menüsünü açar. */
fun shareBytes(ctx: Context, fileName: String, mime: String, bytes: ByteArray) {
    try {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, fileName)
        f.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, "Paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) { /* paylaşım açılamadı */ }
}

/** Notu düz yazı olarak paylaşır (WhatsApp vb. için). */
fun shareNoteAsText(ctx: Context, note: AppNote) {
    try {
        val body = (if (note.title.isNotBlank()) note.title + "\n\n" else "") + stripNoteMarkdown(note.text)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
        }
        ctx.startActivity(Intent.createChooser(intent, "Paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) { }
}

/** Notun resimlerini paylaşır. */
fun shareNoteImages(ctx: Context, note: AppNote) {
    if (note.imagePaths.isEmpty()) return
    try {
        val uris = ArrayList<Uri>()
        note.imagePaths.forEach { p ->
            uris.add(FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", File(p)))
        }
        val intent = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            if (uris.size > 1) {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            } else {
                putExtra(Intent.EXTRA_STREAM, uris[0])
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, "Resimleri Paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) { }
}

/** Dışa aktarma dosya adı: başlıktan güvenli ad üretir. */
fun exportFileName(base: String, ext: String): String {
    val safe = base.ifBlank { "not" }
        .replace(Regex("""[^\wğüşöçıİĞÜŞÖÇ \-]"""), "")
        .trim().replace(Regex("\\s+"), "_").take(40)
    val ts = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.getDefault()).format(java.util.Date())
    return "${safe}_$ts.$ext"
}
