plugins {
    alias(libs.plugins.compose)
    id("tackle.config.android")
    id("tackle.config.multiplatform")
    id("tackle.config.compose")
    alias(libs.plugins.paparazzi)
}

kotlin {
    sourceSets {
        all {
            languageSettings {
                optIn("org.jetbrains.compose.resources.ExperimentalResourceApi")
                optIn("androidx.compose.material3.ExperimentalMaterial3Api")
            }
        }

        val desktopMain by getting

        androidUnitTest.dependencies {
            implementation(libs.test.preview.scanner)
            implementation(libs.test.junit4)
        }

        commonMain.dependencies {
            implementation(project(":shared:domain"))
            implementation(project(":shared:component:discover"))
            implementation(project(":shared:utils"))

            implementation(project(":shared:component:root"))
            implementation(project(":shared:component:auth"))
            implementation(project(":shared:component:main"))
            implementation(project(":shared:component:main:child:alternatetext"))
            implementation(project(":shared:component:main:child:viewmedia"))
            implementation(project(":shared:component:status"))
            implementation(project(":shared:component:statuslist"))
            implementation(project(":shared:component:inbox"))
            implementation(project(":shared:component:instance"))
            implementation(project(":shared:component:thread"))
            implementation(project(":shared:component:quotes"))
            implementation(project(":shared:component:scheduled"))

            implementation(project(":shared:component:editor"))
            implementation(project(":shared:component:editor:child:attachments"))
            implementation(project(":shared:component:editor:child:details"))
            implementation(project(":shared:component:editor:child:emojis"))
            implementation(project(":shared:component:editor:child:header"))
            implementation(project(":shared:component:editor:child:poll"))
            implementation(project(":shared:component:editor:child:warning"))

            implementation(project(":shared:component:tab:home"))
            implementation(project(":shared:component:tab:explore"))
            implementation(project(":shared:component:search"))
            implementation(project(":shared:component:tab:publications"))
            implementation(project(":shared:component:tab:notifications"))
            implementation(project(":shared:component:tab:profile"))

            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)

            implementation(libs.kotlinx.coroutines.core)

            implementation(libs.ark.decompose.core)
            implementation(libs.ark.decompose.extensions)

            implementation(libs.lib.fileKit.core)
            implementation(libs.lib.fileKit.compose)
            implementation(libs.lib.blurhash)
            implementation(libs.lib.zoomImage)
            implementation(libs.lib.sketch.compose)
            implementation(libs.lib.sketch.compose.extensions)
            implementation(libs.lib.sketch.ktor3)
            implementation(libs.lib.sketch.gif)
        }
        // The JVM publication of mediaplayer-kmp 2.0.9 pins mac-aarch64 even on Windows.
        androidMain.dependencies {
            implementation(libs.lib.mediaPlayer)
        }
        iosMain.dependencies {
            implementation(libs.lib.mediaPlayer)
        }
        val desktopTest by getting
        desktopTest.dependencies {
            implementation(project(":shared:network"))
            implementation(libs.oidc.appsupport)
            implementation(compose.desktop.uiTestJUnit4)
            implementation(libs.ark.mvikotlin.core)
            implementation(libs.ark.mvikotlin.main)
        }
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            val os = providers.systemProperty("os.name").get().lowercase()
            val arch = providers.systemProperty("os.arch").get().lowercase()
            val classifier = when {
                os.startsWith("windows") -> "win"
                os.startsWith("mac") -> "mac"
                else -> "linux"
            } + when (arch) {
                "aarch64", "arm64" -> "-aarch64"
                else -> ""
            }
            for (module in listOf("base", "graphics", "media", "swing")) {
                implementation("org.openjfx:javafx-$module:${libs.versions.javafx.get()}:$classifier") {
                    isTransitive = false
                }
            }
        }
    }
}

composeCompiler {
    reportsDestination = layout.buildDirectory.dir("compose_compiler")

    stabilityConfigurationFiles.addAll(
        project.layout.projectDirectory.file("compose_compiler_config.conf"),
    )
}

dependencies {
    debugImplementation(libs.compose.ui.tooling)
}

android {
    testOptions.unitTests.isIncludeAndroidResources = true
}
