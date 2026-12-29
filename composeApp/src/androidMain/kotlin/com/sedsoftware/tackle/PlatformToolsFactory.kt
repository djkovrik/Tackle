package com.sedsoftware.tackle

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.sedsoftware.tackle.ads.OpeningAd
import com.github.panpf.sketch.SingletonSketch
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.model.AppClientData
import com.sedsoftware.tackle.domain.model.AppLocale
import java.util.Locale
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Suppress("FunctionName")
fun PlatformToolsFactory(context: Context): TacklePlatformTools =
    object : TacklePlatformTools {
        private val languageCodeLength = 2
        private val app get() = context.applicationContext as TackleApp

        override val supportsFirebaseDeletion get() = app.firebaseDeletion.configured

        override suspend fun imageCacheBytes(): Long = SingletonSketch.get(context).imageCacheBytes()

        override suspend fun stopPushForDeletion() {
            app.crashConsent.suppressForDeletion()
            app.push.stopForDeletion()
        }

        override suspend fun deleteWebPush() = app.push.deleteWebPush()

        override suspend fun deleteRelay() = app.push.deleteRelay()

        override suspend fun deleteMessagingToken() = app.firebaseDeletion.deleteMessagingToken()

        override suspend fun deleteInstallation() = app.firebaseDeletion.deleteInstallation()

        override suspend fun discardReports() = app.crashConsent.discardForDeletion()

        override suspend fun erasePrivateFiles() = withContext(Dispatchers.IO) {
            withContext(Dispatchers.Main) { OpeningAd.sdkConsent.withdraw() }
            val ads = app.getSharedPreferences("app_open", Context.MODE_PRIVATE)
            // Keep only the installation-wide launch and display limits.
            val editor = ads.edit()
            ads.all.keys.filterNot { it == "shown" || it == "starts" }.forEach { editor.remove(it) }
            check(editor.commit())
            app.push.eraseInstallation()
            val resolver = app.contentResolver
            resolver.persistedUriPermissions.forEach {
                val read = if (it.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0
                val write = if (it.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0
                resolver.releasePersistableUriPermission(it.uri, read or write)
            }
            val sketch = SingletonSketch.get(app)
            val managed = setOf(sketch.downloadCache.directory.toFile(), sketch.resultCache.directory.toFile())
            eraseTemporaryFiles(app.cacheDir, managed)
            app.externalCacheDirs.filterNotNull().forEach { eraseTemporaryFiles(it, managed) }
        }

        override suspend fun clearImageCaches() {
            SingletonSketch.get(context).clearImageCaches()
        }

        override fun openUrl(url: String?) {
            val uri = url?.toUri() ?: return
            val intent = Intent().apply {
                action = if (uri.scheme == "mailto") Intent.ACTION_SENDTO else Intent.ACTION_VIEW
                data = uri
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }

        override fun getClientData(): AppClientData {
            val scheme = context.getString(R.string.app_scheme)
            val host = context.getString(R.string.app_host)
            return AppClientData(
                name = context.getString(R.string.app_name),
                uri = "$scheme://$host",
                scopes = context.getString(R.string.app_scopes),
                website = context.getString(R.string.app_website),
            )
        }

        override fun getCurrentLocale(): AppLocale {
            val locale: Locale = context.resources.configuration.locales.get(0)

            return AppLocale(
                languageName = locale.displayLanguage.capitalizeDisplayName(locale),
                languageCode = locale.language
            )
        }

        override fun getAvailableLocales(): List<AppLocale> {
            val locale: Locale = context.resources.configuration.locales.get(0)
            val locales: Array<Locale> = Locale.getAvailableLocales()

            return locales
                .filter { it.language.length == languageCodeLength }
                .distinctBy { it.language }
                .map { AppLocale(languageName = it.displayLanguage.capitalizeDisplayName(locale), languageCode = it.language) }
        }

        override fun shareStatus(title: String, url: String) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TITLE, title)
                putExtra(Intent.EXTRA_TEXT, url)
            }
                context.startActivity(Intent.createChooser(shareIntent, null).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }

        private fun String.capitalizeDisplayName(locale: Locale): String =
            this.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }
