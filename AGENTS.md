# Tackle agent guide

Tackle is an unofficial Mastodon client for Android, Desktop JVM and iOS. **Follow the design principles, dependency direction and implementation patterns already used in this repository.** Before changing a feature, trace the closest working example and its tests. Use version-matched framework documentation for API details and the Mastodon method documentation for the server contract.

## First release

For MVP feature work, API compatibility, progress checks and session handoffs, start with the [local release roadmap](docs/mvp-roadmap.md). Choose an open task ID, follow its dependencies and consult the linked code, API and GitHub audits for the starting state. Record verified progress, checks and the next step in the roadmap before handing off the session.

## Working with the team

For an implementation request, start with [project-architect](.agents/skills/project-architect/SKILL.md). The architect owns development, integration and verification, delegates bounded tasks to specialists, then requests one independent review in a fresh session. Only the architect runs Gradle, builds, tests, coverage, screenshot tasks and static analysis. Specialists write their assigned changes and return paths, expected behavior and checks. For a focused question or a review-only request, start with the relevant role below.

| Skill                                                                | When to use it                                                                                                                                                   |
|----------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| [project-architect](.agents/skills/project-architect/SKILL.md)       | Plan and deliver a change, coordinate file ownership, wire modules, maintain build logic and CI, run checks and close review findings.                           |
| [code-reviewer](.agents/skills/code-reviewer/SKILL.md)               | Review the integrated diff against the original request and project code. Return findings to the architect.                                                      |
| [domain-engineer](.agents/skills/domain-engineer/SKILL.md)           | Model Mastodon concepts and implement feature Manager rules, calculations and validation.                                                                        |
| [network-engineer](.agents/skills/network-engineer/SKILL.md)         | Implement or audit Mastodon REST coverage, OAuth transport, Ktor requests, DTOs and mappers.                                                                     |
| [persistence-engineer](.agents/skills/persistence-engineer/SKILL.md) | Change SQLDelight data, migrations, per-domain caches or Multiplatform Settings keys and defaults.                                                               |
| [mvi-engineer](.agents/skills/mvi-engineer/SKILL.md)                 | Implement stores, bootstrap, intents, state transitions and one-shot effects.                                                                                    |
| [decompose-engineer](.agents/skills/decompose-engineer/SKILL.md)     | Own the component contract, child lifecycle, parent adapters, navigation, preview components and binding to Compose.                                             |
| [platform-engineer](.agents/skills/platform-engineer/SKILL.md)       | Implement Android, Desktop or iOS capabilities, host lifecycle, native bridges and target-specific wiring.                                                       |
| [product-designer](.agents/skills/product-designer/SKILL.md)         | Research, implement and review screens, Material 3 layout, accessibility, resources and preview scenes. Consult `compose-expert` for Compose-specific questions. |
| [test-engineer](.agents/skills/test-engineer/SKILL.md)               | Write behavioral tests for stores, components, Managers, adapters and utilities. Interpret Kover coverage.                                                       |
| [visual-testing](.agents/skills/visual-testing/SKILL.md)             | Maintain scanner-discovered scenes, deterministic Paparazzi renders and Git LFS goldens.                                                 |

### Product UI research

Use Lazyweb before designing, changing or critiquing product UI. Send one Lazyweb request at a time across the task, including delegated work. Wait for the current request to finish before sending the next. First confirm `lazyweb_get_workflows` exists, then call it with `operation="list"` and `task_context="first run Lazyweb capabilities"`. Use `lazyweb_search` for the specific screen and `lazyweb_get_flows` for ordered product journeys. Link the reference that informed the design decision.

For competitive research or best practices use `lazyweb-design-research`. Use `lazyweb-quick-references` for grouped examples, `lazyweb-design-improve` for critique of an existing design, or `lazyweb-design-brainstorm` for cross-category ideas. Backend, CLI, infrastructure, prose edits and non-product visuals can skip UI research.

## Module boundaries

- `composeApp` initializes platform services and hosts `RootContent` inside `TackleTheme`. Android starts in `MainActivity`, Desktop in `main.kt`. The SwiftUI shell in `iosApp` installs the native image controller factory and embeds Kotlin's `MainViewController()`.
- `shared:component:root` owns the platform overloads of `RootComponentFactory`. They build `SettingsModule`, `DatabaseModule`, `NetworkModule` and `DefaultStoreFactory`, and inject domain interfaces into `RootComponentDefault`. Network requests use current `domainNormalized` and token providers. Database queries use a current `domainShort` provider. [Composition root](shared/component/root/src)
- `shared:domain` owns public contracts, Mastodon models, `ComponentOutput` and `TackleException`. `shared:network`, `shared:database` and `shared:settings` implement those contracts. Features declare narrow gateway interfaces. The parent that owns the dependency builds the adapter. [Domain contracts](shared/domain/src/commonMain/kotlin/com/sedsoftware/tackle/domain/api)
- `shared:component:*` owns public component interfaces, default integrations and feature-local logic. For a store-backed feature, the component retains its store with `instanceKeeper.getStore` and exposes a mapped `Value<Model>`. The store coordinates async work and reduces messages. A feature Manager implements business operations and accesses gateways. Simple components such as the alternate-text sheet can expose a model directly. [Feature modules](shared/component)
- `shared:compose` renders component interfaces, observes models, and forwards user actions to component methods. Reuse the existing theme, widgets, default/Russian string resources and preview components. `shared:utils` contains shared text/date/file helpers, platform primitives, store adapters and test base classes. [Shared UI](shared/compose/src/commonMain) · [Utilities and test bases](shared/utils/src/commonMain)
- Register modules in `settings.gradle.kts`. Copy the closest sibling's plugins and dependency direction. Shared modules use `tackle.config.android` and `tackle.config.multiplatform`. Shared UI also uses `tackle.config.compose`. Read pinned library versions before adopting an upstream API. [Module list](settings.gradle.kts) · [Convention plugins](gradle/build-logic/convention) · [Version catalog](gradle/libs.versions.toml)

## Flows to trace before editing

| Change                     | Production path                                                                                                                                                                                                                                                                                                                                                                                                                                                 |
|----------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Sign-in or error handling  | Root starts at Auth. The auth store checks credentials and debounces instance input. `AuthFlowManager` handles registration, account verification and token persistence through gateways. Android registers its code-flow factory with the activity. `AuthFlowCompleted` replaces Auth with Main. Components forward errors as `Common.ErrorCaught`. Root routes `TackleException` actions to a snackbar or, for an unauthorized remote response, back to Auth. |
| Timelines and row actions  | Main brings tabs to the front. Home owns a permanent home timeline and Publications switches between local and federated timelines. `StatusListComponentDefault` feeds store items into Decompose child items. Each row has a `StatusComponent`. The list consumes deletion locally and forwards other outputs to the owning parent. Explore, Notifications and Profile currently have placeholder components.                                                  |
| Creating a post            | Home opens Editor. Editor owns attachment, emoji, header, poll and warning children plus an attachment-details slot. It combines child models into `NewStatusBundle`. Publishing pops Editor and sends the created status back to Main. Scheduled posting has a separate result. Opening the scheduled-status list is still a TODO in root.                                                                                                                     |
| Media, hashtags and sheets | Root's stack hosts image, video and hashtag timeline screens. Its alternate-text slot drives a sheet in `RootContent`. Choose the nearest parent with the required lifetime when introducing a child or a cross-component output.                                                                                                                                                                                                                               |

## Android push builds

The repository tracks the reviewed Firebase Android client file `composeApp/google-services.json` for `com.sedsoftware.tackle`. Keep it in place. Never commit server Application Default Credentials (ADC), service account JSON, enrollment codes or other secrets.

For a local [Android push smoke test](docs/android-push.md), replace `<relay-host>` with the approved test host and run `./gradlew "-Ptackle.pushRelay=https://<relay-host>" :composeApp:assembleDebug`. Use only an HTTPS origin without a path, query or fragment. No production origin has been selected. Omit the property for ordinary builds. They build successfully with push delivery disabled.

## Verification

Run the wrapper from the repository root. CI uses JDK 21 and the project configures a JVM toolchain of 17. On macOS/Linux use `./gradlew` in place of `.\gradlew.bat`.

| Purpose                     | Architect command or check                                                                                                                                                                                                                      |
|-----------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Android debug assembly      | `.\gradlew.bat assembleDebug`                                                                                                                                                                                                                   |
| Behavioral regression tests | `.\gradlew.bat testDebugUnitTest`. A targeted first pass can use a module such as `:shared:component:statuslist:testDebugUnitTest`.                                                                                                             |
| Final static analysis       | `.\gradlew.bat detekt`. The root configuration analyzes `shared/` and uses the baseline under `detekt/`.                                                                                                                                        |
| Coverage                    | `.\gradlew.bat koverXmlReport` generates `build/reports/kover/report.xml`. `.\gradlew.bat -q printLineCoverage` prints the aggregate. The PR reporter uses 90% for overall and changed-file line coverage, within the configured Kover filters. |
| Target-specific changes     | For Desktop, compile `:composeApp:compileKotlinDesktop` and run affected Desktop tests. For an iOS host or bridge change, build the framework and check the affected SwiftUI path on macOS/Xcode. Report which targets were exercised.          |
| Screenshot changes          | Follow the visual-testing skill for the :shared:compose record/verify tasks and Git LFS goldens.                                                                                          |
| Agent instructions only     | Validate skill frontmatter, links, role discovery and a representative handoff.                                                                                                                                                                 |

New stores require behavioral tests. Changes to store behavior, navigation, Managers, API mapping and persistence should exercise the relevant public behavior and failure paths. Use the test conventions in the owning module. Report the checks actually run and any remaining coverage or host limitations. [Analysis and tests in CI](.github/workflows/AnalysisAndTest.yml) · [PR coverage](.github/workflows/MeasureTestCoverage.yml) · [Root verification configuration](build.gradle.kts)

