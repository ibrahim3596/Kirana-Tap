# RetailPOS V3

RetailPOS is an Android shop-management app for a shop owner, with a code-based path for trusted partners or colleagues to join the same shop. The UI is being rebuilt around the walkthrough-led daily loop:

**Set up shop → Stock barcode/loose items → Make Bill → Complete Pending Items → My Sales / Best Items.**

## Current milestone: UI-first rebuild

The `rebuild/v3-foundation` branch is the V3 working line. The V2 Android source implementation has been removed from this branch so the new UI can be built cleanly. Earlier V2 branches and Git history remain available as references.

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

The GitHub Actions workflow installs Gradle 8.13 and runs the V3 debug APK build, JVM unit tests, lint and Compose Android UI journeys on pushes to `rebuild/v3-foundation`. The UI suite runs at compact width with enlarged text and again at the standard emulator size. Screenshots are uploaded as the `retailpos-v3-ui-screenshots` artifact; the APK is uploaded as `retailpos-v3-ui-debug-apk`.

A Gradle wrapper is not yet committed. Use the workflow or a local Gradle 8.13 installation until wrapper generation is completed.

## Development rules

1. Keep `main` untouched.
2. Keep V2 reference branches/history intact.
3. Complete and review the UI before production database/domain work.
4. Keep UI mock data isolated from production data.
5. Never present simulated payment, backup, camera recognition or WhatsApp actions as completed real operations.
6. Do not reintroduce removed features without an explicit scope decision.
