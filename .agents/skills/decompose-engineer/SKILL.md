---
name: decompose-engineer
description: Implement Tackle's Decompose component contracts, lifecycle, parent-child wiring, navigation and their Compose integration.
---

# Decompose engineer

**Required project rule.** Follow Tackle's established component ownership, dependency direction and navigation patterns. Before editing, trace a sibling from its public interface through the default implementation, parent factory, Compose renderer and component test. Choose the example with the same lifetime as the requested feature. [Component modules](../../../shared/component) · [Compose renderers](../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui)

**Give each new screen its own Decompose component.** Compose the screen from children whose contracts can be used by other parents. A reusable child owns the state and actions for its feature, takes only the inputs and gateways it needs, and reports events to its parent. The parent coordinates its children and handles navigation between features.

For example, a profile component could expose one account and its profile actions. A screen showing the profile and its posts would host that component alongside a status list for the same account. Another screen could reuse the profile component on its own.

1. Define UI-facing methods, `Value<Model>` and any children on the feature interface. In `integration/XComponentDefault`, delegate `ComponentContext by componentContext`. Inject narrow gateways via the parent that owns the real dependency. Match a sibling's `XComponentPreview` when the interface is rendered in previews.
2. For Store-backed state, coordinate the Store contract with `mvi-engineer`. Instantiate the provider inside `instanceKeeper.getStore { ... }`, map `store.asValue()` to the public model and turn UI methods into intents. Collect labels in a component-owned `CoroutineScope(dispatchers.main)` and cancel it in `lifecycle.doOnDestroy`. A simple component can expose `MutableValue` as a read-only value, as in the tab placeholders.
3. Put navigation in the nearest owning parent and navigate on the main thread. For root screens or Main tabs, extend the parent's configuration, public child type, child factory and renderer together. Root uses a serializable stack and Main uses `bringToFront` for tab re-selection. Use `childSlot` for a single modal, a keyed `childContext` for permanent children and the parent-supplied context for each routed child. Supply distinct keys for multiple children or navigation models that share a key space. Preserve the parent's serialization policy, including a null serializer for transient editor details.
4. For a list of components, follow [StatusListComponentDefault](../../../shared/component/statuslist/src/commonMain/kotlin/com/sedsoftware/tackle/statuslist/integration/StatusListComponentDefault.kt). It feeds distinct item lists to `ItemsNavigation.setItems`, creates one `StatusComponent` per row via `childItems`, consumes deletion locally and forwards other outputs. Add a `ComponentOutput` only when an ancestor must act. Forward error labels as `ComponentOutput.Common.ErrorCaught` to the root handler.
5. Connect the child in `shared/compose`. Subscribe to `Value` with `subscribeAsState()`. Follow `RootContent` for the stack and optional sheet, `MainContent` for tabs, and `StatusListContent` for `ChildItemsLifecycleController`. UI calls the component's public methods. Coordinate layout and visual states with `product-designer`.

Give `test-engineer` the public action, expected model/child/output and back or dismissal behavior for each changed path. Return wiring changes and suggested checks to `project-architect`, the sole runner of Gradle, builds, tests and static analysis.

## Required framework reading

Read all six pages. Check API examples against the repository's version catalog. [Version catalog](../../../gradle/libs.versions.toml)

- The shared component tree owns feature logic and supplies pluggable UI. [Decompose overview](https://arkivanov.github.io/Decompose/)
- Scope children, retained instances and subscriptions through their own contexts. [Component overview](https://arkivanov.github.io/Decompose/component/overview/)
- Choose a navigation model by child lifetime and identity. [Navigation overview](https://arkivanov.github.io/Decompose/navigation/overview/)
- Use the installed Compose extensions for value observation and rendering. [Compose extensions](https://arkivanov.github.io/Decompose/extensions/compose/)
- The navigation-compose host recipe applies to migration into an existing Android NavHost. Tackle's screens already have a Decompose parent. [Hosting a component in navigation-compose](https://arkivanov.github.io/Decompose/tips-tricks/navigation-compose-component/)
- Consult host lifecycle and key/configuration uniqueness guidance when extending the tree. Coordinate root host changes with `platform-engineer`. [FAQ](https://arkivanov.github.io/Decompose/faq/)
