# RetailPOS V3 Agent & Contributor Guide

## Build & Push Policy

- Follow [.agents/rules/local-gradle-build.md](.agents/rules/local-gradle-build.md) (keep that file untouched).
- Always run the full local verification suite via the committed Gradle `8.13` wrapper before pushing to GitHub:

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:compileDebugAndroidTestKotlin
```

- Never push to GitHub unless the local build, unit tests, lint, and `androidTest` compilation succeed without errors.

## Architecture Rules

- **Pure-Kotlin `domain/`:** Zero `android.*`, `androidx.*`, or Compose imports are allowed in `app/src/main/java/com/retailpos/app/domain/`. This is enforced by `DomainPoliciesTest`.
- **UI/Data Boundary:** Composables in `ui/` must never call Room DAOs or `RetailPosDatabase` directly. All state reads and mutations go through `RetailStoreContract`.
- **Mock vs. Production Isolation:** Keep `MockRetailStore` (`ui/MockRetailStore.kt`, used in unit tests and UI previews) strictly isolated from `RoomRetailStore` / `PersistentRoom`.
- **No Fake Live Integrations:** Never simulate or stub a live network payment, OTP, WhatsApp delivery, or cloud sync as a completed real operation.
- **Scope Discipline:** Do not reintroduce removed V2 or post-V3 features (GST/tax/HSN, expiry/batches/FEFO, suppliers/purchasing, complex staff roles, in-checkout master price editing, online storefront, multi-store, or launch localization) without an explicit scope decision.

## Compose UI & Testability Rules

- **Compact & Large-Text Support:** Design and verify all screens for ~327 dp compact width and `1.3x` font scale without clipped text or overlapping controls.
- **Scrollable Filter Rows & Insets:** Use `horizontalScroll` for filter/chip rows; apply `imePadding()` and respect `Scaffold` safe insets on forms and overlays.
- **Touch Targets & Semantics:**
  - Radio rows must be at least `48.dp` tall with `Role.RadioButton` on the parent row only (`onClick = null` on the child `RadioButton`).
  - Primary/secondary action buttons and fields must maintain `48.dp`–`52.dp` minimum heights (`RetailSpacing.actionHeight` / `RetailSpacing.fieldHeight`).
  - Use explicit `label` parameters on text fields (never placeholder-only inputs).
- **Input Formatting & Caps:**
  - Cap phone inputs at 10 digits and shop join codes at 6 characters.
  - Format decimal rupee prefills using `en-IN` / `RetailMoney.formatRupeesInput` so inputs stay locale-safe.
- **Navigation & Dialogs:**
  - Use `BackHandler` only on overlays or non-Home tabs so system back exits cleanly from Home.
  - Hoist `AlertDialog` and modal sheets outside `LazyColumn` items.
- **Automated Testing:**
  - Keep `testTag`s stable for Compose UI journeys in `RetailPosJourneyTest`.
  - Keep `android.injected.androidTest.leaveApksInstalledAfterRun=true` in `gradle.properties`.
