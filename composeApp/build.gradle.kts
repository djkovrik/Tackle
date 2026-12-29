import org.gradle.kotlin.dsl.implementation
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("com.google.firebase.crashlytics") version "3.0.8" apply false
    id("com.google.gms.google-services") version "4.4.2" apply false
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.compose.compiler)
}

val hasFirebase = file("google-services.json").isFile
if (hasFirebase) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

val relayOrigin = providers.gradleProperty("tackle.pushRelay").getOrElse("https://2.27.127.117:19443").trimEnd('/')
    .takeIf { it.matches(Regex("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?")) }.orEmpty()

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }

    jvm("desktop")

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        val desktopMain by getting

        // Keep the SDK (and its startup registrar) out of Debug and unconfigured APKs.
        matching { it.name == "androidDebug" || it.name == "androidRelease" }.configureEach {
            if (hasFirebase && name == "androidRelease") {
                kotlin.srcDir("src/crashlytics/kotlin")
                dependencies { implementation("com.google.firebase:firebase-crashlytics:19.4.4") }
            } else {
                kotlin.srcDir("src/noCrashlytics/kotlin")
            }
        }

        commonMain.dependencies {
            implementation(project(":shared:component:root"))
            implementation(project(":shared:compose"))
            implementation(project(":shared:domain"))

            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.lib.sketch.compose)
            implementation(libs.lib.sketch.ktor3)

            implementation(libs.ark.decompose.core)
            implementation(libs.ark.decompose.extensions)
            implementation(libs.ark.mvikotlin.core)
            implementation(libs.ark.essenty)

            implementation(libs.lib.fileKit.compose)
            implementation(libs.oidc.appsupport)
            implementation(libs.ktor.core)
        }
        getByName("androidUnitTest").dependencies {
            implementation(libs.test.kotlin)
            implementation(libs.ktor.client.mock)
            implementation(libs.lib.settings.test)
        }
        androidMain.dependencies {
            implementation(project(":shared:component:auth"))
            implementation(libs.yandex.ads)
            implementation(project(":shared:network"))
            implementation(project(":shared:settings"))
            implementation(libs.lib.settings.core)
            implementation(libs.lib.okio)
            implementation(libs.kotlinx.serialization.json)
            implementation("com.google.firebase:firebase-messaging:24.1.2")
            implementation("com.google.firebase:firebase-installations:18.0.0")
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.ktor.client.android)
        }
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.ktor.client.desktop)
        }
        getByName("desktopTest").dependencies {
            implementation(libs.test.kotlin)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.ios)
        }
    }
}

android {
    if (hasFirebase) {
        buildTypes.configureEach {
            val isRelease = name == "release"
            extensions.configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> {
                mappingFileUploadEnabled = isRelease
                nativeSymbolUploadEnabled = false
            }
        }
    }
    buildFeatures { buildConfig = true }
    namespace = "com.sedsoftware.tackle"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")
    sourceSets["main"].resources.srcDirs("src/commonMain/resources")

    defaultConfig {
        applicationId = "com.sedsoftware.tackle"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        buildConfigField("String", "PUSH_RELAY", "\"$relayOrigin\"")
        versionCode = providers.gradleProperty("tackle.versionCode").map { it.toInt() }.getOrElse(1)
        versionName = providers.gradleProperty("tackle.versionName").getOrElse("1.0")

        addManifestPlaceholders(
            mapOf("oidcRedirectScheme" to "tackle")
        )
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        getByName("debug") {
            buildConfigField("String", "APP_OPEN_ID", "\"demo-appopenad-yandex\"")
            val enabled = providers.gradleProperty("tackle.publishHaptics").orNull == "true"
            buildConfigField("boolean", "PUBLISH_HAPTICS", enabled.toString())
        }
        getByName("release") {
            val placement = providers.gradleProperty("tackle.appOpenId").getOrElse("R-M-20765602-1")
            require(placement.isEmpty() || placement.matches(Regex("R-M-[0-9]+-[0-9]+")))
            buildConfigField("String", "APP_OPEN_ID", "\"$placement\"")
            buildConfigField("boolean", "PUBLISH_HAPTICS", "false")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            ndk.debugSymbolLevel = "FULL"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

compose.desktop {
    application {
        mainClass = "MainKt"

        nativeDistributions {
            modules("java.sql", "jdk.accessibility", "jdk.httpserver", "jdk.unsupported", "jdk.unsupported.desktop")
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "com.sedsoftware.tackle"
            packageVersion = "1.0.0"

            windows { iconFile.set(project.file("icons/tackle.ico")) }
            macOS { iconFile.set(project.file("icons/tackle.icns")) }
            linux { iconFile.set(project.file("src/desktopMain/resources/tackle.png")) }
        }
    }
}
