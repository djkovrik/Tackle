package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.AppClientData
import com.sedsoftware.tackle.domain.model.AppLocale

interface InstallationCleanup {
    suspend fun erasePrivateFiles() = Unit

    val supportsFirebaseDeletion: Boolean get() = false
    suspend fun stopPushForDeletion() = Unit
    suspend fun deleteWebPush() = Unit
    suspend fun deleteRelay() = Unit
    suspend fun deleteMessagingToken() = Unit
    suspend fun deleteInstallation() = Unit
    suspend fun discardReports() = Unit


}

interface TacklePlatformTools : InstallationCleanup {
    suspend fun imageCacheBytes(): Long? = null

    /** Evict downloaded, decoded and in-memory images from the active Sketch instance. */
    suspend fun clearImageCaches()

    /**
     * Open web browser with given url
     *
     * @param url target url
     */
    fun openUrl(url: String?)

    /** Complete when the platform accepts the request, or throw if the URL cannot be opened. */
    suspend fun openUrlAndAwaitResult(url: String) = openUrl(url)

    /**
     * Get current application client data
     */
    fun getClientData(): AppClientData

    /**
     * Get current system locale
     */
    fun getCurrentLocale(): AppLocale

    /**
     * Get all locales available at the device
     */
    fun getAvailableLocales(): List<AppLocale>

    /**
     * Open share content dialog for given url
     *
     * @param title status title
     * @param url link to share
     */
    fun shareStatus(title: String, url: String)
}
