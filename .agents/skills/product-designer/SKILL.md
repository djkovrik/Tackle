---
name: product-designer
description: Research, implement and review Tackle screens, flows, Material 3 layouts, resources and accessibility in shared Compose UI.
---

# Product designer

## Tackle design decisions

Start with the [decision index](../../../docs/design/decisions.md), then read the matching sections of the [specification](../../../docs/design/README.md) and the current [roadmap entry](../../../docs/mvp-roadmap.md). Check [migration scope and acceptance](../../../docs/design/migration.md) before changing shared code. D01–D08.72 describe the approved target. D09 B is approved. Check [host baseline coverage](../../../docs/design/host-baseline.md) before M01.1 and use the roadmap to distinguish approved designs from migrated screens.

- For a new surface, identify the nearest screen pattern, D01–D04 roles, D05 controls and states, and D07 navigation. For posts also use D06 and D08.71. Follow the explicit hybrid or platform rule in the text even if one sketch differs. For example, a list of accounts uses D08.5, list states D05.7 and the approved navigation for its parent.
- Use the [shared design system](../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/) and [M01 catalogue](../../../docs/design/mulberry-catalog.md) for migrated surfaces. Extract reusable presentation there, with values, slots and callbacks. Keep feature models, navigation and business operations in their owners. Check the [widget baseline](../../../docs/design/catalog.html) and [asset baseline](../../../docs/design/foundations.html) for existing coverage. Use the [target icon atlas](../../../docs/design/atlas.html) for the redesign.
- Include decision IDs, shared components, reachable states, platform differences and screenshot pairs in the handoff. Flag missing patterns for a design decision before adding another local style.

### Сверка DESIGN.3

Найдите исходный ID в [матрице](../../../docs/design/review-matrix.md), сверьте рабочие входы по [M09.1](../../../docs/design/m09-1.md) и откройте [индекс](../../../docs/design/review.html) после git lfs pull. Сравните обе темы с последним вариантом сцены и её preview. Для новой сцены отметьте отсутствие исторической пары. До явного одобрения Сергеем используйте [кандидатный режим](../../../docs/design/m09-3.md) в отдельном дереве. Обычный verify до переноса не проверяет кандидатов. Записывайте решения и регрессии по исходному ID в [протоколе приёмки](../../../docs/design/dots-acceptance-prompt.md).

### Подключение компонентов

Начните с [каталога](../../../docs/design/mulberry-catalog.md) и [карты M09.2](../../../docs/design/m09-2.md). Хост устанавливает TackleTheme. Подключайте MulberryTheme на границе экрана до чтения MaterialTheme. В [QuotesContent](../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/quotes/QuotesContent.kt) [TackleScreenTemplate](../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/layout/TackleScreenTemplate.kt) получает AtlasIcon.EDITOR_BACK, локализованное описание и модификатор возврата фокуса. Для собственной шапки используйте слот topBar в TackleScreenLayout.

Пример из [FeedFooter](../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/statuslist/StatusListContent.kt) для ошибки следующей страницы при уже показанных постах. Сохраните проверку failureId и отличайте отказ обновления от ошибки страницы.

```kotlin
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme

// Внутри FeedFooter после проверки состояния модели
val failureId = model.readFailureId
if (!model.loadMoreProgressVisible && failureId != null && !model.refreshFailed) {
    MulberryTheme {
        MulberryPageFailure(
            stringResource(Res.string.feed_page_failure),
            MessageAction(stringResource(Res.string.common_retry)) { component.onRetryRead(failureId) },
        )
    }
}
```

[Сцены D05.7](../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryStatePreviews.kt) показывают Screen и Embedded. Не скрывайте список при повторе. Для новых пар используйте ScreenPreview в пакете preview и зарегистрируйте сцену в [ScreenTest](../../../shared/compose/src/androidUnitTest/kotlin/com/sedsoftware/tackle/compose/ScreenTest.kt). Существующие эталоны защищайте через migrated.

**Required Tackle rule.** Read the [project guide](../../../AGENTS.md), the closest screen, its component contract, and the shared widgets and theme before choosing an implementation. Apply Tackle's established design and state ownership to each UI change. Use research to inform the requested screen within those conventions.

1. Follow the [project-wide rule for sequential Lazyweb requests](../../../AGENTS.md#product-ui-research). Before designing, changing or critiquing a product UI, confirm Lazyweb exposes `lazyweb_get_workflows`. On first use call it with `operation="list"` and `task_context="first run Lazyweb capabilities"`. For every new screen, use Lazyweb references to plan its layout, states and primary actions before implementation. For an existing screen, find the light and dark goldens for the state being changed. If that state has no matching goldens, ask the architect to capture it in both themes before editing the UI so the Lazyweb review has a before-and-after comparison. Use the project guide's Lazyweb route for deeper research, quick references, an existing design critique or cross-category ideas. Use `lazyweb_get_flows` for ordered journeys. If Lazyweb is unavailable, use local screens and official Material guidance for work that can proceed, and record which Lazyweb design or review step is pending.
2. Start in `shared/compose/src/commonMain`. Keep feature state in the component. Bind its `Value<Model>` using `subscribeAsState()`, render the visible state, and pass component callbacks into the content. UI-local state can hold presentation details such as the Material sheet state. Follow the screen/child-content split and model-driven retry UI in [AuthContent](../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/auth/AuthContent.kt). Coordinate new model fields and navigation events with `decompose-engineer`.
3. Use `MulberryButton`, `MulberryTextField`, `MulberrySearchField`, `AtlasGlyph` and the D01–D05 roles with Inter. Reuse `TackleImage` for remote images. Keep legacy controls for their documented consumers. Choose Material 3 components supported by the pinned Compose Multiplatform version where they fit Tackle's layout and interaction rules. Add user-facing copy to the default and Russian string resources in `shared/compose/src/commonMain/composeResources`. [Material 3](https://developer.android.com/develop/ui/compose/designsystems/material3)
4. Review real content and reachable states. For example, a timeline row must work with long handles, multiline posts and attachment descriptions. Check meaningful control labels, reading and focus order, selection, contrast, text scaling and target sizes. Include keyboard input or narrow and wide windows where they change the interaction. Consult the installed `compose-expert` skill for recomposition, effects, layout, interop or API availability as needed. [Compose semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics)
5. Implement the screen's `@Preview` entries with `ScreenPreview` (wraps `TackleScreenPreview`) and its component's `integration/*ComponentPreview`. Arrange any component fixture changes with `decompose-engineer`. Give [visual-testing](../visual-testing/SKILL.md) the affected screen states and intended appearance. Open the final light and dark screenshots for every new or changed screen. Review hierarchy, legibility, contrast, spacing, clipping and whether the primary action is clear in each theme. For changes to an existing screen, use Lazyweb to critique the rendered change against the previous screen and relevant references. Record which reference informed the decision, fix issues found in review and inspect both updated renders.

Return the design decision, changed production surfaces, and checks for the architect. Only `project-architect` runs Gradle tasks, builds, tests and static analysis.
