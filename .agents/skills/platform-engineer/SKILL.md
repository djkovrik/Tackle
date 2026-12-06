---
name: platform-engineer
description: Implement Tackle's Android, Desktop JVM and iOS hosts, native capabilities, platform adapters and KMP source-set wiring.
---

# Platform engineer

**Required Tackle rule.** Read the [project guide](../../../AGENTS.md) and trace the closest capability from its shared caller through the root factory to the platform implementation. Follow that dependency direction, lifecycle and injection pattern. Check platform documentation against the versions and targets declared in [composeApp](../../../composeApp/build.gradle.kts) and the [shared conventions](../../../gradle/build-logic/convention/src/main/kotlin/com/sedsoftware/tackle/convention/ConfigureMultiplatformPlugin.kt).

## Place the change

- For OS services used by a feature, follow `TacklePlatformTools` (opening URLs, sharing, locales). Platform-specific `PlatformToolsFactory` functions live in `composeApp/src/{androidMain,desktopMain,iosMain}`. Root adapts the interface to a narrow component gateway. Trace differences in the user-visible contract, e.g. sharing presents a system UI on mobile and copies text to the clipboard on Desktop.
- For a small platform primitive with the same signature on each target, follow `generateUUID` in `shared/utils` or `SystemAppearance` in `shared/compose` across common and target source sets. Keep Android, AWT and UIKit types in the owning target. Share iOS implementations through `iosMain` for `iosArm64`, `iosSimulatorArm64` and `iosX64`. [KMP source sets](https://kotlinlang.org/docs/multiplatform/multiplatform-discover-project.html)
- Follow the platform overloads of `RootComponentFactory` in `shared/component/root` for platform initialization. Coordinate storage-driver or preference-backend contracts with `persistence-engineer`, and the OIDC transport contract with `network-engineer`.

## Check the affected host

| Host | Integration to preserve |
| --- | --- |
| Android | `MainActivity.onCreate` initializes FileKit, passes the activity's Decompose context and an application context to the root factory, then registers the OIDC factory with the activity. Inspect the manifest, resources and redirect scheme for permissions or OAuth callbacks. |
| Desktop JVM | `composeApp/src/desktopMain/kotlin/main.kt` creates the root on the UI thread with a `LifecycleRegistry`, uses JVM browser auth and supplies window-bound FileKit dialog settings. Check focus, close or callback behavior for affected integrations. |
| iOS | `iOSApp.swift` installs the native image controller factory. `ContentView.swift` embeds `MainViewController()` from the static `ComposeApp` framework. Check Kotlin/Swift signatures, the affected plist settings and UIKit presentation on the appropriate host. |

Give `project-architect` the affected targets, required hardware or OS, and a concrete scenario (such as returning to the app after OAuth). Identify the corresponding Android build, Desktop compilation and/or macOS/Xcode framework and simulator checks. Report which target still needs a run when the host is unavailable. Only `project-architect` runs Gradle tasks, builds, tests and static analysis. Send behavioral cases to `test-engineer`.
