package com.maximasoft.silencecut.core.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.maximasoft.silencecut.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Light ads, following Play's policies:
 * - consent first (UMP); no ad request before it allows them;
 * - one anchored banner on the home and result screens, never next to the cut/cancel buttons;
 * - an interstitial only at the natural break between "processing finished" and the result,
 *   never while a file is being processed, at most once every 2 minutes.
 */
class AdsManager(private val context: Context, private val scope: CoroutineScope) {
    private val consent: ConsentInformation = UserMessagingPlatform.getConsentInformation(context)
    private val initialized = AtomicBoolean(false)
    private val _canRequest = MutableStateFlow(false)
    val canRequestAds: StateFlow<Boolean> = _canRequest.asStateFlow()

    private var interstitial: InterstitialAd? = null
    private var lastInterstitial = 0L

    val privacyOptionsRequired: Boolean
        get() = consent.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun gatherConsent(activity: Activity) {
        val params = ConsentRequestParameters.Builder().build()
        consent.requestConsentInfoUpdate(activity, params, {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { _ -> afterConsent() }
        }, { _ -> afterConsent() })
        if (consent.canRequestAds()) afterConsent()
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { }
    }

    private fun afterConsent() {
        if (!consent.canRequestAds()) return
        _canRequest.value = true
        if (!initialized.getAndSet(true)) {
            scope.launch(Dispatchers.IO) {
                MobileAds.initialize(context) {}
                launch(Dispatchers.Main) { loadInterstitial() }
            }
        }
    }

    private fun loadInterstitial() {
        if (!_canRequest.value || interstitial != null) return
        InterstitialAd.load(context, BuildConfig.AD_INTERSTITIAL, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
            override fun onAdFailedToLoad(error: LoadAdError) { interstitial = null }
        })
    }

    /** Natural break (processing just finished). Shows an interstitial only if every rule allows it. */
    fun onNaturalBreak(activity: Activity) {
        val now = SystemClock.elapsedRealtime()
        val ad = interstitial
        val allowed = _canRequest.value && ad != null &&
            (lastInterstitial == 0L || now - lastInterstitial > 120_000)
        if (!allowed || ad == null) { loadInterstitial(); return }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { interstitial = null; loadInterstitial() }
            override fun onAdFailedToShowFullScreenContent(error: AdError) { interstitial = null; loadInterstitial() }
        }
        lastInterstitial = now
        ad.show(activity)
    }
}

/** Anchored adaptive banner; renders nothing until consent allows ad requests. */
@Composable
fun BannerAd(ads: AdsManager, modifier: Modifier = Modifier) {
    val can by ads.canRequestAds.collectAsState()
    if (!can) return
    val widthDp = LocalConfiguration.current.screenWidthDp
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { ctx ->
            AdView(ctx).apply {
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx, widthDp))
                adUnitId = BuildConfig.AD_BANNER
                loadAd(AdRequest.Builder().build())
            }
        },
        onRelease = { it.destroy() },
    )
}
