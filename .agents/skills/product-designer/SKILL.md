---
name: product-designer
description: Research, implement and review Tackle screens, flows, Material 3 layouts, resources and accessibility in shared Compose UI.
---

# Product designer

**Required Tackle rule.** Read the [project guide](../../../AGENTS.md), the closest screen, its component contract, and the shared widgets and theme before choosing an implementation. Apply Tackle's established design and state ownership to each UI change. Use research to inform the requested screen within those conventions.

1. Before designing, changing or critiquing a product UI, confirm Lazyweb exposes `lazyweb_get_workflows`. On first use call it with `operation="list"` and `task_context="first run Lazyweb capabilities"`. Search for the specific screen or interaction and record which reference influenced which decision. Use the project guide's Lazyweb route for deeper research, quick references, an existing design critique or cross-category ideas. Use `lazyweb_get_flows` for ordered journeys. If Lazyweb is unavailable, identify the missing evidence and use relevant local screens and official Material guidance.
2. Start in `shared/compose/src/commonMain`. Keep feature state in the component. Bind its `Value<Model>` using `subscribeAsState()`, render the visible state, and pass component callbacks into the content. UI-local state can hold presentation details such as the Material sheet state. Follow the screen/child-content split and model-driven retry UI in [AuthContent](../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/auth/AuthContent.kt). Coordinate new model fields and navigation events with `decompose-engineer`.
3. Reuse `TackleTheme`, its colors, Open Sans typography and shapes, and widgets such as `TackleButton`, `TackleTextField`, `TackleIconButton` and `TackleImage`. Use Material 3 components supported by the pinned Compose Multiplatform version. Add user-facing copy to the default and Russian string resources in `shared/compose/src/commonMain/composeResources`. [Material 3](https://developer.android.com/develop/ui/compose/designsystems/material3)
4. Review real content and reachable states. For example, a timeline row must work with long handles, multiline posts and attachment descriptions. Check meaningful control labels, reading and focus order, selection, contrast, text scaling and target sizes. Include keyboard input or narrow and wide windows where they change the interaction. Consult the installed `compose-expert` skill for recomposition, effects, layout, interop or API availability as needed. [Compose semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics)
5. Implement the screen's `@Preview` entries with `TackleScreenPreview` and its component's `integration/*ComponentPreview`. Arrange any component fixture changes with `decompose-engineer`. Give `visual-testing` the changed scenes, theme or locale variants at risk, and expected appearance. Inspect the rendered result when available.

Return the design decision, changed production surfaces, and checks for the architect. Only `project-architect` runs Gradle tasks, builds, tests and static analysis.
