package com.sedsoftware.tackle

import com.github.panpf.sketch.PlatformContext
import com.github.panpf.sketch.SingletonSketch
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.model.AppClientData
import com.sedsoftware.tackle.domain.model.AppLocale
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.CoreGraphics.CGRectGetMidX
import platform.CoreGraphics.CGRectGetMidY
import platform.CoreGraphics.CGRectMake
import platform.Foundation.ISOLanguageCodes
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleLanguageCode
import platform.Foundation.NSURL
import platform.Foundation.currentLocale
import platform.Foundation.languageCode
import platform.UIKit.UIApplication
import platform.UIKit.popoverPresentationController
import platform.UIKit.UIActivityViewController
import kotlin.coroutines.resume

@Suppress("FunctionName")
fun PlatformToolsFactory(): TacklePlatformTools =
    object : TacklePlatformTools {
        private val languageCodeLength = 2

        override suspend fun clearImageCaches() {
            SingletonSketch.get(PlatformContext.INSTANCE).clearImageCaches()
        }

        override fun openUrl(url: String?) {
            val nsUrl = url?.let { NSURL.URLWithString(it) } ?: return
            UIApplication.sharedApplication.openURL(nsUrl)
        }

        override suspend fun openUrlAndAwaitResult(url: String) {
            val nsUrl = requireNotNull(NSURL.URLWithString(url))
            val opened = suspendCancellableCoroutine<Boolean> { continuation ->
                UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any>()) { success ->
                    continuation.resume(success)
                }
            }
            check(opened) { "Cannot open browser" }
        }

        override fun getClientData(): AppClientData {
            return AppClientData(
                name = "Tackle",
                uri = "tackle://sedsoftware.com",
                scopes = "read write push",
                website = "https://sedsoftware.com/"
            )
        }

        override fun getCurrentLocale(): AppLocale {
            val locale: NSLocale = NSLocale.currentLocale
            return AppLocale(
                languageName = locale.displayNameForKey(NSLocaleLanguageCode, locale.languageCode).orEmpty(),
                languageCode = locale.languageCode,
            )
        }

        override fun getAvailableLocales(): List<AppLocale> {
            val codes = NSLocale.ISOLanguageCodes
            val locale: NSLocale = NSLocale.currentLocale
            return codes
                .filterNotNull()
                .filter { code -> code.toString().length == languageCodeLength }
                .map { code ->
                    AppLocale(
                        languageName = locale.displayNameForKey(NSLocaleLanguageCode, code).orEmpty(),
                        languageCode = code.toString(),
                    )
                }
                .distinctBy { it.languageCode }
        }

        @OptIn(ExperimentalForeignApi::class)
        override fun shareStatus(title: String, url: String) {
            val textToShare = "$title\n$url"
            val currentViewController = UIApplication.sharedApplication().keyWindow?.rootViewController ?: return
            val activityViewController = UIActivityViewController(listOf(textToShare), null)
            activityViewController.popoverPresentationController?.let { popover ->
                val anchor = currentViewController.view
                val bounds = anchor.bounds
                popover.sourceView = anchor
                popover.sourceRect = CGRectMake(CGRectGetMidX(bounds), CGRectGetMidY(bounds), 1.0, 1.0)
            }
            currentViewController.presentViewController(
                viewControllerToPresent = activityViewController,
                animated = true,
                completion = null
            )
        }
    }
