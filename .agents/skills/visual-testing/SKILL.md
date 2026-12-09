---
name: visual-testing
description: Add deterministic Compose preview scenes to Tackle's Paparazzi suite, update Git LFS goldens and investigate screenshot differences.
---

# Visual testing

Trace the production route and its sheet or child components. Add a private, parameterless `@Composable` function named `Preview<ScreenState>` with the JetBrains `@Preview` annotation in [the screenshot preview package](../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview). ComposablePreviewScanner discovers these scenes and the Android test renders each in light and dark mode. Keep the function name stable across layout changes so the PR report can pair the images.

Render the production composable using the component module's `integration/*ComponentPreview` fixture. Fix visible dates, text, image inputs and animation state. Use the same scene for both themes and let it pick up the host's night mode. Native playback and system-owned picker surfaces need their own host checks.

The architect runs the following tasks from the repository root with Git LFS installed. Use Windows to match the CI renderer.

1. Run `./gradlew :shared:compose:verifyPaparazziDebug` to compare existing scenes. Inspect failures under `shared/compose/build/paparazzi/failures`.
2. For new scenes or intentional changes, run `./gradlew :shared:compose:recordPaparazziDebug`. Inspect the PNGs under `shared/compose/src/test/snapshots/images` and remove obsolete goldens when retiring a scene.
3. Verify again and include the intended PNG changes in the pull request. The report compares committed golden images for the PR. Use the Paparazzi failure artifacts to investigate unexpected rendering changes.
