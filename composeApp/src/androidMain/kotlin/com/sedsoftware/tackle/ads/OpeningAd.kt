package com.sedsoftware.tackle.ads

import android.app.Activity
import com.sedsoftware.tackle.BuildConfig
import com.yandex.mobile.ads.appopenad.AppOpenAd
import com.yandex.mobile.ads.appopenad.AppOpenAdEventListener
import com.yandex.mobile.ads.appopenad.AppOpenAdLoadListener
import com.yandex.mobile.ads.appopenad.AppOpenAdLoader
import com.yandex.mobile.ads.common.AdError
import com.yandex.mobile.ads.common.AdRequest
import com.yandex.mobile.ads.common.AdRequestError
import com.yandex.mobile.ads.common.ImpressionData
import com.yandex.mobile.ads.common.YandexAds

/** One SDK instance per process, including across Activity recreation. */
internal class SdkConsent(private val update: (Boolean) -> Unit) {
    private var granted = false

    fun configure(consent: Boolean) {
        update(consent)
        granted = consent
    }

    fun withdraw() {
        if (granted) configure(false)
    }
}

internal class OpeningAd(
    private val activity: Activity,
    private val eligible: () -> Boolean,
    private val shown: () -> Unit,
) : AppOpenAdLoadListener {
    companion object {
        val sdkConsent = SdkConsent { YandexAds.setUserConsent(it) }
    }

    private var loader: AppOpenAdLoader? = null

    fun request(consent: Boolean) {
        val context = activity.application
        runCatching {
            YandexAds.setLocationTracking(false)
            YandexAds.setAppAdAnalyticsReporting(false)
            sdkConsent.configure(consent)
            YandexAds.initialize(context) {
                if (eligible()) runCatching {
                    loader = AppOpenAdLoader(context)
                    loader?.loadAd(AdRequest.Builder(BuildConfig.APP_OPEN_ID).build(), this)
                }
            }
        }
    }

    fun cancel() {
        loader?.cancelLoading()
        loader = null
    }

    override fun onAdFailedToLoad(error: AdRequestError) {
        loader = null
    }

    override fun onAdLoaded(appOpenAd: AppOpenAd) {
        loader = null
        if (!eligible() || !activity.hasWindowFocus()) return
        runCatching {
            appOpenAd.setAdEventListener(object : AppOpenAdEventListener {
                override fun onAdShown() = shown()
                override fun onAdFailedToShow(adError: AdError) = appOpenAd.setAdEventListener(null)
                override fun onAdDismissed() = appOpenAd.setAdEventListener(null)
                override fun onAdClicked() = Unit
                override fun onAdImpression(impressionData: ImpressionData?) = Unit
            })
            appOpenAd.show(activity)
        }
    }
}
