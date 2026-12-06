---
name: visual-testing
description: Implement deterministic Android-hosted Paparazzi tests for Tackle Compose UI, prepare baseline changes and investigate screenshot differences.
---

# Visual testing

**Required Tackle rule.** Read the [project guide](../../../AGENTS.md) and the affected production composable and preview. Build on the existing `TackleScreenPreview`, production resources and component-module `integration/*ComponentPreview` fixtures. Apply Tackle's component/UI boundary throughout screenshot tests.

## Choose a render

- Start with a state a user can reach. [AuthContent](../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/auth/AuthContent.kt) pairs light and dark previews with `AuthComponentPreview` for idle, server-loaded and retry states. Use the same production content and fixture from a test, including when its annotated wrapper is private. Coordinate edits to visible layout and preview scenes with `product-designer`.
- Give cases stable screen/state names. Select the themes, EN/RU text, font scale and window width that expose different visual outcomes. Fix time-sensitive labels, animation frames and image inputs in the fixture. Existing `StatusPreviewStubs` contains remote URLs. Supply deterministic local image data or an intentional local placeholder for the state being tested.
- Inspect the actual Android host boundary. `TackleScreenPreview` calls `TackleTheme`, whose Android `SystemAppearance` currently casts the view's context to `Activity`. Exercise the first snapshot under Paparazzi and, if necessary, isolate the system-bar side effect for a host without an activity while retaining production colors, fonts and resources. Paparazzi renders Android layouts on the JVM. Send Desktop windowing, UIKit views, native pickers and physical-device behavior to `platform-engineer`.

## Add or use Paparazzi

Tackle's current baseline has Compose previews. Paparazzi is planned. Check the version catalog, module plugins and existing snapshot directories before making changes.

1. When screenshot setup is in scope, start with the Android unit-test target of `:shared:compose`, which owns the screens and resources. Coordinate Gradle wiring with the architect. Choose a Paparazzi plugin compatible with the repository's Kotlin, AGP and Compose versions. Keep its JUnit rule and `paparazzi.snapshot { ... }` test in the Android host test source set. Start with one named case that renders a real localized string or font before adding more states. [Paparazzi setup and Compose snapshots](https://cashapp.github.io/paparazzi/)
2. Only `project-architect` runs Gradle tasks, builds, tests and static analysis, including recording and verifying goldens. After wiring, give the architect the module's actual tasks and requested cases. The standard debug tasks are `recordPaparazziDebug` to create or update baselines and `verifyPaparazziDebug` to compare against them. For a new case request a first record, inspect the resulting image, then request verification. For an existing case verify first. [Paparazzi tasks](https://cashapp.github.io/paparazzi/#tasks)
3. For a mismatch compare expected, actual and diff with the intended change. Inspect fonts, cropping, wrapping, icon tint, and unrelated changed regions. Send a layout regression to `product-designer` or fix a nondeterministic fixture here. Record an intentional change only after accounting for the difference. Return the case names, baseline paths, verification result supplied by the architect and any uncovered states. In CI use verification and retain the diff and report when a comparison fails.
