# AGENTS.md

Guidance for AI coding agents working in **MoneyManagerKMP** (**Qash**, `com.lihan.moneymanager`) — a Kotlin Multiplatform (Android + iOS) Compose Multiplatform expense tracker.

## Project Architecture

Multi-module Clean Architecture with `TYPESAFE_PROJECT_ACCESSORS` enabled and `build-logic` convention plugins:

- `:androidApp` — Android application entry point, splash screen, Android-specific wiring.
- `:composeApp` — Shared Compose Multiplatform entry point (`App.kt`), iOS `MainViewController.kt`, and Koin assembly (`app/di/InitKoin.kt`).
- `:core:domain` — Shared domain models, repository interfaces, `TransactionRunner`, and pure Kotlin logic (no Android/Compose dependencies).
- `:core:data` — Room database (`MoneyManagerDatabase`, v2), DAOs, entities, mappers, `RoomTransactionRunner`, AndroidX DataStore Preferences (`KeySettings`), and repository implementations.
- `:core:designsystem` — Theme, Material 3 tokens, shared UI components, and Compose Multiplatform resources (`drawable/`, `font/`, `values/`, `values-ja/`, `values-zh/`).
- `:core:presentation` — Shared presentation utilities (`UiText`, platform helpers, common UI helpers).
- `:feature:<name>:{domain,data,presentation}` — Feature modules: `home`, `chart`, `analytics`.

### Tech Stack
- **UI**: Compose Multiplatform, Material 3, Compose Navigation
- **DI**: Koin (`initKoin` in `:composeApp`)
- **Persistence**: Room + bundled SQLite (`core/data/schemas/`), AndroidX DataStore Preferences (`KeySettings`)
- **Serialization & Time**: `kotlinx.serialization`, `kotlinx-datetime`
- **Other**: FileKit, CSV (`de.halfbit:csv`), Reorderable, ColorPicker Compose, Material 3 WindowSizeClass

### Specifications & References
- **Feature Spec (Notion)**: [MoneyManager 功能規格](https://app.notion.com/p/MoneyManager-42385d1a6c1c807d900bc52449bc16ab?source=copy_link) — consult this Notion page (via Notion MCP if available) for product requirements and feature specifications.
- **Design System**: `design/designsystem/MoneyManager — Design System.html` (and related redesign specs in `design/`).

## Workspace Skills (`.agents/skills/`)

Detailed coding standards and architectural rules live in `.agents/skills/`. Read the relevant `SKILL.md` before making changes in that area rather than guessing conventions:

| Area | Skill |
| --- | --- |
| Module boundaries, Gradle 9 / `build-logic`, CMP setup | `kmp-module-structure` |
| ViewModels, State / Action / Event, Root/Screen split, `UiText` | `kmp-presentation-mvi` |
| Screen-level Compose architecture, stability, side effects, lazy lists | `kmp-compose-architecture` |
| Individual UI components, previews, theme tokens, string resources | `kmp-compose-components` |
| Type-safe navigation routes & feature nav graphs | `kmp-navigation` |
| Repositories, DAOs, Room entities, mappers | `kmp-data-layer` |
| `Result<T, E>` & typed error handling | `kmp-error-handling` |
| Koin modules & `koinViewModel()` wiring | `kmp-di-koin` |
| `commonTest` unit testing, fakes, Turbine | `kmp-unit-testing` |

## Verification Commands

Requires **JDK 21**. After code changes, run unit tests for the affected module(s) (or the full host test suite):

```bash
# Run unit tests for a specific module (fastest)
./gradlew :feature:home:presentation:testAndroidHostTest --console=plain
./gradlew :core:data:testAndroidHostTest --console=plain

# Run all KMP host unit tests across the project
./gradlew testAndroidHostTest --console=plain
```

Additional reference commands (not required on every edit unless relevant):

```bash
# Android debug unit tests + KMP host tests (matches Bitrise CI)
./gradlew testAndroidHostTest testDebugUnitTest --console=plain

# Build Android Debug APK
./gradlew :androidApp:assembleDebug
```

## Project Guardrails & Gotchas

### 1. Room Is the Sole Database
- `MoneyManagerDatabase` (Room v2 with bundled SQLite) is the single source of truth for all persistence.
- When changing Room `@Database` schema, bump the version, provide a proper migration, and keep exported schemas in `core/data/schemas/` in sync.
- Use `TransactionRunner` for multi-step atomic database operations.

### 2. Design System, Themes & Localization
- Reuse tokens, typography, shapes, icons, and components from `:core:designsystem` before creating new UI primitives.
- Consult the design specifications in `design/` (e.g., `design/designsystem/MoneyManager — Design System.html`) when implementing or updating UI screens and components.
- Support both **Light and Dark themes** (avoid hardcoded colors; use theme/design-system tokens).
- Put all user-facing strings in `core/designsystem/src/commonMain/composeResources/` and keep all supported locales (`values/`, `values-ja/`, `values-zh/`) updated together.

### 3. Build & Dependency Discipline
- Declare all dependency versions, libraries, and plugins in `gradle/libs.versions.toml` — never hardcode coordinates or version strings in module `build.gradle.kts` files.
- Configure modules using the project's convention plugins in `build-logic/` (`convention.kmp.library`, `convention.cmp.library`, `convention.cmp.feature`, `convention.cmp.application`, `convention.android.application`, `convention.android.application.compose`, `convention.room`).
- Register new Koin modules in `composeApp/src/commonMain/kotlin/app/di/InitKoin.kt`.
- Keep platform-specific code inside `androidMain` / `iosMain`; never leak Android/iOS APIs into `commonMain` or `:core:domain`.
