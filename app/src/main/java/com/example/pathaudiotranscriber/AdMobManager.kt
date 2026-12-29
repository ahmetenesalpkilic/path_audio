package com.example.pathaudiotranscriber

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

/**
 * Tam ekran reklamları yalnızca açık kullanıcı eylemlerinde ve kontrollü sıklıkta gösterir.
 * Reklam yoksa veya yüklenemezse, uygulama akışı bekletilmeden devam eder.
 */
class AdMobManager(private val context: Context) {
    private var interstitialAd: InterstitialAd? = null
    private val preferences = context.getSharedPreferences("PathAudioAds", Context.MODE_PRIVATE)

    fun loadInterstitial() {
        if (interstitialAd != null) return
        InterstitialAd.load(
            context,
            BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    interstitialAd = null
                }
            }
        )
    }

    fun showAtNaturalBreak(activity: Activity, onContinue: () -> Unit) {
        val actionCount = preferences.getInt("eligible_action_count", 0) + 1
        preferences.edit().putInt("eligible_action_count", actionCount).apply()

        // En fazla iki uygun eylemde bir ve üç dakikada bir: tekrarlayan reklamları önler.
        val lastShownAt = preferences.getLong("last_interstitial_at", 0L)
        val mayShow = actionCount % 2 == 0 && System.currentTimeMillis() - lastShownAt >= 3 * 60 * 1000L
        val ad = interstitialAd
        if (!mayShow || ad == null) {
            onContinue()
            loadInterstitial()
            return
        }

        interstitialAd = null
        var didContinue = false
        fun continueOnce() {
            if (!didContinue) {
                didContinue = true
                onContinue()
            }
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                preferences.edit().putLong("last_interstitial_at", System.currentTimeMillis()).apply()
            }

            override fun onAdDismissedFullScreenContent() {
                continueOnce()
                loadInterstitial()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                continueOnce()
                loadInterstitial()
            }
        }
        ad.show(activity)
    }
}

@Composable
fun BottomBannerAd(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val widthDp = LocalConfiguration.current.screenWidthDp
    val adSize = remember(widthDp) {
        AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)
    }
    val adView = remember(adSize) {
        AdView(context).apply {
            adUnitId = BuildConfig.ADMOB_BANNER_UNIT_ID
            setAdSize(adSize)
            loadAd(AdRequest.Builder().build())
        }
    }

    AndroidView(factory = { adView }, modifier = modifier.fillMaxWidth().wrapContentHeight())
    DisposableEffect(adView) {
        onDispose { adView.destroy() }
    }
}
