package com.pathaudio.ekranceviri

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.facebook.react.bridge.Arguments
import com.facebook.react.jstasks.HeadlessJsTaskConfig
import com.facebook.react.jstasks.HeadlessJsTaskContext
import java.io.File
import kotlin.math.abs

/**
 * Diğer uygulamaların üzerindeki "Çevir" düğmesi. Akış:
 * düğme → ekran dondurulur → sarı alan çizilir → JavaScript görevi çevirir → sonuç penceresi.
 * Android, ekran izni açıkken bildirim gösterilmesini ister; bu yüzden ön plan hizmetidir.
 */
class CeviriServisi : Service() {
  private val pencereler by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
  private var ekran: EkranAlici? = null
  private var dugme: View? = null
  private var secim: View? = null
  private var sonuc: View? = null
  private var resimAdresi = "" // en son seçilen alanın dosyası
  private var yakalaniyor = false

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val izin = intent?.izinBilgisi()
    if (izin == null) { // bildirimdeki "Kapat"
      stopSelf()
      return START_NOT_STICKY
    }
    try {
      if (Build.VERSION.SDK_INT >= 29) {
        startForeground(1, bildirim(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
      } else {
        startForeground(1, bildirim())
      }
      val yonetici = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
      ekran?.birak()
      ekran = EkranAlici(this, yonetici.getMediaProjection(Activity.RESULT_OK, izin)!!) { stopSelf() }
      if (dugme == null) dugmeyiGoster()
      acik = this
      mesaj("Çevir düğmesi hazır. Çevirmek istediğin ekranı açıp düğmeye bas.")
    } catch (e: Exception) {
      Log.e("EkranCeviri", "Başlatılamadı", e)
      mesaj("Ekrandan çevir başlatılamadı. Tekrar deneyin.")
      stopSelf()
    }
    return START_NOT_STICKY
  }

  @Suppress("DEPRECATION")
  private fun Intent.izinBilgisi(): Intent? = getParcelableExtra(IZIN)

  override fun onDestroy() {
    calisiyor = false
    acik = null
    kaldir(secim)
    kaldir(sonuc)
    kaldir(dugme)
    ekran?.birak()
    super.onDestroy()
  }

  // Ekran dönünce dondurulmuş görüntü ekranla uyuşmaz: açık pencereler kapanır, düğme içeride tutulur
  override fun onConfigurationChanged(yeni: Configuration) {
    super.onConfigurationChanged(yeni)
    secimiKapat()
    sonucuKapat()
    dugme?.let { dugmeyiTasi(it, it.layoutParams as LayoutParams) }
  }

  private fun bildirim(): Notification {
    val yonetici = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
    yonetici.createNotificationChannel(NotificationChannel("ceviri", "Ekrandan çevir", NotificationManager.IMPORTANCE_LOW))
    val kapat = PendingIntent.getService(this, 1, Intent(this, CeviriServisi::class.java), PendingIntent.FLAG_IMMUTABLE)
    return Notification.Builder(this, "ceviri")
      .setSmallIcon(android.R.drawable.ic_menu_crop)
      .setContentTitle("Ekrandan çevir açık")
      .setContentText("Çevirmek için ekrandaki Çevir düğmesine basın.")
      .addAction(Notification.Action.Builder(null, "Kapat", kapat).build())
      .setOngoing(true)
      .build()
  }

  // ---- Sarı düğme: dokununca seçim açılır, sürükleyince yer değiştirir ----

  @SuppressLint("ClickableViewAccessibility")
  private fun dugmeyiGoster() {
    val olcu = ekran!!.olculer()
    val gorunum = yazi("Çevir", 13f, Color.BLACK).apply {
      typeface = Typeface.DEFAULT_BOLD
      gravity = Gravity.CENTER
      background = zemin(SARI, 30)
      elevation = dp(6).toFloat()
    }
    val yer = pencereAyari(dp(60), dp(60), odaklanir = false).apply {
      gravity = Gravity.TOP or Gravity.START
      x = olcu.widthPixels - dp(72)
      y = olcu.heightPixels / 3
    }
    val esik = ViewConfiguration.get(this).scaledTouchSlop
    var dokunX = 0f; var dokunY = 0f; var ilkX = 0; var ilkY = 0; var tasindi = false
    gorunum.setOnTouchListener { v, olay ->
      val farkX = olay.rawX - dokunX
      val farkY = olay.rawY - dokunY
      when (olay.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          dokunX = olay.rawX; dokunY = olay.rawY; ilkX = yer.x; ilkY = yer.y; tasindi = false
        }
        MotionEvent.ACTION_MOVE -> {
          if (abs(farkX) > esik || abs(farkY) > esik) tasindi = true
          if (tasindi) {
            yer.x = ilkX + farkX.toInt()
            yer.y = ilkY + farkY.toInt()
            dugmeyiTasi(v, yer)
          }
        }
        MotionEvent.ACTION_UP -> if (!tasindi) secimiBaslat()
      }
      true
    }
    pencereler.addView(gorunum, yer)
    dugme = gorunum
  }

  private fun dugmeyiTasi(gorunum: View, yer: LayoutParams) {
    val olcu = ekran?.olculer() ?: return
    yer.x = yer.x.coerceIn(0, olcu.widthPixels - dp(60))
    yer.y = yer.y.coerceIn(dp(24), olcu.heightPixels - dp(108))
    pencereler.updateViewLayout(gorunum, yer)
  }

  // ---- Alan seçimi ----

  private fun secimiBaslat() {
    if (yakalaniyor || secim != null) return
    yakalaniyor = true
    sonucuKapat()
    dugme?.visibility = View.GONE
    // Düğme görüntüye girmesin diye ekrandan silinmesi beklenir
    dugme?.postDelayed({
      ekran?.yakala { goruntu ->
        yakalaniyor = false
        if (goruntu != null) {
          secimiGoster(goruntu)
        } else {
          secimiKapat()
          mesaj("Ekran görüntüsü alınamadı. Tekrar deneyin.")
        }
      }
    }, 200)
  }

  private fun secimiGoster(goruntu: Bitmap) {
    lateinit var alan: AlanSecimi
    val kok = object : FrameLayout(this) {
      override fun dispatchKeyEvent(olay: KeyEvent): Boolean {
        if (olay.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(olay)
        val cizimden = SystemClock.uptimeMillis() - alan.sonIptal < 700
        if (olay.action == KeyEvent.ACTION_UP && !cizimden) secimiKapat()
        return true
      }
    }
    val ipucu = kart().apply {
      addView(yazi("Çevirmek istediğin alanı parmağınla çiz", 16f))
      addView(buton("Vazgeç") { secimiKapat() }, tamGenislik())
    }
    val secenekler = kart().apply { visibility = View.GONE }

    alan = AlanSecimi(
      this, goruntu,
      basladi = { ipucu.visibility = View.GONE; secenekler.visibility = View.GONE },
      vazgecildi = { ipucu.visibility = View.VISIBLE },
      secildi = { yer ->
        fun sec(islem: String) = alaniGonder(alan.kes(yer), islem)
        secenekler.removeAllViews()
        secenekler.addView(buton("Çevir", vurgulu = true) { sec("cevir") }, tamGenislik())
        secenekler.addView(buton("Çevir ve nota ekle") { sec("cevirKaydet") }, tamGenislik())
        secenekler.addView(buton("Çevirmeden nota ekle") { sec("kaydet") }, tamGenislik())
        secenekler.addView(buton("Vazgeç") { secimiKapat() }, tamGenislik())
        // Seçenekler, seçilen alanın üstünü kapatmasın diye ekranın öbür yarısında açılır
        val altta = yer.centerY() < kok.height / 2
        secenekler.layoutParams = kartYeri(if (altta) Gravity.BOTTOM else Gravity.TOP)
        secenekler.visibility = View.VISIBLE
      }
    )
    kok.addView(alan, FrameLayout.LayoutParams(-1, -1))
    kok.addView(ipucu, kartYeri(Gravity.TOP))
    kok.addView(secenekler, kartYeri(Gravity.BOTTOM))

    val olcu = ekran?.olculer() ?: return
    pencereler.addView(kok, pencereAyari(olcu.widthPixels, olcu.heightPixels, odaklanir = true).apply {
      gravity = Gravity.TOP or Gravity.START
    })
    secim = kok
  }

  private fun secimiKapat() {
    kaldir(secim)
    secim = null
    dugme?.visibility = View.VISIBLE
  }

  // ---- JavaScript görevi ----

  private fun alaniGonder(resim: Bitmap?, islem: String) {
    secimiKapat()
    if (resim == null) return
    val klasor = File(filesDir, "ekran").apply { mkdirs() }
    val dosya = File(klasor, "${System.currentTimeMillis()}.jpg")
    dosya.outputStream().use { resim.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    resimAdresi = Uri.fromFile(dosya).toString()
    if (islem != "kaydet") pencereGoster("Çevriliyor...", "")
    goreviBaslat(islem)
  }

  /** servisler/ekranCeviri.js dosyasındaki alaniIsle fonksiyonunu çalıştırır */
  private fun goreviBaslat(islem: String, metin: String = "") {
    val react = EkranCeviriModule.reactContext
    if (react == null || !react.hasActiveReactInstance()) {
      hataGoster("PathAudio kapanmış. Uygulamayı açıp tekrar deneyin.")
      return
    }
    val bilgi = Arguments.createMap().apply {
      putString("islem", islem)
      putString("resim", resimAdresi)
      putString("metin", metin)
    }
    HeadlessJsTaskContext.getInstance(react).startTask(HeadlessJsTaskConfig("EkranCeviri", bilgi, 0, true))
  }

  // ---- Sonuç penceresi ----

  fun sonucGoster(metin: String, kaydedildi: Boolean) {
    if (kaydedildi) notEklendi()
    if (sonuc == null) return // beklerken kullanıcı pencereyi kapattı
    val dugmeler = mutableListOf(buton("Kopyala", vurgulu = true) { kopyala(metin) })
    if (!kaydedildi) dugmeler += notDugmesi(metin)
    pencereGoster("Çeviri", metin, dugmeler)
  }

  fun hataGoster(mesaj: String) {
    pencereGoster("Çevrilemedi", mesaj, listOf(
      buton("Tekrar dene", vurgulu = true) { pencereGoster("Çevriliyor...", ""); goreviBaslat("cevir") }
    ))
  }

  fun notEklendi() = mesaj("Notlara eklendi ✓")

  private fun notDugmesi(metin: String): TextView {
    lateinit var gorunum: TextView
    gorunum = buton("Nota ekle") {
      gorunum.isEnabled = false // iki kez basılınca iki not olmasın
      gorunum.alpha = 0.5f
      goreviBaslat("kaydet", metin)
    }
    return gorunum
  }

  private fun pencereGoster(baslik: String, metin: String, dugmeler: List<TextView> = emptyList()) {
    sonucuKapat()
    val olcu = ekran?.olculer() ?: return
    val pencere = kart()
    pencere.addView(yazi(baslik, 17f).apply { typeface = Typeface.DEFAULT_BOLD })
    if (metin.isNotEmpty()) {
      val enFazla = (olcu.heightPixels * 0.42f).toInt()
      val kaydirma = object : ScrollView(this) {
        override fun onMeasure(en: Int, boy: Int) =
          super.onMeasure(en, MeasureSpec.makeMeasureSpec(enFazla, MeasureSpec.AT_MOST))
      }
      kaydirma.addView(yazi(metin, 16f))
      pencere.addView(kaydirma, tamGenislik())
    }
    val sira = LinearLayout(this)
    (dugmeler + buton("Kapat") { sonucuKapat() }).forEach {
      sira.addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
    }
    pencere.addView(sira, tamGenislik())
    pencereler.addView(pencere, pencereAyari(kartGenisligi(), -2, odaklanir = false).apply {
      gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
      y = dp(56)
    })
    sonuc = pencere
  }

  private fun sonucuKapat() {
    kaldir(sonuc)
    sonuc = null
  }

  private fun kopyala(metin: String) {
    val pano = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
    pano.setPrimaryClip(ClipData.newPlainText("Çeviri", metin))
    mesaj("Kopyalandı.")
  }

  // ---- Görünüm yardımcıları ----

  private fun dp(deger: Int) = (deger * resources.displayMetrics.density).toInt()

  private fun mesaj(metin: String) = Toast.makeText(applicationContext, metin, Toast.LENGTH_LONG).show()

  private fun kaldir(gorunum: View?) {
    if (gorunum != null) pencereler.removeViewImmediate(gorunum)
  }

  private fun kartGenisligi() = minOf(ekran!!.olculer().widthPixels - dp(24), dp(520))

  private fun kartYeri(dikey: Int) =
    FrameLayout.LayoutParams(kartGenisligi(), -2, dikey or Gravity.CENTER_HORIZONTAL).apply {
      topMargin = dp(56)
      bottomMargin = dp(64)
    }

  private fun tamGenislik() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }

  // Durum çubuğu ve çentik dahil bütün ekranı kullanabilen pencere
  private fun pencereAyari(en: Int, boy: Int, odaklanir: Boolean): LayoutParams {
    var bayraklar = LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or
      LayoutParams.FLAG_HARDWARE_ACCELERATED
    if (!odaklanir) bayraklar = bayraklar or LayoutParams.FLAG_NOT_FOCUSABLE
    val ayar = LayoutParams(en, boy, LayoutParams.TYPE_APPLICATION_OVERLAY, bayraklar, PixelFormat.TRANSLUCENT)
    if (Build.VERSION.SDK_INT >= 30) {
      ayar.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
      ayar.fitInsetsTypes = 0
    } else if (Build.VERSION.SDK_INT >= 28) {
      ayar.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
    return ayar
  }

  private fun zemin(renk: Int, yaricap: Int) = GradientDrawable().apply {
    setColor(renk)
    cornerRadius = dp(yaricap).toFloat()
  }

  private fun kart() = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(12), dp(16), dp(12))
    background = zemin(0xFA15191F.toInt(), 20)
    isClickable = true // karta dokunmak alttaki seçimi bozmasın
  }

  private fun yazi(metin: String, boyut: Float, renk: Int = Color.WHITE) = TextView(this).apply {
    text = metin
    textSize = boyut
    setTextColor(renk)
  }

  private fun buton(metin: String, vurgulu: Boolean = false, basinca: () -> Unit) =
    yazi(metin, 15f, if (vurgulu) Color.BLACK else Color.WHITE).apply {
      typeface = Typeface.DEFAULT_BOLD
      gravity = Gravity.CENTER
      minHeight = dp(48)
      setPadding(dp(8), dp(8), dp(8), dp(8))
      background = zemin(if (vurgulu) SARI else 0xFF2A313B.toInt(), 14)
      setOnClickListener { basinca() }
    }

  companion object {
    private const val IZIN = "izin"
    private const val SARI = 0xFFFFEB3B.toInt()

    /** Çalışan hizmet; kapalıyken null */
    var acik: CeviriServisi? = null
      private set

    var calisiyor = false
      private set

    fun baslat(context: Context, izin: Intent) {
      calisiyor = true
      context.startForegroundService(Intent(context, CeviriServisi::class.java).putExtra(IZIN, izin))
    }
  }
}
