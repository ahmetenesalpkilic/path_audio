package com.pathaudio.ekranceviri

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display

/**
 * Ekrandan tek kare alır. Android 14+ bir izinle yalnızca bir sanal ekran açtırır; bu yüzden
 * sanal ekran bir kez kurulur, kare alınmadığı sürece yüzeyi boş kalır (ekran okunmaz).
 */
class EkranAlici(context: Context, private val izin: MediaProjection, private val izinBitti: () -> Unit) {
  private val anaIs = Handler(Looper.getMainLooper())
  private val ekran = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY)
  private var sanalEkran: VirtualDisplay? = null

  private val dinleyici = object : MediaProjection.Callback() {
    override fun onStop() = izinBitti()
  }

  init {
    izin.registerCallback(dinleyici, anaIs)
  }

  @Suppress("DEPRECATION")
  fun olculer() = DisplayMetrics().also { ekran.getRealMetrics(it) }

  /** Görüntüyü sonuc'a verir; 4 saniyede alınamazsa null verir. */
  fun yakala(sonuc: (Bitmap?) -> Unit) {
    val olcu = olculer()
    val okuyucu = ImageReader.newInstance(olcu.widthPixels, olcu.heightPixels, PixelFormat.RGBA_8888, 2)
    var bitti = false

    fun bitir(resim: Bitmap?) {
      if (bitti) return
      bitti = true
      anaIs.removeCallbacksAndMessages(okuyucu)
      sanalEkran?.surface = null
      okuyucu.close()
      sonuc(resim)
    }

    okuyucu.setOnImageAvailableListener({
      val resim = if (bitti) null else okuyucu.acquireLatestImage()?.use { it.bitmapYap() }
      // Bazı cihazlarda ilk kare boş gelir; dolu kare beklenir
      if (resim != null && !bosMu(resim)) bitir(resim)
    }, anaIs)
    anaIs.postAtTime({ bitir(null) }, okuyucu, android.os.SystemClock.uptimeMillis() + 4000)

    val eski = sanalEkran
    if (eski == null) {
      sanalEkran = izin.createVirtualDisplay(
        "PathAudio", olcu.widthPixels, olcu.heightPixels, olcu.densityDpi,
        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, okuyucu.surface, null, anaIs
      )
    } else {
      eski.resize(olcu.widthPixels, olcu.heightPixels, olcu.densityDpi)
      eski.surface = okuyucu.surface
    }
  }

  fun birak() {
    izin.unregisterCallback(dinleyici)
    sanalEkran?.release()
    izin.stop()
  }

  private fun Image.bitmapYap(): Bitmap {
    val katman = planes[0]
    // Satırlar bellekte daha geniş durabilir: önce geniş okunur, sonra kırpılır
    val genis = Bitmap.createBitmap(katman.rowStride / katman.pixelStride, height, Bitmap.Config.ARGB_8888)
    genis.copyPixelsFromBuffer(katman.buffer)
    return Bitmap.createBitmap(genis, 0, 0, width, height)
  }

  private fun bosMu(resim: Bitmap): Boolean {
    for (y in 0..11) for (x in 0..7) {
      if (resim.getPixel((resim.width - 1) * x / 7, (resim.height - 1) * y / 11) != 0) return false
    }
    return true
  }
}
