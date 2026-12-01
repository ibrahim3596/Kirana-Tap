# RetailPOS V3

RetailPOS is an Android shop-management app for a shop owner, with a code-based path for trusted partners or colleagues to join the same shop. The UI is being rebuilt around the walkthrough-led daily loop:

**Set up shop → Stock barcode/loose items → Make Bill → Complete Pending Items → My Sales / Best Items.**

## Current milestone: UI-first rebuild

The `rebuild/v3-foundation` branch is the V3 development line and `main` is the delivery branch. The active V3 tree is a clean UI-first rebuild; the earlier V2 implementation remains available in the preserved Git history and reference branches.

The current UI prototype uses seeded, in-memory data. It is not a production POS yet: no sale, collection, stock change, expense, receipt or shop setting is persisted. Camera/barcode scanning, UPI, WhatsApp, PIN security, shop invitations, multi-device sync and backup actions are previews until connected and tested. The 30-day trial and monthly/annual plans are placeholder UI only; pricing and subscription billing are not live.

## Product scope

**Included:** mobile/PIN onboarding UI, tutorial, Set Up Shop/Join a Shop, barcode and loose stock entry, unknown-barcode quick sale, Pending Items completion, customer Udhaar by mobile, My Sales, Best Items, language/trial/profile UI, returns, expenses and cost-aware reporting.

**Removed:** GST/tax, HSN, expiry/batches/FEFO, supplier invoice/ledger workflows, complex staff roles, multi-store and editing a product's master selling price from inside checkout. Shared-shop sync is required for real multi-device use but is not connected in this UI prototype.

See:
- `docs/REBUILD_V3_SCOPE_DECISIONS.md`
- `docs/REBUILD_V3_PLAN.md`
- `docs/REBUILD_V3_UI_FIRST_PLAN.md`
- `docs/REBUILD_V3_UI_CHECKLIST.md`

## UI navigation

- Dashboard
- Make Bill
- Stock Barcode Items / Stock Loose Items
- Pending Items
- My Sales
- Best Items
- Profile

The prototype is built with Kotlin and Jetpack Compose. The local domain/database layer will be implemented only after the UI is complete and reviewed.

## Build

The GitHub Actions workflow installs Gradle 8.13 and runs the V3 debug APK build, JVM unit tests, lint and Compose Android UI journeys on pushes to `rebuild/v3-foundation` and `main`. The UI suite runs at compact width with enlarged text and again at the standard emulator size. Screenshots are uploaded as the `retailpos-v3-ui-screenshots` artifact; the APK is uploaded as `retailpos-v3-ui-debug-apk`.

A Gradle wrapper is not yet committed. Use the workflow or a local Gradle 8.13 installation until wrapper generation is completed.

## Development rules

1. Develop and test on `rebuild/v3-foundation`.
2. Promote verified V3 snapshots to `main` with an ancestry-preserving merge commit; never force-push or rewrite branch history.
3. Keep V2 reference branches and commits intact.
4. Complete and review the UI before production database/domain work.
5. Keep UI mock data isolated from production data.
6. Never present simulated payment, backup, camera recognition or WhatsApp actions as completed real operations.
7. Do not reintroduce removed features without an explicit scope decision.
