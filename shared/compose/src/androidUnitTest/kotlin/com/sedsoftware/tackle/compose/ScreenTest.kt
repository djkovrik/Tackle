package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import sergio.sastre.composable.preview.scanner.common.CommonComposablePreviewScanner
import sergio.sastre.composable.preview.scanner.core.preview.ComposablePreview
import java.io.File

@RunWith(Parameterized::class)
class ScreenTest(
    @Suppress("UNUSED_PARAMETER") scene: String,
    theme: String,
    private val preview: ComposablePreview<*>,
) {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            locale = "en",
            nightMode = if (theme == "dark") NightMode.NIGHT else NightMode.NOTNIGHT,
        ),
        maxPercentDifference = 0.0,
    )

    @Test
    fun render() {
        paparazzi.snapshot {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                PreviewContextConfigurationEffect()
                preview()
            }
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}-{1}")
        @Suppress("DEPRECATION") // Compose Multiplatform 1.8 uses the JetBrains Preview annotation.
        fun scenes(): List<Array<Any>> {
            val previews = CommonComposablePreviewScanner()
                .scanPackageTrees("com.sedsoftware.tackle.compose.preview")
                .includePrivatePreviews()
                .getPreviews()
                .sortedBy { it.methodName }
            check(previews.isNotEmpty()) { "No screenshot previews discovered" }
            val names = previews.map { it.methodName.removePrefix("Preview") }
            check(names.distinct().size == names.size) { "Screenshot scene names must be unique" }
            val cases = names.zip(previews).flatMap { (name, preview) ->
                listOf("light", "dark").map { theme -> arrayOf(name, theme, preview) }
            }
            if (System.getProperty("paparazzi.test.verify").toBoolean()) {
                checkGoldens(cases.map { (name, theme) -> "$name-$theme" })
            }
            // Remove each name when promoting its approved light and dark pair.
            val candidates = setOf(
                "CatalogMulberry", "CatalogMulberryType", "CatalogMulberryType130", "CatalogMulberryType160", "CatalogMulberryIcons",
                "CatalogMulberryButtons", "CatalogMulberryFields", "CatalogMulberryChoices", "CatalogMulberryControls160", "CatalogMulberryFocus",
                "CatalogMulberryDropdown", "CatalogMulberrySheet160", "CatalogMulberryMessages",
                "CatalogMulberryLoading", "CatalogMulberryEmpty", "CatalogMulberryFailure160",
                "CatalogMulberrySections", "CatalogMulberryPage160",
            )
            check(names.containsAll(candidates)) { "Missing candidate previews: ${candidates - names.toSet()}" }
            val candidatesOnly = System.getProperty("app.cash.paparazzi.tackleCandidates").toBoolean()
            return cases.filter { (name) -> (name.toString() in candidates) == candidatesOnly }
        }

        private fun checkGoldens(cases: List<String>) {
            val testClass = ScreenTest::class.java
            val prefix = "${testClass.packageName}_${testClass.simpleName}_${ScreenTest::render.name}"
            val expected = cases.mapTo(mutableSetOf()) { "$prefix[$it].png" }
            val directory = File(System.getProperty("paparazzi.snapshot.dir"), "images")
            val orphaned = directory.listFiles().orEmpty()
                .filter { it.extension == "png" && it.name.startsWith("$prefix[") && it.name !in expected }
                .map { it.name }
                .sorted()
            check(orphaned.isEmpty()) { "Remove goldens for deleted screenshot scenes: ${orphaned.joinToString()}" }
        }
    }
}
