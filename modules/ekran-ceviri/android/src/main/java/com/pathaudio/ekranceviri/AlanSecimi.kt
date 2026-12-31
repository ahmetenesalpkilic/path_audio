package com.pathaudio.ekranceviri

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View

/** Dondurulmuş ekran görüntüsü üzerinde parmakla sarı alan çizdirir. */
@SuppressLint("ViewConstructor")
class AlanSecimi(
  context: Context,
  private val goruntu: Bitmap,
  private val basladi: () -> Unit,
  private val secildi: (Rect) -> Unit,
  private val vazgecildi: () -> Unit
) : View(context) {
  private val yogunluk = resources.displayMetrics.density
  private val karartma = Paint().apply { color = 0x99000000.toInt() }
  private val sariDolgu = Paint().apply { color = 0x66FFEB3B }
  private val sariCerceve = Paint().apply {
    color = 0xFFFFEB3B.toInt()
    style = Paint.Style.STROKE
    strokeWidth = 3 * yogunluk
  }
  private val konum = IntArray(2)
  private var ilkX = 0f
  private var ilkY = 0f
  private var alan: Rect? = null

  /** Kenardan başlayan çizimi Android "geri" hareketi sanıp iptal edebilir */
  var sonIptal = 0L
    private set

  init {
    goruntu.density = Bitmap.DENSITY_NONE
  }

  /** Seçilen alanı ekran görüntüsünden keser */
  fun kes(secim: Rect): Bitmap? {
    getLocationOnScreen(konum)
    val yer = Rect(secim)
    yer.offset(konum[0], konum[1])
    if (!yer.intersect(0, 0, goruntu.width, goruntu.height)) return null
    return Bitmap.createBitmap(goruntu, yer.left, yer.top, yer.width(), yer.height())
  }

  override fun onDraw(tuval: Canvas) {
    getLocationOnScreen(konum)
    val x = -konum[0].toFloat()
    val y = -konum[1].toFloat()
    tuval.drawBitmap(goruntu, x, y, null)
    tuval.drawPaint(karartma)
    val secim = alan ?: return
    tuval.save()
    tuval.clipRect(secim)
    tuval.drawBitmap(goruntu, x, y, null)
    tuval.drawRect(secim, sariDolgu)
    tuval.restore()
    tuval.drawRect(secim, sariCerceve)
  }

  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(olay: MotionEvent): Boolean {
    when (olay.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        ilkX = olay.x
        ilkY = olay.y
        alan = null
        basladi()
      }
      MotionEvent.ACTION_MOVE -> alan = dikdortgen(olay)
      MotionEvent.ACTION_UP -> {
        val secim = dikdortgen(olay)
        val enAz = 24 * yogunluk
        if (secim.width() >= enAz && secim.height() >= enAz) {
          alan = secim
          secildi(secim)
        } else {
          alan = null
          vazgecildi()
        }
      }
      MotionEvent.ACTION_CANCEL -> {
        alan = null
        sonIptal = SystemClock.uptimeMillis()
        vazgecildi()
      }
    }
    invalidate()
    return true
  }

  // Parmak hangi yöne çekilirse çekilsin görünümün içinde kalan dikdörtgen
  private fun dikdortgen(olay: MotionEvent) = Rect(
    minOf(ilkX, olay.x).toInt().coerceIn(0, width),
    minOf(ilkY, olay.y).toInt().coerceIn(0, height),
    maxOf(ilkX, olay.x).toInt().coerceIn(0, width),
    maxOf(ilkY, olay.y).toInt().coerceIn(0, height)
  )
}
