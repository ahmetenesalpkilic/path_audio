package com.example.pathaudiotranscriber

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.exoplayer.ExoPlayer

/**
 * Yüzen altyazı penceresi: diğer uygulamaların ÜZERİNDE duran, parmakla
 * sürüklenebilir bir altyazı kutusu.
 *
 * İki mod vardır:
 *  1) show(...)          → yerel video: konum ExoPlayer'dan okunur (tam senkron).
 *  2) showWithClock(...) → YouTube: gerçek oynatıcıya erişemeyiz, pencere kendi
 *     İÇ SAATİYLE akar. Kontrol satırında -10/-5/-1 ▶⏸ +1/+5/+10 tuşlarıyla
 *     YouTube'daki videoya elle senkronlanır. Kontroller ⚙ ile açılıp kapanır.
 *
 * - "Diğer uygulamaların üzerinde göster" izni gerekir.
 * - A- / A+ ile yazı boyutu ayarlanır, ✕ ile kapanır.
 * - Sağ alttaki ⇲ tutamağı sürüklenerek genişlik (yatay) ve yazı boyutu (dikey) ayarlanır.
 * - ◐ tuşu şeffaflığı kademeli değiştirir: %100 → %70 → %40 → TAM ŞEFFAF.
 *   Tam şeffafta zemin, çerçeve ve tüm tuşlar HİÇ görünmez; SADECE altyazı metni
 *   (gölgeli) kalır. Tuşlar yerlerinde durur, dokununca yine çalışır. ◐ tuşu ise
 *   HİÇBİR kademede şeffaflaşmaz — her zaman görünür, kaybolmaz. Seçim hatırlanır.
 * - "A" tuşu altyazı yazı rengini değiştirir: BEYAZ → SARI → SİYAH (gölge rengi
 *   otomatik uyarlanır: koyu yazıya beyaz gölge, açık yazıya siyah gölge).
 * - Konum, genişlik ve yazı boyutu DIKEY ve YATAY ekran için AYRI AYRI hatırlanır;
 *   yatayda/tam ekranda ilk açılışta pencere otomatik olarak ÜSTTE ve ortada durur.
 */
object FloatingTranscript {
    private var wm: WindowManager? = null
    private var root: LinearLayout? = null
    private var handler: Handler? = null
    private var poller: Runnable? = null

    // İç saat (yalnızca clock modunda kullanılır)
    private var clockMs = 0L
    private var clockPlaying = false
    private var lastTickAt = 0L

    var isShowing = false
        private set

    /** Yerel video modu: konum ExoPlayer'dan okunur. */
    fun show(ctx: Context, player: ExoPlayer, segments: List<TranscriptionSegment>, onClosed: () -> Unit) {
        create(
            ctx, segments, withControls = false,
            positionProvider = { try { player.currentPosition } catch (e: Exception) { 0L } },
            onClosed = onClosed
        )
    }

    /**
     * YouTube modu: pencere kendi iç saatiyle akar. startMs konumundan başlar;
     * kapanınca son konum ve oynatma durumu geri bildirilir (ekran kaldığı yerden sürer).
     */
    fun showWithClock(
        ctx: Context,
        segments: List<TranscriptionSegment>,
        startMs: Long,
        startPlaying: Boolean,
        onClosed: (Long, Boolean) -> Unit
    ) {
        clockMs = startMs.coerceAtLeast(0L)
        clockPlaying = startPlaying
        lastTickAt = SystemClock.elapsedRealtime()
        create(
            ctx, segments, withControls = true,
            positionProvider = {
                val now = SystemClock.elapsedRealtime()
                if (clockPlaying) clockMs += (now - lastTickAt)
                lastTickAt = now
                clockMs
            },
            onClosed = { onClosed(clockMs, clockPlaying) }
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun create(
        ctx: Context,
        segments: List<TranscriptionSegment>,
        withControls: Boolean,
        positionProvider: () -> Long,
        onClosed: () -> Unit
    ) {
        if (isShowing) hide()
        val app = ctx.applicationContext
        val prefs = app.getSharedPreferences("AppSettings", Context.MODE_PRIVATE)
        val windowManager = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm = windowManager

        val dm = app.resources.displayMetrics
        val density = dm.density
        fun dp(v: Int) = (v * density).toInt()
        var fontSize = prefs.getFloat("float_sub_font", 17f)

        // Dikey/yatay için ayrı konum-genişlik anahtarları
        fun isLandscape(): Boolean {
            val d = app.resources.displayMetrics
            return d.widthPixels > d.heightPixels
        }
        fun sfx(land: Boolean) = if (land) "_land" else "_port"
        fun defaultWidth(land: Boolean, sw: Int) = (sw * if (land) 0.60f else 0.94f).toInt()

        fun fmt(ms: Long): String {
            val total = (ms / 1000).coerceAtLeast(0)
            val m = total / 60; val s = total % 60
            return String.format("%02d:%02d", m, s)
        }

        // ==== Görünüm ağacı ====
        val timeView = TextView(app).apply {
            setTextColor(0xFF80CBC4.toInt()); textSize = 11f; typeface = Typeface.DEFAULT_BOLD
            text = "[00:00]"
        }
        fun styledBtn(label: String) = TextView(app).apply {
            text = label; setTextColor(0xFFE0E0E0.toInt()); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(2), dp(10), dp(2))
        }
        val smallerBtn = styledBtn("A-")
        val biggerBtn = styledBtn("A+")
        val colorBtn = styledBtn("A")
        val ghostBtn = styledBtn("◐").apply { setTextColor(0xFFFFCC80.toInt()) }
        val gearBtn = if (withControls) styledBtn("⚙").apply { setTextColor(0xFF80CBC4.toInt()) } else null
        val closeBtn = styledBtn("✕").apply { setTextColor(0xFFEF9A9A.toInt()) }

        val textView = TextView(app).apply {
            setTextColor(0xFFFFFFFF.toInt()); textSize = fontSize
            text = "Altyazı bekleniyor..."
            setPadding(0, dp(4), 0, 0)
            // Arka plan şeffafken de okunabilsin diye kalıcı gölge
            setShadowLayer(6f, 0f, 2f, 0xCC000000.toInt())
        }

        // ==== Yazı rengi: BEYAZ → SARI → SİYAH (gölge otomatik uyarlanır) ====
        val textColors = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFEB3B.toInt(), 0xFF111111.toInt())
        var colorIdx = prefs.getInt("float_sub_color_idx", 0).coerceIn(0, textColors.size - 1)
        fun applyTextColor() {
            val c = textColors[colorIdx]
            textView.setTextColor(c)
            // Siyah yazıya beyaz gölge, beyaz/sarı yazıya siyah gölge — her zeminde okunur
            val shadow = if (colorIdx == 2) 0xD9FFFFFF.toInt() else 0xCC000000.toInt()
            textView.setShadowLayer(6f, 0f, 2f, shadow)
            // Tuşun kendisi de seçili rengi gösterir (siyahta okunabilsin diye beyaz gölgeli)
            colorBtn.setTextColor(c)
            colorBtn.setShadowLayer(4f, 0f, 1f, shadow)
        }
        colorBtn.setOnClickListener {
            colorIdx = (colorIdx + 1) % textColors.size
            prefs.edit().putInt("float_sub_color_idx", colorIdx).apply()
            applyTextColor()
        }
        applyTextColor()

        // Sağ alt boyutlandırma tutamağı: yatay sürükle = genişlik, dikey sürükle = yazı boyutu
        val resizeBtn = TextView(app).apply {
            text = "⇲"; setTextColor(0xFF80CBC4.toInt()); textSize = 16f; typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(2), dp(4), 0)
        }
        val resizeRow = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(View(app), LinearLayout.LayoutParams(0, 1, 1f))
            addView(resizeBtn)
        }

        val topRow = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(timeView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(smallerBtn); addView(biggerBtn)
            addView(colorBtn)
            addView(ghostBtn)
            gearBtn?.let { addView(it) }
            addView(closeBtn)
        }

        // ==== Senkron kontrol satırı (yalnızca iç saat modunda) ====
        var playBtn: TextView? = null
        var controlsRow: LinearLayout? = null
        if (withControls) {
            fun seekBtn(label: String, deltaSec: Long) = TextView(app).apply {
                text = label; setTextColor(0xFFB0BEC5.toInt()); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(4), dp(6), dp(4))
                setOnClickListener {
                    clockMs = (clockMs + deltaSec * 1000).coerceAtLeast(0L)
                    lastTickAt = SystemClock.elapsedRealtime()
                }
            }
            val pb = TextView(app).apply {
                text = if (clockPlaying) "⏸" else "▶"
                setTextColor(0xFF80CBC4.toInt()); textSize = 17f; typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(2), dp(12), dp(2))
                setOnClickListener {
                    clockPlaying = !clockPlaying
                    lastTickAt = SystemClock.elapsedRealtime()
                    text = if (clockPlaying) "⏸" else "▶"
                }
            }
            playBtn = pb
            val row = LinearLayout(app).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
                addView(seekBtn("-10", -10)); addView(seekBtn("-5", -5)); addView(seekBtn("-1", -1))
                addView(pb)
                addView(seekBtn("+1", 1)); addView(seekBtn("+5", 5)); addView(seekBtn("+10", 10))
            }
            controlsRow = row
            gearBtn?.setOnClickListener {
                row.visibility = if (row.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }

        val bgDrawable = GradientDrawable().apply {
            setColor(0xE6101418.toInt())   // koyu, hafif saydam arka plan
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), 0x33FFFFFF)
        }
        val container = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(10))
            background = bgDrawable
            addView(topRow)
            controlsRow?.let { addView(it) }
            addView(textView)
            addView(resizeRow)
        }
        root = container

        // ==== Şeffaflık kademeleri: yazı HEP tam görünür, zemin + tuşlar soluklasır ====
        // Son kademe TAM ŞEFFAF: zemin ve çerçeve dahil hiçbir şey görünmez, sadece yazı kalır.
        val alphaLevels = floatArrayOf(1f, 0.7f, 0.4f, 0f)
        var alphaIdx = prefs.getInt("float_sub_alpha_idx", 0).coerceIn(0, alphaLevels.size - 1)
        fun applyAlpha() {
            val a = alphaLevels[alphaIdx]
            // Zemin ve çerçeve: 0xE6 (%90) taban üzerinden ölçeklenir; tam şeffafta SİLİNİR (alfa 0)
            bgDrawable.setColor(((0xE6 * a).toInt().coerceIn(0, 0xE6) shl 24) or 0x101418)
            bgDrawable.setStroke(dp(1), (((0x33 * a).toInt().coerceIn(0, 0x33)) shl 24) or 0xFFFFFF)
            // Tuşlar ve süre satırı: tam şeffafta HİÇ görünmez ama dokununca yine çalışırlar
            timeView.alpha = a
            smallerBtn.alpha = a; biggerBtn.alpha = a; colorBtn.alpha = a
            gearBtn?.alpha = a; closeBtn.alpha = a
            controlsRow?.alpha = a
            resizeBtn.alpha = a
            // ◐ tuşu HİÇBİR kademede şeffaflaşmaz — her zaman tam görünür, kaybolmaz
            ghostBtn.alpha = 1f
            ghostBtn.text = if (a <= 0f) "○" else "◐"
        }
        ghostBtn.setOnClickListener {
            alphaIdx = (alphaIdx + 1) % alphaLevels.size
            prefs.edit().putInt("float_sub_alpha_idx", alphaIdx).apply()
            applyAlpha()
        }
        applyAlpha()

        // ==== Pencere parametreleri (dikey/yatay ayrı hafıza) ====
        var curLand = isLandscape()
        val params = WindowManager.LayoutParams(
            prefs.getInt("float_sub_w" + sfx(curLand), defaultWidth(curLand, dm.widthPixels)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Yatayda varsayılan: ÜSTTE ve ortada (tam ekran video izlerken alt kısımda kalmasın)
            x = prefs.getInt("float_sub_x" + sfx(curLand),
                if (curLand) ((dm.widthPixels - width) / 2).coerceAtLeast(0) else (dm.widthPixels * 0.03f).toInt())
            y = prefs.getInt("float_sub_y" + sfx(curLand),
                if (curLand) (dm.heightPixels * 0.03f).toInt() else (dm.heightPixels * 0.72f).toInt())
        }

        // ==== Sürükleme (boş alandan tut; tuşlar tıklamayı kendileri alır) ====
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        container.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { downX = ev.rawX; downY = ev.rawY; startX = params.x; startY = params.y; true }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (ev.rawX - downX).toInt()
                    params.y = startY + (ev.rawY - downY).toInt()
                    try { windowManager.updateViewLayout(container, params) } catch (e: Exception) { }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    prefs.edit().putInt("float_sub_x" + sfx(curLand), params.x).putInt("float_sub_y" + sfx(curLand), params.y).apply()
                    true
                }
                else -> false
            }
        }

        // ==== Boyutlandırma tutamağı ====
        var rDownX = 0f; var rDownY = 0f; var rStartW = 0; var rStartFont = fontSize
        resizeBtn.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { rDownX = ev.rawX; rDownY = ev.rawY; rStartW = params.width; rStartFont = fontSize; true }
                MotionEvent.ACTION_MOVE -> {
                    val d = app.resources.displayMetrics
                    params.width = (rStartW + (ev.rawX - rDownX).toInt())
                        .coerceIn((d.widthPixels * 0.35f).toInt(), d.widthPixels)
                    fontSize = (rStartFont + (ev.rawY - rDownY) / (14f * density)).coerceIn(11f, 34f)
                    textView.textSize = fontSize
                    try { windowManager.updateViewLayout(container, params) } catch (e: Exception) { }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    prefs.edit().putInt("float_sub_w" + sfx(curLand), params.width)
                        .putFloat("float_sub_font", fontSize).apply()
                    true
                }
                else -> false
            }
        }

        // ==== Düğmeler ====
        smallerBtn.setOnClickListener {
            fontSize = (fontSize - 2f).coerceAtLeast(11f)
            textView.textSize = fontSize
            prefs.edit().putFloat("float_sub_font", fontSize).apply()
        }
        biggerBtn.setOnClickListener {
            fontSize = (fontSize + 2f).coerceAtMost(32f)
            textView.textSize = fontSize
            prefs.edit().putFloat("float_sub_font", fontSize).apply()
        }
        closeBtn.setOnClickListener { hide(); onClosed() }

        // ==== Konuma göre aktif satırı takip et (300 ms) ====
        val h = Handler(Looper.getMainLooper())
        handler = h
        var lastIndex = -2
        val r = object : Runnable {
            override fun run() {
                try {
                    // Ekran yönü değiştiyse o yöne ait konum/genişliğe geç (yatayda varsayılan: üst-orta)
                    val land = isLandscape()
                    if (land != curLand) {
                        curLand = land
                        val d = app.resources.displayMetrics
                        params.width = prefs.getInt("float_sub_w" + sfx(land), defaultWidth(land, d.widthPixels))
                        params.x = prefs.getInt("float_sub_x" + sfx(land),
                            if (land) ((d.widthPixels - params.width) / 2).coerceAtLeast(0) else (d.widthPixels * 0.03f).toInt())
                            .coerceIn(0, (d.widthPixels - params.width).coerceAtLeast(0))
                        params.y = prefs.getInt("float_sub_y" + sfx(land),
                            if (land) (d.heightPixels * 0.03f).toInt() else (d.heightPixels * 0.72f).toInt())
                            .coerceIn(0, (d.heightPixels - dp(80)).coerceAtLeast(0))
                        try { windowManager.updateViewLayout(container, params) } catch (e: Exception) { }
                    }
                    val pos = positionProvider()
                    val idx = segments.indexOfLast { it.startTimeMs <= pos }
                    if (withControls) {
                        // İç saat modunda süre her an görünür olsun (senkron ayarı için)
                        val segInfo = if (idx >= 0) "  •  ${segments[idx].timestampText}" else ""
                        timeView.text = "⏱ ${fmt(pos)}$segInfo"
                    }
                    if (idx != lastIndex) {
                        lastIndex = idx
                        if (idx >= 0) {
                            val seg = segments[idx]
                            if (!withControls) timeView.text = "${seg.timestampText}  •  ${seg.speaker}"
                            textView.text = seg.text
                        } else {
                            if (!withControls) timeView.text = "[00:00]"
                            textView.text = "♪ ..."
                        }
                    }
                } catch (e: Exception) { /* pencere kapandıysa sessizce dur */ }
                h.postDelayed(this, 300)
            }
        }
        poller = r

        try {
            windowManager.addView(container, params)
            isShowing = true
            h.post(r)
        } catch (e: Exception) {
            // İzin geri alınmış olabilir — sessizce başarısız ol
            root = null; wm = null; handler = null; poller = null
        }
    }

    fun hide() {
        try { poller?.let { handler?.removeCallbacks(it) } } catch (e: Exception) { }
        try { root?.let { wm?.removeView(it) } } catch (e: Exception) { }
        root = null; wm = null; handler = null; poller = null
        isShowing = false
    }
}
