# RetailPOS V3 — Session Handoff Log

> **Read this file first when resuming the project in a new ChatGPT session.**  
> This is the durable project context, not a declaration that the UI is finished.

**Last updated:** 2 December 2026 (Stage B local-first Room persistence, App Lock & encrypted backup verified green)  
**Repository:** https://github.com/ibrahim3596/retailapp.git  
**Active branch:** `main` (`8b9d2ac8bb540cacd247841e2d90c0bb06fdb058`)  

---

## 0. Stage B Milestone Status (`BE-001`–`BE-010` Complete)

- **Stage B verified green on `main` (`8b9d2ac`, CI run `46859857403`):**
  - `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug`, and `:app:compileDebugAndroidTestKotlin` passed.
  - **`compact` (`1h17m16s`) & `standard` (`1h19m50s`):** `29/29` `:app:connectedDebugAndroidTest` passed on both profiles (`25/25` `RetailPosJourneyTest` under `PrototypeFixture` + `4/4` `RoomPersistenceAndSecurityTest` under `PersistentRoom`).
- **Implemented architecture:**
  - `domain/`: Pure Kotlin paise/unit/costing policies (`RetailMoney`, `RetailUnits`, `RetailCosting`, `RetailTime`) enforced Android-free by `DomainPoliciesTest`.
  - `database/`: Room DB v1 (`RetailPosDatabase`, 12 tables, 7 DAOs, exported schema v1 verified via `MigrationTestHelper`).
  - `security/`: `PinHasher` (salted `PBKDF2WithHmacSHA256`), `BiometricUnlockHelper` (`BIOMETRIC_WEAK or DEVICE_CREDENTIAL`), and `BackupCryptoCodec` (`RPOS1` AAD + AES-256-GCM).
  - `data/` & `ui/`: `RoomRetailStore` (empty initial DB, persisted active cart `WL-028`, idempotent checkout, pending cost backfill, Udhaar ledger & returns), `RoomBackupManager` atomic replace via Android SAF, and `AppLockGate` / `AppLockSettingsDialog` / `BackupPassphraseDialog`.
- **Next stage (`Phase 4` / hardware):** CameraX + ML Kit barcode/OCR, real WhatsApp/Contacts intents, and shared-shop sync/verification remain cleanly decoupled.

---

## 1. Current status

**Phase:** V3 UI-first rebuild and acceptance testing  
**UI sign-off:** NOT COMPLETE  
**Backend implementation:** BLOCKED until UI sign-off item UI-140 is satisfied  
**Working rule:** Fix real UI defects and test defects; do not hide failures, weaken acceptance criteria, or mark checks complete without evidence.

The V3 app is a Jetpack Compose Android prototype. The visible flows are still backed by an in-memory demo provider. A successful UI test does not mean the app has production persistence, authentication, camera scanning, payments, WhatsApp, or multi-device sync.

### Current branch source and verification state

- Latest app/layout changes:
  - `5c1fbcb` / `d3e498f` — horizontally scrollable selectors and filters for compact/large-text screens.
  - IME padding on tab/overlay forms; preserved system safe insets on overlays; accessible radio-group semantics and 48 dp selection-row height.
- Latest journey-test hardening:
  - `96b2d7b` — dashboard shortcut targeting, stock-row assertions, capture wait, unique customer selection, return and join route targeting.
  - `076727d` — correct reminder dialog title and lazy-list row scrolling.
  - `3badafd` — capture-save test now expects Products list, the actual destination.
  - `86b784d` — walkthrough targets the newest Udhaar Paid action.
  - `cc9dd5f` — return test expects the single matching original receipt row.
  - `b3b6cd3` — use first visible Add action after scrolling Maggi into view and remove an ambiguous Expenses heading lookup.
- Other acceptance coverage: `5b6b829` cart quantity/discount/clear/recovery, `9c0f1c4` archive confirmation, `6d0a510` complete walkthrough, `1b92b2a` / `bb94a0f` Profile interactions, plus barcode/Home/My Sales route fixes `19f81f9`, `487d2be`, `7f96b6c`.
- CI emulator script: `5547f6043f81af5bccb426753ef83d6361cb1616`. The emulator runner invokes newline-separated script lines independently; the ADB retry helper and both profile runs are now one folded shell command. Job timeout is 90 minutes for the no-KVM software-rendered emulator and two UI test passes.
- **Active run 138**: `46426966979`, job `141884909010`, head `9cd59f0b9b910ced14c167e49b1c20714ac858be`. APK assembly, JVM unit tests, lint and Compose UI test-source compilation passed. Emulator journey step still in progress; live logs are not retrievable while active. This run predates most current journey-test corrections. No UI pass is claimed.
- **Latest queued branch-head run 162**: `46437681831`, head `0854870cd2abfc955caf373e15c0de31b00aabbf`. It includes the latest test batch through `b3b6cd3` and the session log. It will execute after run 138.
- UI sign-off remains **NOT COMPLETE**. No matching-head emulator report or screenshot artifact has been inspected. UI-130/131/132/134/135/136/137/140 remain open. Physical Android, camera scanner, TalkBack and second-phone sync checks remain separate manual/integration boundaries.
- Backend remains blocked until UI-140 has evidence-backed sign-off.

Latest completed CI before this fix:
- Workflow run **109**, ID `46402618421`
- Commit: `7b85202e088ee4dfa4fe792a257491557c7cf35e`
- Result: **failure at Compose UI test-source compilation**, not at APK build, JVM unit tests, or lint.
- Confirmed passing steps in run 109: `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug`.
- Failure: `RetailPosJourneyTest.kt:7:33 Unresolved reference 'onAllNodes'`; line 29 also had `Unresolved reference 'onFirst'`.
- Fix now committed: remove incorrect top-level `onAllNodes` import; use `composeRule.onAllNodes(isRoot())[0]`; route both system Back dispatches through `composeRule.runOnUiThread`.

Workflow URL: https://github.com/ibrahim3596/retailappgpt/actions/runs/46402618421

---

## 2. Product scope and decisions (do not silently change)

RetailPOS is a **shopkeeper-first, offline-first POS and inventory app** for kirana/grocery/mini-market/small retail stores.

### V3 core journeys
- Owner onboarding, tutorial and shop setup.
- Dashboard with Make Bill as the primary action.
- Barcode-stock and loose-stock receiving.
- Product catalogue and product details.
- Make Bill, cart quantity editing, discounts and checkout preview.
- Unknown barcode quick sale and Pending Items completion.
- Receipt, My Sales, credit/Udhaar orders and collections.
- Stock adjustments and stock movement history.
- Returns/refunds.
- Best Items, expenses and sales/report views.
- Profile, receipt preferences and owner tools.

### Explicitly out of scope for this V3 rebuild
- GST/tax functionality.
- Expiry dates, batches, FEFO.
- Supplier management.
- Staff roles / multi-user roles.
- Ecommerce, online ordering, customer storefront or WhatsApp ordering.
- Do not add a misleading Join Shop success path. The current prototype may show the join-code entry preview, but an unverified code must never grant access. Real invitation verification/shared sync remain integration work.
- Do not claim physical camera scanning/OCR, UPI payment confirmation, WhatsApp sending, OTP, secure PIN storage, backup/restore or cross-device sync are live.

**Important historical requirement update:** the user supplied a Vanik/Vaanik walkthrough transcript on 30 November 2026. The V3 checklist was updated to represent that walkthrough. The flow includes onboarding/PIN preview, tutorial, Set Up / Join choice, barcode and loose stock, Make Bill, Pending Items, sales, Udhaar and Profile. Refer to the walkthrough-led section of `docs/REBUILD_V3_UI_CHECKLIST.md` before changing any of those flows.

---

## 3. Key architecture / safety boundaries

- UI is Jetpack Compose.
- Current V3 screens use a mock/in-memory store; it is not a durable accounting database.
- Do not begin Room schema, repository replacement, authentication, sync, payment or other production backend work until UI-140 sign-off.
- Never let a six-digit join code grant access without server-side invitation verification.
- Preserve immutable historical bill prices when changing a product's master selling price.
- Keep all financial totals consistent using paise rounding and the existing regression tests.
- Do not mark preview-only integration actions as completed real-world actions.

---

## 4. Important project files

- `app/src/androidTest/java/com/retailpos/app/RetailPosJourneyTest.kt` — end-to-end Compose UI journey suite and screenshot capture.
- `app/src/main/java/com/retailpos/app/ui/MockRetailStore.kt` — in-memory prototype state/actions.
- `app/src/test/java/com/retailpos/app/ui/RetailMockStoreTest.kt` — store-level regression tests.
- `.github/workflows/android-build.yml` — APK build, JVM tests, lint, Compose test compilation, emulator UI tests, screenshot/report/APK artifacts.
- `docs/REBUILD_V3_UI_CHECKLIST.md` — detailed acceptance checklist; source of truth for UI gate IDs.
- `docs/REBUILD_V3_UI_REVIEW.md` — source-level review and integration boundaries.
- `docs/REBUILD_V3_PLAN.md` and `docs/REBUILD_V3_UI_FIRST_PLAN.md` — project plans.
- `V3_SESSION_LOG.md` — this handoff log.

---

## 5. Recent fixes and commit history

Earlier work already on `rebuild/v3-foundation`:
- `761e37c` — prevent unverified join code from granting access.
- `4e72201` — regression test for the unverified join flow.
- `091468b` — clarify join-code checklist requirement.
- `29b301e` — stabilize emulator screenshot and system Back helpers.
- `b922d6b` — scroll to lazy-list products before interaction.
- `aff1ef9` — make Compose journeys resilient to compact font scaling.
- `594c48d` — stabilize reports/customer/capture journeys.
- `538e945` — retain Android instrumentation reports for debugging.
- `7b85202` — dispatch profile Back navigation on the main thread.
- `7e98aae` — fix Compose test node collection API (latest at time of writing).

Earlier workflow run 53 had passed APK assembly, JVM tests and lint before the emulator suite was expanded/stabilized. Do not use that old pass as evidence that the current head is green.

---

## 6. CI workflow and test strategy

Workflow file: `.github/workflows/android-build.yml`

It currently runs, in order:
1. `:app:assembleDebug`
2. `:app:testDebugUnitTest`
3. `:app:lintDebug`
4. `:app:compileDebugAndroidTestKotlin`
5. `:app:connectedDebugAndroidTest` on an API 35 emulator at compact dimensions with font scale 1.3.
6. Restores default emulator dimensions/font scale and runs the same journey suite again.
7. Uploads screenshots, Android test reports and the debug APK.

The UI test should exercise both compact/large-font and standard configurations. It must not be made green by skipping journeys, removing assertions, or weakening expected behavior.

### Most recent diagnosed issue
Run 109 reached the UI test source compilation stage and failed because:
- `onAllNodes` was imported as if it were a top-level extension.
- `onFirst()` was not a resolvable collection operation in this API setup.

The current fix uses:
```kotlin
val root = composeRule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
```
and the profile Back callback is also invoked on the UI thread.

**Next action:** inspect the latest branch workflow after commit `7e98aae`. If compilation passes but connected UI tests fail, inspect the failing test names, assertion messages, stack traces and artifacts before editing. Fix the underlying app flow or the test's actual assumptions. Do not guess.

---

## 7. UI completion gates

Use `docs/REBUILD_V3_UI_CHECKLIST.md` as the canonical checklist.

Critical unfinished items include:
- UI-130: every visible button, field, tab, route and Back action tested.
- UI-131: small and normal screen widths.
- UI-132: large font scaling and scrolling.
- UI-134: loading, empty, error, validation, confirmation and offline states.
- UI-135: TalkBack labels, contrast, focus order and touch-target review.
- UI-136: screenshots of every completed screen and major state; visually inspect them.
- UI-137: complete owner → product/stock → sale/receipt → Udhaar/collection → stock → return → reports journey.
- UI-140: explicit UI sign-off and freeze of screen contracts before backend work.

Walkthrough acceptance:
- WL-060: complete the owner onboarding → tutorial → shop setup → barcode stock → loose stock → Make Bill → Pending Items → My Sales → Udhaar Paid → Best Items → Profile journey.
- WL-064: review screenshots and interaction states on a small Android phone.
- WL-061 (verified second-phone shared-data sync) requires real verification/backend and is not a preview-only UI completion item.

Physical device checks remain distinct from emulator/source checks. Never claim physical-device testing happened unless it did.

---

## 8. How to resume in a new session

1. Open this file first.
2. Confirm the active branch is `rebuild/v3-foundation`; do not switch to or commit V3 work on `main`.
3. Check latest workflow runs for that branch:
   `https://api.github.com/repos/ibrahim3596/retailappgpt/actions/runs?branch=rebuild%2Fv3-foundation&per_page=10`
4. Inspect the latest run's jobs, logs, artifacts and exact head SHA. The latest run must match the current branch head before treating it as verification.
5. Continue fixing the actual failures. Prefer one coherent commit per fix batch and allow CI to finish before pushing another commit, because workflow concurrency cancels superseded runs.
6. Update this log after meaningful changes: date, branch head, commits, what changed, tests actually run, pass/fail evidence, and next actions.
7. Update checklist/review docs only when evidence supports completion.
8. Do not start production backend work until UI-140 is complete and signed off.

### Useful GitHub Actions endpoints
- Runs: `https://api.github.com/repos/ibrahim3596/retailappgpt/actions/runs?branch=rebuild%2Fv3-foundation&per_page=10`
- Jobs for a run: `https://api.github.com/repos/ibrahim3596/retailappgpt/actions/runs/<RUN_ID>/jobs`
- Artifacts for a run: `https://api.github.com/repos/ibrahim3596/retailappgpt/actions/runs/<RUN_ID>/artifacts`

---

## 9. Session activity log

### 30 November 2026
- Reviewed branch `rebuild/v3-foundation`, UI checklist, UI review, CI workflow and latest workflow run.
- Run 109 (`46402618421`) failed only after APK build, JVM tests and lint had succeeded. The failing step was Compose UI test-source compilation.
- Root cause: invalid top-level `onAllNodes` import and unsupported `.onFirst()` call in `RetailPosJourneyTest.kt`.
- Fixed root capture to use the Compose test rule's node collection and index `[0]`.
- Routed both Back-dispatch callbacks through the Compose rule's UI-thread helper.
- Committed as `7e98aae8fbdaf53a1ec3ae44ec82bf07f9dc7269`.
- Created this handoff file. The workflow for the latest commit remains to be checked; no green result is claimed yet.


### Additional 30 November 2026 work (after the first handoff-log commit)
- Run 111 (`46415030235`) includes the fixed Compose node collection code. Its APK build, JVM tests, lint and Compose UI test-source compilation have passed; the emulator step is still running at the time of this update. The run's head is the previous log commit, before the latest scroll-target fixes.
- Reviewed older emulator run 101 (`46388921508`, job `141746170571`). It had 15 failures in the compact/font-scale pass. Exact issues included missing lazy-list nodes (for example `Add`, `Receive`, `Best Items`), off-screen scroll/input actions, one profile Back call on the wrong thread, and screenshot capture ambiguity. Do not treat these failures as current until the newer run reports.
- Updated `.github/workflows/android-build.yml` to set `cancel-in-progress: false`, so a new push should queue behind an active verification run rather than cancelling the in-progress run. Pending duplicate runs may still be superseded by a newer pending run.
- Updated `RetailPosJourneyTest.kt`:
  - Scroll to Maggi 2-Minute Noodles before selecting `Add` in both Udhaar and UPI checkout journeys.
  - Scroll to dashboard Stock Barcode Items / Stock Loose Items actions before tapping.
  - Scroll the Receive and Adjust actions into view before tapping.
- Latest source/test commit: `92275a04f145422f699695b4ae7fe2b1c615948d`.
- The next queued workflow is run 113 (`46415986685`); the active run 111 is testing the earlier source revision. The latest source commit must still be verified by a workflow whose head SHA equals the latest branch head.


### Third 30 November 2026 update — touch semantics
- Added accessible radio-group semantics to payment method, customer selection, stock product selection, stock-adjustment reason, return bill, return line, return reason and refund method rows in `PrototypePages.kt`.
- Each selection row now exposes `Role.RadioButton` and a minimum 48 dp touch height; child `RadioButton` controls delegate selection to the parent row to avoid duplicate click actions.
- This is a source-level accessibility improvement. It has **not yet been verified by CI or TalkBack**.
- Commit: `6c1c3d9f5e052a30f44263cde86b43b9e6fd1758`.
- Latest branch head is now expected to be the session-log commit created after this section. Check the branch and latest Actions run before resuming.


### Fourth 30 November 2026 update — screenshot reliability
- Replaced Compose semantics-root screenshot capture in `RetailPosJourneyTest.kt` with a direct Activity window/decor-view bitmap capture on the UI thread.
- This avoids ambiguity when multiple Compose roots exist (for example overlays or IME roots), and fails with a clear size message if the Activity window is not laid out.
- Commit: `0d91939aa36840ae34f8da80a69991576f645f5a`.
- The change has not yet been compiled or exercised by CI. Wait for a latest-head run before treating it as verified.


### Verification queue snapshot — 30 November 2026
- Active run 111 is older than the latest source; it is being kept to capture test evidence without discarding the active emulator job.
- Latest-head run 118 is queued. Pushes while a run is active may replace the single pending workflow execution; avoid additional commits until run 111 completes unless a blocking defect is found.
- The current branch now contains the lazy-list interaction updates, radio-row accessibility semantics, and Activity-window screenshot capture. Their build/unit/lint/Compose-test-source results are not all verified together on the latest commit yet.


### Fifth 30 November 2026 update — keyboard and system insets
A source audit identified a real form usability risk: overlays ignored the safe insets supplied by `Scaffold`, and scrollable lists/forms did not apply IME padding. This could place controls behind the status/navigation bars or software keyboard.
- `RetailPosApp.kt`: overlay and main content now both apply the `Scaffold` content padding. Since the bottom bar is conditionally absent on overlay screens, overlays retain system-bar safe insets without inheriting a bottom navigation bar.
- `MainTabs.kt`: all six tab LazyColumns now apply `imePadding()` so search and checkout controls can scroll above the keyboard.
- `PrototypePages.kt`: the shared scrollable overlay body now applies `imePadding()`.
- Commits:
  - `e089d0d81832f1d7b2cdcbd6bfc79b65fe1b6236` — preserve safe insets on overlays.
  - `57543dbc075e2f15f863478e723a1198e98defcc` — add IME padding to tab lists.
  - `b909fddd5de34eea7570d027814a9cad5612e3b5` — resize overlay forms for keyboard.
- These are source changes and need Android build, emulator, keyboard visibility and font-scale verification.


### Sixth 30 November 2026 update — CI emulator setup hardening
- Inspected run 124 (`46417729384`) in detail. All non-emulator verification steps passed. The emulator booted after roughly 9.5 minutes but the `reactivecircus/android-emulator-runner` action failed while applying its own animation settings, returning ADB exit 224 / settings service Broken pipe. The job never reached the supplied test script and had no screenshots or connected-test reports.
- Updated `.github/workflows/android-build.yml`:
  - `disable-animations: false` prevents the action's pre-script one-shot settings calls.
  - Set `emulator-boot-timeout: 900` for this software-rendered, no-KVM runner.
  - Added a bounded 12-attempt ADB retry helper and moved animation, screen size, density and font-scale setup into the script.
  - Keeps restoration of normal display settings and attempts both compact and standard test passes even when the compact pass fails.
  - Copies any test reports into the screenshot artifact folders when available.
- Commit: `28b30b7b0a9dc2b303f0a8c5881209a321138c8d`.
- This hardening has not yet been verified; the next workflow run must execute it before any app-level test results can be claimed.


### Seventh 30 November 2026 update — large-text selector reachability
A source-level compact-layout audit found selector rows whose combined button widths could exceed the available width when font scale is 1.3:
- Sell item-type filters, Stock type/status filters, and My Sales date-range filters now use horizontal scrolling.
- Profile language choices, loose-stock units, capture scenarios, capture product units, manual product units, and expense categories now keep all choices reachable with horizontal scrolling.
- These rows remain scrollable rather than being clipped by the parent screen. Their compact/large-font behaviour needs confirmation from the next emulator screenshots.
- Commits:
  - `5c1fbcb7c89039b807284308992f01c340707567` — MainTabs filter rows.
  - `d3e498f40fa85593c0e9ee2036f19ebaec02aed4` — Profile and prototype form selectors.
- Run 125 (`46424465451`) remains the active workflow testing the previous code revision. Latest-head CI must verify these selector fixes after run 125 completes.


### Eighth 30 November 2026 update — expanded interaction coverage
- Added `cashierCanEditCartQuantityApplyDiscountAndClearBill` to the Compose journey suite. It exercises piece-quantity validation, quantity update, bill discount recalculation, clear bill and interrupted-bill recovery preview.
- Extended `ownerCanCreateProductAndChangeMasterPriceOutsideCheckout` to exercise the Product Editor archive action, the archive confirmation dialog and return to the Products screen.
- Commits:
  - `5b6b829358a7905a0dfed610fe7f2cf254e5c86f` — cart quantity, discount, clear and recovery coverage.
  - `9c0f1c4865621bbe61ad1f315b35ebed6afb528c` — product archive confirmation coverage.
- These newly added tests are not yet compiled or run. The new latest-head CI run must verify them.


### Ninth 30 November 2026 update — emulator job budget
- Raised the Android workflow job timeout from 60 to 90 minutes. The job provisions a software-rendered emulator without KVM and executes the full Compose suite twice (compact/large text and standard), so a 60-minute ceiling was too tight for a cold emulator boot plus both runs.
- Commit: `779980bb960023caf20a3287952e0326666b0146`.
- The timeout change is queued for CI verification; it does not change app behaviour.


### Tenth 30 November 2026 update — full walkthrough acceptance test
- Added `ownerCanCompleteTheWalkthroughDailyShopJourney` to `RetailPosJourneyTest.kt`.
- The single test executes owner onboarding/shop setup → barcode stock → loose stock → known-barcode sale/receipt → unknown-barcode sale/receipt → Pending Items completion → Udhaar sale → Paid action → Best Items → Profile.
- Added named screenshot checkpoints throughout the walkthrough so the run can be reviewed visually.
- Commit: `6d0a510c5fd00247fd85c3e074a586e39f5e8408`.
- This test has not yet been compiled or run. WL-060 remains open until it passes on the latest branch head.


### Eleventh 30 November 2026 update — emulator script shell execution model
- Run 125 (`46424465451`) booted the emulator and reached the supplied script, but the script failed before running tests with:
  `/usr/bin/sh: 1: Syntax error: end of file unexpected (expecting "}")`.
- Exact log lines showed the action executing `set +e` and then `adb_retry() {` as separate `/usr/bin/sh -c` commands. The action treats newline-delimited script lines as independent shell invocations, so a multi-line shell function cannot be declared in that block.
- Rewrote the complete emulator script as a single folded shell command (`script: >-`) with semicolon-delimited commands. The retry function, compact test, device reset, standard test and final exit selection now share one shell process.
- Commit: `5547f6043f81af5bccb426753ef83d6361cb1616`.
- Run 125 had already passed APK build, JVM tests, lint and Compose test-source compilation, but **zero UI tests ran**. No screenshots or connected-test reports were produced.
- Next action: inspect the new latest-head CI run and confirm that the one-line script reaches `connectedDebugAndroidTest`. Do not mark any emulator/UI acceptance criteria complete until actual test reports and screenshots exist.


### Twelfth 30 November 2026 update — correct scanner route in walkthrough
- During static review of the newly added full owner journey, found an invalid sequence: the test tapped the stocked product card and then looked for the scanner's `Resolve barcode` action, which is not on the bill screen.
- Fixed the walkthrough to open `Scan barcode`, enter the barcode that was created by the test's earlier simulated stock entry (`8900000000000`), and resolve it through the actual scanner UI. This drives the same known-product callback used by scanning and adds the item to the bill.
- Commit: `19f81f9f126e156a59532a131e06cfc8c30c3fb6`.
- This test fix has not yet been compiled or executed; it is queued for a matching-head CI run.


### Thirteenth 30 November 2026 update — correct Home/Stock/Scanner walkthrough routing
- Followed the actual navigation callbacks in `RetailPosApp.kt` and found another route mismatch in the full acceptance journey:
  - Saving either barcode or loose stock switches the selected tab to Stock.
  - The Stock tab must return to Home before the Home dashboard's primary Make Bill action can be used.
  - Home's Make Bill action opens the barcode scanner directly; it does not first open the Sell tab's `Scan barcode` control.
- Updated the walkthrough to return Home after loose stock, launch Make Bill, and enter the known barcode directly in the scanner that Make Bill opens. The later unknown-barcode test correctly uses the Sell tab's Scan barcode control after the first receipt.
- Commit: `487d2be67b819912fb4cfdb5dfd902c8aadf9f5d`.
- This correction is queued for CI; the currently active run uses an older test revision.


### Fourteenth 30 November 2026 update — use dashboard My Sales shortcut in acceptance route
- Adjusted the walkthrough to return to Home after the Udhaar receipt, open Reports through the Home dashboard's `My Sales` shortcut, and then settle the credit bill using the `Paid` action.
- This now follows the named walkthrough route instead of entering Reports via the bottom navigation tab.
- Commit: `7f96b6cb67a86e0312bd56a6dc629211a1d0f01d`.
- Pending verification in the next matching-head CI run.


### Fifteenth 30 November 2026 update — Profile interaction coverage
- Added `ownerCanEditShopAndReviewProfileLanguagePlansAndHelpPreviews` to exercise:
  - Edit shop profile from Profile and save a changed shop name.
  - Select Telugu from the language choices.
  - Monthly and annual plan preview actions, asserting no payment is taken.
  - App-lock preview, asserting no PIN is saved.
  - Help preview.
- Fixed the app-lock assertion to match the full notice by substring rather than expecting a fragment as the entire text.
- Commits:
  - `1b92b2a0aa02fdf5d67d685dae39a47024028bb9` — profile action coverage.
  - `bb94a0f35f38dcbc7442a869884ae70da8033447` — exact preview-text assertion.
- The new test has not yet been compiled or run. Latest-head CI must execute it.


### Sixteenth 30 November 2026 update — remove flaky semantics-node targeting
- `dashboardOpensRankedBestItems` and the full walkthrough now scroll the Home dashboard row via `My Sales`, then tap `Best Items` directly. Both controls are siblings in one lazy-list item; the previous second `performScrollTo()` attempted to scroll a button that is not its own lazy-list item.
- Barcode and loose-stock journey assertions now verify unique rendered stock detail rows (quantity, unit and calculated unit cost) rather than relying on a hard-coded matching-text index.
- Low-confidence capture test now waits up to five seconds for the delayed simulated recognition state before asserting its completion banner.
- Partial customer collection opens Manoj's account using the unique customer name instead of selecting the first generic `Open account` match.
- Receipt return test scrolls the `View bill` action itself into view before tapping.
- New-customer reminder test asserts the filtered Ayesha account before opening its reminder preview.
- Join-code test asserts that the Join a shop screen is active before filling the code field.
- Commit: `96b2d7bd0b8a1b5a939f55fffe343cbb07484f59`.
- These test corrections need a matching-head CI compile and emulator run. The current active run 138 does not include them.


### Seventeenth 30 November 2026 update — align assertions with visible UI copy
- Fixed a confirmed test/UI mismatch in `ownerCanAddCustomerFindByPhoneAndPreviewWhatsAppReminder`: the reminder alert is titled `Customer update`, not `Preview only`. The test now checks the actual dialog title and the explicit no-WhatsApp-send notice.
- Return journey now targets the first visible `View bill` action after bringing the seeded `INV-1048` row into view, avoiding an unscoped duplicate-text match.
- Expense journey now scrolls the newly-added `Internet bill` row into view before asserting it.
- Commit: `076727d338d21a52a397649d0d3ccfa34601f27a`.
- The changed tests require latest-head Compose compilation and both emulator profiles. No acceptance gate is marked complete from this source-only edit.


### Eighteenth 30 November 2026 update — capture save destination assertion
- Confirmed from the app navigation callback that saving a corrected capture product returns to the Products tab. The journey test incorrectly expected the Product Editor's `Product information` section after save.
- Updated `ownerCanCorrectLowConfidenceCaptureBeforeSaving` to assert the Products screen and the saved `Corrected biscuits` catalogue item.
- Commit: `3badafd8f6176e3ea0ea2b80024821538dcbe8c9`.
- Pending matching-head Compose compilation and compact/standard emulator execution.


### Nineteenth 30 November 2026 update — target the newest credit order
- The full walkthrough now selects the first `Paid` action in My Sales after returning from the newly-created Udhaar receipt. The new sale is the first bill in the report list; settling it marks all that customer's credit orders Paid in the prototype.
- This avoids an ambiguous `onNodeWithText("Paid")` selector when seeded data and the new sale both expose a Paid action.
- Commit: `86b784d513a7cefa4aa1229607dd317164235f23`.
- Requires latest-head Compose compilation and emulator verification.


### Twentieth 30 November 2026 update — return bill selection
- The return journey now asserts the single `INV-1048` match after filtering, instead of indexing a nonexistent second matching text node.
- Commit: `cc9dd5f6e9944b28e8a6d837a89b12ba1a47af0e`.
- Pending latest-head Compose compilation and emulator verification.


### Twenty-first 30 November 2026 update — duplicate action selector hardening
- Three checkout journeys now select the first visible `Add` action after scrolling the first seeded product (Maggi) into view. This avoids ambiguous `onNodeWithText("Add")` lookups when adjacent product cards are composed.
- Expense verification now scrolls directly to the unique `Internet bill` row instead of targeting the duplicated `Expenses` label (metric card plus section heading).
- Commit: `b3b6cd351b25f3cb9499c225705a9684e8732ae5`.
- Requires latest-head test compilation and emulator execution.


### Twenty-second 30 November 2026 update — product price dialog interaction
- Removed `performScrollTo()` from the new-selling-price field in the Product Detail alert dialog. That field is already visible in a non-scrollable dialog; the test now enters text directly rather than trying to scroll a dialog without a scrollable ancestor.
- Commit: `9980a21a0f877d063eab62444d22808658ea8175`.
- Pending matching-head test compile and emulator execution.


### Twenty-third 30 November 2026 update — simplify scroll interactions
- Removed eight redundant consecutive `performScrollTo()` calls from Home, Receipt and Profile journey tests. Each target is now scrolled into view once before interaction.
- Commit: `ec425abd7180ffeb7dac6edf777bbd54a31ef7fe`.
- Pending matching-head Compose compilation and emulator execution.


### Twenty-fourth 30 November 2026 update — return search field/result semantics
- Restored the second `INV-1048` text-node assertion in the return test. The return screen exposes the entered invoice number in both the editable search field and the matching original-sale row; index `[1]` targets the result row after the query field.
- Added a comment documenting why the duplicate text-node index is intentional.
- Commit: `14b9dfb58c0bf5dec7e2536f91d5ab327ba4cfb9`.
- Pending latest-head Compose compilation and emulator verification.


### Twenty-fifth 30 November 2026 update — parallelize device profiles
- Run138 has been active inside the combined emulator step for an unusually long period; build, JVM tests, lint and Compose UI test-source compilation passed, while screenshots and connected reports remain unavailable until the job closes.
- Changed the workflow from one sequential emulator job (compact then standard) to a matrix with two independent jobs:
  - `compact`: 900×1600 px, 440 dpi, font scale 1.3.
  - `standard`: default emulator size/density, font scale 1.0.
- The matrix uses `fail-fast: false`, 90-minute per-profile timeout, separate screenshot/report/APK artifacts for each profile, and the one-line ADB retry script.
- Commit: `dac7b340d0548458aec6104dee66092b3697ff56`.
- This workflow change has not yet run. It is queued behind active run138. It changes CI scheduling/artifact isolation, not app behaviour.


### Twenty-sixth 30 November 2026 update — allow fresh branch-head CI beside stale run138
- Run138 (`46426966979`) remained `in_progress` beyond the point where live logs were retrievable, and had not started artifact uploads. It is an older SHA and predates the current test fixes.
- Updated workflow concurrency group to `retailpos-v3-ui-matrix-${{ github.ref }}` so the new parallel compact/standard workflow can execute independently rather than waiting behind the old run's legacy group.
- The previous run is not cancelled or altered; this change only isolates new verification runs.
- Commit: `a98108d8f0c2d2718f39a282bbeec55c20a8cf34`.
- Verify that the next run starts with matrix jobs for both `compact` and `standard` and matches the latest branch head.


### Twenty-seventh 30 November 2026 update — dashboard secondary route coverage
- Added `dashboardRecentBillDetailsLowStockAndReportsLinksWork` to the Compose journey suite.
- The test covers three dashboard routes that were visible but not explicitly exercised:
  - Home low-stock `View all` → Stock tab.
  - A recent seeded bill's `Details` action → its original receipt.
  - The `My Sales` link in the Recent bills section → Reports.
- It captures a dedicated `dashboard-recent-bill-details` screenshot.
- Commit: `fa17cef5efdd1686d9d0464fd2adb5db2cccd599`.
- Run172 is already testing the previous test suite revision; this coverage is queued for the next branch-head matrix run.


### Twenty-eighth 30 November 2026 update — stable Home section action targeting
- `SectionTitle` now accepts an optional `actionTestTag` and applies it to its trailing action button without changing visible UI. Home's Recent bills → My Sales link now uses `home-recent-bills-my-sales`.
- The dashboard secondary-route test targets that stable tag instead of indexing duplicate visible `My Sales` labels.
- The test now scrolls `Stock on hand` into view before asserting it, because the Stock screen's filter controls can put that section below the compact viewport.
- Commits:
  - `b544634a568e6b2c931403ce8cd98dcd6927c2b8` — optional section action tag.
  - `5c9b0a8aa51f6a956887df4073277a887aee14b0` — tag Home's Recent bills Reports link.
  - `3ac0d3c51571bd7655a6b6a9036cc46ac61f894e` then `6724e11e790174ca3ffff38ea3c906692bf761ee` — query the stable tag (not text).
  - `b10911a4f24c3419d24b0d41273458a32696b016` — scroll the Stock section into view before assert.
- Run172 was already executing the previous revision. The next latest-head matrix run must compile and execute this added dashboard route coverage.


### Twenty-ninth 30 November 2026 update — preserve SectionTitle source compatibility
- Static compile review found an API compatibility issue in the optional section-action test tag: adding a non-function parameter after `onAction` would break the existing trailing-lambda call for Home's Low stock → View all action.
- Restored the original three-parameter `SectionTitle(title, action, onAction)` signature as a wrapper, and added a four-parameter overload for tagged actions. Existing trailing-lambda calls remain valid; Home's Recent bills → My Sales uses the tagged overload.
- Commit: `a7adec0c4952a7fb439d158d30316d59afa11b9e`.
- Requires Compose source and instrumentation test compilation in the next branch-head matrix run.


### First 1 December 2026 update — restore Compose test-tag import
- Inspected the latest-head compact and standard Android workflow run (run 162, `46444004222`). Both profiles reached `:app:compileDebugKotlin` and failed at `RetailComponents.kt:81` because `Modifier.testTag()` was used without importing `androidx.compose.ui.platform.testTag`.
- Added the missing Compose UI test-tag extension import. No UI assertions, journey coverage or CI gates were weakened.
- This repair is source-level only until a workflow against the new branch head passes. UI-130/131/132/134/135/136/137/140 remain open; no UI sign-off is claimed.
- Current working branch remains `rebuild/v3-foundation`; release to `main` is deferred until the V3 head is verified and its history/merge path is checked.


### Second 1 December 2026 update — explicit local-only state and return in daily journey
- Clarified the Home dashboard prototype banner: demo activity is memory-only, cleared when the app closes, and has no live sync connection. Sign-in, joining and payment integrations remain unconnected.
- Extended the onboarding/navigation instrumentation test to assert and capture the local-only sync boundary.
- Extended `ownerCanCompleteTheWalkthroughDailyShopJourney` to open the known-barcode receipt, record a valid return against that exact receipt, and then continue with the remaining scan, Pending Items, Udhaar collection, Best Items and Profile steps. Added a dedicated return screenshot checkpoint.
- The current run `46554826230` is testing commit `6eb3f8a`; these changes require the next branch-head CI run and are not counted as verified yet.


### Third 1 December 2026 update — promote the verified V3 tree to main without rewriting history
- User explicitly requested that the current RetailPOS V3 work be pushed to `main`.
- The pre-promotion refs were `main=e492159cf22b096ed3f13b357a3306f61d8a11d1` and `rebuild/v3-foundation=301be81433fe5c2ff7be50543879104a09d18dfd`. The branch histories diverged (the V3 compare reported 1,201 commits ahead and 59 behind), so a fast-forward or the existing conflicted PR #26 merge path was not available.
- Promotion uses a two-parent merge commit with the existing main head as first parent, the V3 head as second parent, and the exact V3 working tree (plus updated README/session/CI configuration). Both existing histories remain reachable. The update is protected by expected-head checks and does not force-push.
- Updated the Android CI workflow to run on both `rebuild/v3-foundation` and `main`, so the promoted tree is validated on the delivery branch too.
- At the time of promotion, Android workflow run `46554826230` (base test-tag fix, SHA `6eb3f8a`) was still in compact/standard emulator journey execution; run `46555646860` (latest V3 UI/test update, SHA `301be81`) was queued. APK assembly, JVM unit tests, lint and Compose test-source compilation had passed in both profiles on run 184. Emulator tests and UI sign-off are not claimed as passed by this note.
- The app remains a UI prototype backed by in-memory sample data. Production persistence, real camera scanning, payment/WhatsApp, secure joining/sync and backup remain out of scope for this promotion.


### Fourth 1 December 2026 update — stabilize UI journeys and emulator evidence
- CI runs `46556393784` (main) and `46556307740` (feature) showed APK assembly, JVM tests, lint and Compose instrumentation compilation pass on both compact and standard profiles, but UI journeys fail. The failure logs exposed off-screen LazyColumn items being queried before composition, an unavailable end-of-list checkout action, duplicate customer-name semantics, a product-capture route mismatch, a stock-reason assertion after the form had already closed, and an unstable BackHandler registration.
- Added stable scroll tags and `performScrollToNode` helpers for Home, Sell and Reports. Moved the local-only boundary close to the dashboard header so it is immediately visible.
- Moved the Sell checkout button from the bottom of the scrollable bill list into a fixed bottom card. The cart list and discount editor remain scrollable; the amount due and checkout action stay reachable after a product is added.
- Corrected instrumentation assertions for the stock-adjustment dialog, duplicate customer-name nodes, and the capture flow's Product Detail destination. The back-dispatch test now waits for Compose to settle.
- Screenshot files now use the app-private files directory. The emulator workflow exports them through `run-as` instead of assuming external app storage. Emulator startup is switched to headless SwiftShader with animations and snapshots disabled to reduce the observed ColorBuffer/ADB instability.
- These changes require a new CI run on this exact commit. No emulator test or UI sign-off is claimed yet.


### Fifth 1 December 2026 update — preserve Home system-back behaviour and debug artifacts
- Run `46653552608` / `b0b9ab2` is executing the compact and standard emulator suites after the emulator-runner shell parsing fix. The earlier run `46571916560` failed before the emulator test task could start; all static stages passed.
- Corrected the BackHandler to be enabled only when an overlay is open or a non-Home tab is selected. Keeping it permanently enabled would have intercepted system Back at Home and prevented the normal app exit behaviour. The navigation journey now waits for Compose to settle both immediately before and after dispatching Back.
- Changed debug APK artifact upload to `if: always()`, so the APK remains available for inspection even when a later UI test fails.
- Full emulator results for `b0b9ab2` are still pending; the next run verifies these changes on both profiles.


### Sixth 1 December 2026 update — dialogs independent of lazy-list composition
- Moved the cart quantity editor and interrupted-bill recovery preview out of the Sell tab's `LazyColumn` and into the parent screen scope. A dialog should not depend on its list item being in the current viewport; nested lazy items could remain uncomposed when their trigger was pressed.
- The cart list, discounts, totals and fixed checkout action remain unchanged. Existing quantity-edit and interrupted-bill preview journeys cover both dialogs.
- This patch requires a fresh compact and standard emulator run before it is considered verified.


### Seventh 1 December 2026 update — make the My Sales reminder preview reliable and tested
- Moved the WhatsApp reminder preview out of the Reports `LazyColumn` into the parent screen scope, for the same reason the Sell dialogs were hoisted: modal visibility must not depend on an off-screen lazy item being composed.
- Extended `mySalesSwitchesBetweenTodayWeekAndAllTime` to scroll to the seeded credit bill, open the reminder preview, assert the explicit no-send boundary, and close it.
- This interaction is still a preview; no WhatsApp message is sent. The new assertion requires the next compact and standard emulator run.


### Eighth 1 December 2026 update — let new revisions verify independently
- The two-profile emulator run `46653552608` remains in progress on the older `b0b9ab2` snapshot after entering the Compose suite. Under the previous branch-only concurrency group, newer commits could remain pending behind this stale run.
- Changed the concurrency key to include `github.sha`. Each commit now gets an independent compact/standard validation matrix instead of blocking newer fixes behind an earlier revision. Same-commit duplicate runs remain grouped; this change does not cancel or alter an active run.
- The newest snapshot is re-triggered under this policy and must still pass both emulator profiles.


### Ninth 1 December 2026 update — make the Stock-tab journey scroll deterministic
- Added a stable `stock-scroll` tag to the Stock tab's `LazyColumn` and a `scrollStockToText` instrumentation helper using `performScrollToNode`.
- Updated the Home → Low stock → Stock route test to scroll the actual Stock container before asserting the `Stock on hand` section. This avoids relying on the section happening to be composed in the compact viewport after the Stock tab's title, metrics, actions, search and filter rows.
- The app behaviour is unchanged; this is a testability correction and must be included in the next compact/standard verification run.


### Tenth 1 December 2026 update — Stage A stabilization and audit fixes (pending CI)
- Audited CI run `46661284623` (`d703d0f` on `main`): static stages (`assembleDebug`, `testDebugUnitTest`, `lintDebug`, `compileDebugAndroidTestKotlin`) passed, while `:app:connectedDebugAndroidTest` had 3 failures on `standard`, 8 failures (including a Compose `1.7.0` `SnapshotStateObserver` / `AndroidPrefetchScheduler` crash) on `compact`, and failed screenshot extraction (`run-as: unknown package: com.retailpos.app` after AGP uninstalled the APK on teardown).
- Synced `rebuild/v3-foundation` cleanly to `d703d0f` and applied Stage A fixes:
  - Upgraded `compose-bom` to `2025.12.01` to resolve the Compose lazy-prefetch `SnapshotStateObserver` threading crash.
  - Refactored `SellTab` cart lines into a responsive two-row layout for compact/1.3x font scaling, isolated `quantityDialogError` and `discountError` from `cartError`, synced `discountInput` on cart clamping/clearing, and scoped `ReportsTab` bill/expense lists to the selected period.
  - Added an overlay back stack (`overlayStack`) and Back semantics in `RetailPosApp` / `PrototypePages`, routed `StockTab` row taps to `ProductDetail`, tracked `DemoMovement.productId` and `DemoProduct.variant`, protected manually entered names in `BarcodeStockEntryPage`, added existing loose-item reuse feedback, fixed `moneyPaise` negative prefix and `quantityLabel` locale formatting, and guarded zero-remaining returns.
  - Switched `captureScreen` to `UiAutomation.takeScreenshot()` (with fallback), fixed the failing `standard` and `compact` test scroll/IME/route assertions in `RetailPosJourneyTest.kt`, and added nested Back/Stock-detail and `RetailMockStoreTest` coverage.
  - Added `.gitignore` and enabled `android.injected.androidTest.leaveApksInstalledAfterRun=true` in `gradle.properties` so UI screenshots survive instrumentation teardown and are pulled cleanly by the existing CI workflow.
- Pending full compact + standard CI verification and visual inspection of exported screenshots before signing off `UI-140`.


### Eleventh update — suppress emulator ANRs, sync rendered frames, and stabilize Add button targeting (pending CI)
- Audited CI run `46715105881` (`8d90c83` on `main`):
  - `standard` passed static stages (`assembleDebug`, `testDebugUnitTest`, `lintDebug`, `compileDebugAndroidTestKotlin`), extracted all 43 screenshots (`retailpos-v3-ui-screenshots-standard`), and passed 23/25 instrumentation journeys cleanly (no `SnapshotStateObserver` crashes).
  - The 2 remaining `standard` failures (`ownerCanCorrectLowConfidenceCaptureBeforeSaving:588` and `ownerCanCompleteTheWalkthroughDailyShopJourney:195`) plus ANR modals/stale `best-items.png` frame in exported screenshots traced to background/system ANR dialogs (`Digital Wellbeing isn't responding` / `System UI isn't responding`), `onAllNodesWithText("Add")[0]` ambiguity when new stock items sit above seeded `Maggi 2-Minute Noodles`, and SurfaceFlinger frame swap timing on SwiftShader.
  - `compact` failed in CI runner emulator boot (`adb` exit `224` during `disable-animations`) before Gradle execution.
- Fixes applied:
  - Added `androidx.test.uiautomator:uiautomator:2.3.0` to `app/build.gradle.kts` (`androidTestImplementation`).
  - Added explicit `sell-add-${product.id}` test tags in `SellTab` (`MainTabs.kt`) and switched the 5 Maggi billing journeys in `RetailPosJourneyTest.kt` to `addProductToBill("p1")`.
  - Configured `@BeforeClass` (`settings put global anr_show_background 0`, force-stopping Wellbeing/Intelligence), `@Before` / pre-click / pre-capture ANR dismissal via `UiDevice`, and `ViewTreeObserver.registerFrameCommitCallback` synchronization before `uiAutomation.takeScreenshot()`.
  - Scrolled `Sample recognition complete...` into view before asserting on smaller viewports and increased the recognition wait timeout to 15 seconds.
- Pending full green CI across both `compact` and `standard` plus visual verification of exported screenshots before `UI-140` sign-off.


### Twelfth update — fix remaining LazyColumn Home/Receipt compact scrolls and compact bottom-nav label clipping (pending CI)
- Audited CI run `46731169317` (`a2e61ac` on `main`):
  - ANR suppression and `registerFrameCommitCallback` screenshot synchronization succeeded: exported `standard` and `compact` screenshots show zero ANR overlays and clean up-to-date frames (`best-items.png`, `capture-low-confidence-review.png`).
  - `standard` improved to 24/25 passing; its only failure (`ownerCanCompleteTheWalkthroughDailyShopJourney:300`) was calling `performScrollTo()` instead of `LazyColumn` `performScrollToNode(...)` for `"My Sales"` on `HomeTab`.
  - `compact` (`900x1600`, `440 dpi`, `font_scale=1.3`) completed and passed 22/25 journeys; its 3 failures were all deterministic `compact` scroll issues (`"Review pending items"` on `HomeTab` `LazyColumn` at lines 277 and 421, and bottom `InfoBanner` below the fold on `cash-receipt` at line 338). Visual inspection of `compact` screenshots also caught `"Udhaar"` truncating to `"Udhaa"` in the 6-tab bottom `NavigationBar` at `1.3x` font scale.
- Fixes applied:
  - Added `scrollHomeToTag`, `clickHomeAction`, and `clickHomeActionByTag` in `RetailPosJourneyTest.kt`, tagged Home's `"My Sales"` button (`home-my-sales`) in `MainTabs.kt` so it is unambiguous from Recent Bills' `"My Sales"`, switched Home `LazyColumn` journeys to use `performScrollToNode`, and added `.performScrollTo()` before asserting the bottom receipt disclaimer banner on `compact`.
  - Adjusted `NavigationBarItem` label typography in `RetailPosApp.kt` to `10.sp` (`maxLines = 1, softWrap = false`) when `screenWidthDp < 360 || fontScale > 1.15f` so `"Udhaar"` displays without clipping on `compact`.
- Pending full green CI across both `compact` and `standard` plus final `compact` screenshot check before signing off `UI-140`.


### Thirteenth update — eliminate 10s UiObject ANR polling overhead and scroll resolved barcode item into view on compact (pending CI)
- Audited CI run `46746858790` (`6a6dc20` on `main`):
  - `standard` hit a transient post-boot `INSTALL_FAILED_VERIFICATION_FAILURE` timeout before executing tests (`16m13s`).
  - `compact` installed cleanly and passed tests #2–#23 (`22/23` completed, including `cashierCanAddStockedItemCompleteCashBillAndViewReceipt`), with only `dashboardUnknownBarcodeCanBeSoldAndCompletedLater:452` failing because `New scanned item` in `SellTab` after `Resolve barcode` sits below the compact fold, and test #24 (`ownerCanCompleteTheWalkthroughDailyShopJourney`) reaching the 90m runner timeout because `UiObject.exists()` in `dismissSystemAnrDialogs()` waited UIAutomator's default 10-second selector timeout on every clean screen check (~22 minutes total overhead across 25 tests).
- Fixes applied:
  - Replaced `UiObject`/`UiSelector.exists()` in `dismissSystemAnrDialogs()` with instant `UiDevice.findObject(By.textContains / By.text(Pattern))` snapshot queries (~10ms when no dialog is present).
  - Scrolled `sell-scroll` to `"New scanned item"` and called `.performScrollTo()` before asserting display at the end of `dashboardUnknownBarcodeCanBeSoldAndCompletedLater`.
- Pending green CI across both `compact` and `standard` plus final screenshot inspection before `UI-140` sign-off.


### Fourteenth update — Stage A green across compact and standard profiles; UI-140 screen contracts frozen
- CI run `46764244266` on `main` (`9d321f05da99c2cfa36e432de79eb4178148689f`) completed with `success` across both emulator matrix profiles:
  - `Build and test V3 (compact)` (`900x1600`, `440 dpi`, `font_scale=1.3`): `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `compileDebugAndroidTestKotlin`, and `25/25` `connectedDebugAndroidTest` passed (`2389.366s`, `0` failures/errors/skipped), exporting `47/47` valid PNG screenshots.
  - `Build and test V3 (standard)`: all static checks and `25/25` `connectedDebugAndroidTest` journeys passed (`2625.672s`, `0` failures/errors/skipped), exporting `47/47` valid PNG screenshots.
- Downloaded and visually inspected exported `compact` and `standard` screenshots from run `46764244266`, confirming zero ANR dialogs, current rendered frames, and unclipped bottom-navigation `"Udhaar"` labels at `1.3x` font scale.
- Updated `docs/REBUILD_V3_UI_CHECKLIST.md` (`UI-130`–`UI-132`, `UI-134`, `UI-136`, `UI-137`, `UI-140`, `WL-060`, `WL-063`, `WL-064` complete with `UI-135` live hardware TalkBack and Stage B/hardware tasks explicitly open) and `docs/REBUILD_V3_UI_REVIEW.md`.
- Ready to begin Stage B (`BE-001`..`BE-010`: domain/paise/costing policies, Room schema + migrations, repositories, process-death cart recovery, encrypted backup, and verified state integration) on approval.


### Fifteenth update — Stage B local-first Room, domain policies, cart recovery, and security implementation (pending CI)
- Aligned implementation choices before execution: Stage B local-first data layer (`BE-001`..`BE-010`) inside clean `:app` layers with hardware/cloud integrations kept behind interfaces; clean empty Room DB for real shop launches retaining seeded `RetailMockStore` fixture mode for existing `UI-140` regression tests; passphrase-derived `AES-256-GCM` (`PBKDF2WithHmacSHA256`) `.rpos` SAF backups with integrity/schema checks; standard Room SQLite (`allowBackup="false"`); opt-in App Lock toggled from Profile backed by salted PBKDF2 PIN hash and `BiometricPrompt` device-credential fallback.
- Changes implemented:
  - Build setup (`build.gradle.kts`, `app/build.gradle.kts`): added KSP `2.2.10-2.0.2`, Kotlin serialization `1.9.0`, Room `2.8.5` (`room-runtime`, `room-ktx`, `room-compiler`, `room-testing`, schema export to `app/schemas`), and `androidx.biometric:biometric:1.1.0`.
  - Pure-Kotlin domain (`com.retailpos.app.domain`): implemented `RetailMoney`, `RetailUnits`, `RetailCosting`, `RetailTime`, and JVM unit tests (`DomainPoliciesTest`) verifying rounding, unit precision, moving-average costing, discount allocation, return margin reversal, and zero Android/Compose imports.
  - Room database (`com.retailpos.app.database`): created `RetailPosDatabase` (`v1`, `exportSchema = true`) with normalized entities (`shop_profile`, `products`, `product_barcodes`, `stock_movements`, `customers`, `customer_ledger_entries`, `sale_bills`, `sale_bill_lines`, `returns`, `expenses`, `active_cart_lines`, `active_cart_meta`).
  - Security & backup (`com.retailpos.app.security`, `RoomBackupManager`, `SecurityAndBackupUi`): implemented `PinHasher`, `BiometricUnlockHelper`, `BackupCryptoCodec` (with AAD header verification and referential checks), atomic DB snapshot export/restore with rollback safety, and `PinAndBackupTest` JVM crypto/tamper tests.
  - Store contract & UI wiring (`RetailStoreContract`, `RoomRetailStore`, `RetailStoreProvider`, `RetailPosApp`, `MainActivity`, `MainTabs`, `PrototypePages`): wired real Room persistence, idempotent checkout tokens, `WL-028` active cart persistence across restarts, multi-barcode aliases, pending-item cost backfill, period epoch filtering, App Lock gate/dialog, and SAF `.rpos` backup/restore dialogs while keeping `RetailMockStore` behind `RetailStoreProvider.testOverrideMode` for `RetailPosJourneyTest`.
  - Verification (`RoomPersistenceAndSecurityTest`): added schema v1 `MigrationTestHelper`, cart restart/idempotent checkout, pending backfill/moving-average/Udhaar/return reconciliation, backup corruption/wrong-passphrase rollback, and real `ActivityScenario<MainActivity>` end-to-end restart tests.
- Pending green CI across `compact` and `standard` before completing `BE-001`..`BE-010` / `WL-028` checklist sign-off.


### Sixteenth update — CameraX + ML Kit OCR, Emerald & Saffron UI, and Local Share/Print/Contacts Chunk
- **UI Vibe & Design Upgrade (`ui-ux-pro-max-skill`):**
  - Updated `Theme.kt`, `RetailComponents.kt`, and `RetailPosApp.kt` to an **Emerald & Saffron POS** palette (`#047857` primary, `#C2410C` saffron CTA, `#F3FAF7` canvas, `1.dp` `#CCE6DB` card borders, `Icons.Rounded.*` vector icons).
- **CameraX + ML Kit Barcode & Product OCR (`104b872`, CI `46889963449` green on `standard` & `compact`):**
  - Added CameraX `1.4.2`, ML Kit Barcode Scanning `17.3.0`, and ML Kit Text Recognition `16.0.1`.
  - Implemented `CameraScanEngine.kt` (`LiveBarcodeScannerCard` with 1.5s duplicate cooldown, torch toggle, beep/haptic; `LiveProductCaptureCard` for pack OCR) and `ProductOcrParser.kt` + `ProductOcrParserTest.kt`.
- **Local Android Share, Print & Contacts Chunk (built & verified locally with JDK 17 + Android SDK + Gradle 8.13):**
  - Implemented `ShareAndContacts.kt` (`BillShareFormatter`, `WhatsAppShareHelper`, `PickContactButton` for Checkout Udhaar & Add Customer) and `ReceiptPrintHelper.kt` (`PrintManager` + `PrintedPdfDocument` receipt printing/PDF export).
  - Wired confirmation dialogs for `"Share on WhatsApp"` and `"Send WhatsApp reminder"` in `PrototypePages.kt`, updated `RetailPosJourneyTest.kt`, and added `ShareAndContactsTest.kt`.
  - Verified locally: `:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:lintDebug`, and `:app:compileDebugAndroidTestKotlin` all passed (`BUILD SUCCESSFUL`).


### Seventeenth update — Supabase Multi-Device Auth, Equal-Access Family Invites & Append-Only Sync (Verified Locally)
- **Supabase SQL & RLS (`supabase/migrations/001_retailpos_multi_device.sql`):**
  - Created normalized Postgres tables (`shops`, `shop_members`, `shop_invites`, `products`, `product_barcodes`, append-only `stock_movements`, `customers`, append-only `customer_ledger_entries`, `sale_bills`, `sale_bill_lines`, `returns`, `expenses`), Row-Level Security (`is_shop_member`), and RPCs (`create_shop_and_join`, `create_shop_invite`, `join_shop_by_code`, `revoke_shop_invite`) with equal access for family operators.
- **Room v1 → v2 Outbox & BuildConfig:**
  - Added `SyncOutboxEntity`, `SyncStateEntity`, `SyncDao`, and `MIGRATION_1_2` in `RetailPosDatabase` (`CURRENT_SCHEMA_VERSION = 2`, schema `app/schemas/.../2.json`).
  - Enabled `buildConfig = true` in `app/build.gradle.kts` reading `SUPABASE_URL` and `SUPABASE_ANON_KEY` from `local.properties` / environment variables; added `INTERNET`, `ACCESS_NETWORK_STATE`, and `retailpos://auth/callback` intent-filter in `AndroidManifest.xml` + `MainActivity.onNewIntent`.
- **Supabase Auth & Sync Clients (`com.retailpos.app.cloud`):**
  - `SupabaseClient` & `HttpSupabaseTransport`: Phone OTP (`SMS` and `WhatsApp` channels via `/auth/v1/otp` & `/auth/v1/verify`), Google (Gmail) OAuth (`/auth/v1/authorize?provider=google` + `retailpos://auth/callback`), shop/invite RPCs, and PostgREST append-only upsert/pull.
  - `CloudSyncCoordinator` & `CloudAccountSyncCard` wired into `MorePage`.
- **Local Verification:** `:app:testDebugUnitTest` (including `SupabaseClientTest`), `:app:assembleDebug`, `:app:lintDebug`, and `:app:compileDebugAndroidTestKotlin` all passed locally (`BUILD SUCCESSFUL`).


### Eighteenth update — Outbox/Delta Sync Wiring, UPI QR Checkout, Family Join Onboarding, CSV Exports & 15-Day Trial (Verified Locally)
- **Room Outbox & Delta Sync Wiring:**
  - Added `hasMovement(id)` / `hasLedgerEntry(id)` to `RetailPosDaos.kt`, `SyncOutboxWriter.kt`, and `insertAndQueueMovement` / `insertAndQueueLedgerEntry` + `refreshFromStore()` in `RoomRetailStore.kt`.
  - Updated `CloudSyncCoordinator.syncNow()` with `applyRemoteDeltas(...)` to idempotently merge unseen remote `stock_movements` and `customer_ledger_entries` into Room transactions.
- **UPI Counter Checkout (`UpiPaymentHelper.kt`):**
  - Added `shopUpiVpa` to `RetailStoreContract` / `RoomRetailStore` / `RetailMockStore` and Settings UI.
  - Implemented pure-Kotlin `QrCodeMatrix` + `UpiQrCodeView` and `upi://pay` app launcher in `PaymentPage` (preserving `UI-140` prototype preview test assertions).
- **Family Onboarding & Subscription Display:**
  - Wired `JoinShopPage` (in real mode) directly to `CloudAccountSyncCard` for Phone/WhatsApp OTP or Google sign-in + 6-character invite code verification.
  - Updated trial defaults and UI copy to **15-day free trial (no money asked)** followed by **₹100/month** (Razorpay & multiple plans deferred until launch).
- **CSV Reports Export (`ReportCsvExporter.kt`):**
  - Added Sales Register, Stock Valuation, and Udhaar Ledger CSV exports (SAF Save + Share Sheet) in `ReportsTab`.
- **Verification:** `UpiAndExportTest` + full local Gradle suite (`:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:lintDebug`, `:app:compileDebugAndroidTestKotlin`) passed (`BUILD SUCCESSFUL`).
