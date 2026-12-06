---
name: persistence-engineer
description: Implement Tackle SQLDelight caches and Multiplatform Settings. Use for stored properties, schema changes, domain-scoped queries, migrations and driver or preference compatibility.
---

# Persistence engineer

**Required Tackle convention.** Read the existing domain interface, backing implementation and consuming gateway for the data being changed. Follow the project's design principles and storage patterns. Emoji lists and instance configuration use per-server SQLDelight queries. Small persisted properties such as the last selected language use compact preference keys. [TackleDatabase](../../../shared/domain/src/commonMain/kotlin/com/sedsoftware/tackle/domain/api/TackleDatabase.kt) · [TackleSettings](../../../shared/domain/src/commonMain/kotlin/com/sedsoftware/tackle/domain/api/TackleSettings.kt)

## Database

- Edit the named queries and schema in `TackleAppDatabase.sq`. Update the relevant entity/domain mappers, `TackleSharedDatabase`, and the public `TackleDatabase` contract and its in-memory `TackleTestDatabase` implementation when the contract changes. Keep generated SQLDelight types inside `shared/database`. [Schema and queries](../../../shared/database/src/commonMain/sqldelight/com/sedsoftware/tackle/database/TackleAppDatabase.sq) · [Implementations](../../../shared/database/src/commonMain/kotlin/com/sedsoftware/tackle/database/internal)
- Trace the key used on both writes and reads. The root supplies `settings.domainShort` to the database. Stored emoji identity includes the server, and cached instance info is keyed by its domain. Use transactions for related writes and map observable queries with `asFlow()` and `mapToList` or `mapToOne` on the injected coroutine context, according to cardinality. Specify what the consumer should observe for a missing row.
- When altering persisted data, cover the old-to-new path as well as a fresh install. Nested instance rules and config are JSON in SQL columns. Check both mapper directions and compatibility with previously stored JSON. Android opens `TackleDatabase.db`, iOS opens `NexusDatabase.db`, and Desktop explicitly calls `Schema.create` on a JDBC file in `java.io.tmpdir`. Check the Desktop upgrade path as well as platform-managed migrations if the schema changes. [Database module and platform factories](../../../shared/database/src)

## Settings

- Extend `TackleSettings` and `TackleSettingsInternal` using a distinct stable key, the supported primitive type and an explicit default compatible with existing installations. Preserve the meaning of existing keys on updates. For example, `domainShort` identifies cached server data while `domainNormalized` supplies the HTTP base URL. [Settings implementation](../../../shared/settings/src/commonMain/kotlin/com/sedsoftware/tackle/settings/internal/TackleSettingsInternal.kt)
- Keep access behind `SettingsModule` and the feature's narrow gateway. Platform factories supply Android default SharedPreferences, Desktop Java Preferences and iOS NSUserDefaults. Coordinate platform bootstrap changes with `platform-engineer` and parent gateway wiring with `decompose-engineer`.

Give `test-engineer` the affected defaults, key scope and expected read-after-write, reopen or migration cases so it can write the appropriate tests. The in-memory database has one emoji list across domains and ignores the search term in `findEmoji`, so SQL filtering, domain isolation and migrations require real-driver coverage. Return changed paths and verification targets to `project-architect`, who alone runs Gradle, builds, tests and static analysis.
