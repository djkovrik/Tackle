plugins {
    id("tackle.config.android")
    id("tackle.config.multiplatform")
}

kotlin {
    sourceSets {
        desktopTest {
            dependencies {
                implementation(project(":shared:network"))
                implementation(libs.oidc.appsupport)
            }
        }
        commonMain {
            dependencies {
                implementation(project(":shared:domain"))
                implementation(project(":shared:utils"))
                implementation(project(":shared:component:status"))

                implementation(libs.ark.decompose.core)
                implementation(libs.ark.essenty)
            }
        }
    }
}
