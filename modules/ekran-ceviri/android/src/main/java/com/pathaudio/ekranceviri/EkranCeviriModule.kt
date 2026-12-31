package com.pathaudio.ekranceviri

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.facebook.react.bridge.ReactContext
import expo.modules.kotlin.Promise
import expo.modules.kotlin.functions.Queues
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

private const val EKRAN_IZNI = 4200

/** JavaScript'in çağırdığı fonksiyonlar. Çeviri ve not kaydı JavaScript tarafındadır. */
class EkranCeviriModule : Module() {
  private var bekleyen: Promise? = null

  override fun definition() = ModuleDefinition {
    Name("EkranCeviri")

    OnCreate { reactContext = appContext.reactContext as? ReactContext }

    Function("acikMi") { CeviriServisi.calisiyor }

    Function("izinVarMi") { Settings.canDrawOverlays(appContext.reactContext) }

    Function("izinEkraniniAc") {
      val adres = Uri.parse("package:" + appContext.reactContext!!.packageName)
      appContext.throwingActivity.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, adres))
    }

    // Android'in "ekran kaydedilsin mi" penceresini açar; onaylanınca hizmet başlar
    AsyncFunction("ac") { promise: Promise ->
      val aktivite = appContext.throwingActivity
      val yonetici = aktivite.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
      bekleyen = promise
      // Android 14+: tek uygulama yerine bütün ekran istenir, yoksa başka uygulama okunamaz
      val istek = if (Build.VERSION.SDK_INT >= 34) {
        yonetici.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
      } else {
        yonetici.createScreenCaptureIntent()
      }
      aktivite.startActivityForResult(istek, EKRAN_IZNI)
    }.runOnQueue(Queues.MAIN)

    OnActivityResult { aktivite, sonuc ->
      if (sonuc.requestCode == EKRAN_IZNI) {
        val izin = sonuc.data
        if (sonuc.resultCode == Activity.RESULT_OK && izin != null) {
          CeviriServisi.baslat(aktivite, izin)
          bekleyen?.resolve(null)
        } else {
          bekleyen?.reject("IZIN_YOK", "Ekran izni verilmediği için açılmadı.", null)
        }
        bekleyen = null
      }
    }

    AsyncFunction("kapat") { CeviriServisi.acik?.stopSelf() }.runOnQueue(Queues.MAIN)

    AsyncFunction("sonucGoster") { metin: String, kaydedildi: Boolean ->
      CeviriServisi.acik?.sonucGoster(metin, kaydedildi)
    }.runOnQueue(Queues.MAIN)

    AsyncFunction("hataGoster") { mesaj: String ->
      CeviriServisi.acik?.hataGoster(mesaj)
    }.runOnQueue(Queues.MAIN)

    AsyncFunction("notEklendi") { CeviriServisi.acik?.notEklendi() }.runOnQueue(Queues.MAIN)
  }

  companion object {
    /** Hizmet, JavaScript görevini bununla başlatır */
    var reactContext: ReactContext? = null
  }
}
