# RetailPOS V3

RetailPOS is an Android app for a single shop owner. The first release is designed around a simple daily loop:

**Add products → Sell → Track stock → Collect Udhaar → Understand profit.**

## Current milestone: UI-first rebuild

The `rebuild/v3-foundation` branch is the V3 working line. The V2 Android source implementation has been removed from this branch so the new UI can be built cleanly. Earlier V2 branches and Git history remain available as references.

The current UI prototype uses seeded, in-memory data. It is not a production POS yet: no sale, collection, stock change, expense, receipt or shop setting is persisted. Camera/OCR, UPI, WhatsApp and backup actions are previews until connected and tested.

## Product scope

**Included:** fast barcode/name billing, product catalogue, intelligent product-capture review, simple stock, customer Udhaar, returns, expenses, sales/profit reports, shop identity, offline-first operation and encrypted local backup.

**Removed:** GST/tax, HSN, expiry/batches/FEFO, suppliers/purchasing, staff accounts/roles, multi-store, cloud sync and editing a product's master selling price from inside checkout.

See:
- `docs/REBUILD_V3_SCOPE_DECISIONS.md`
- `docs/REBUILD_V3_PLAN.md`
- `docs/REBUILD_V3_UI_FIRST_PLAN.md`
- `docs/REBUILD_V3_UI_CHECKLIST.md`

## UI navigation

- Home
- Sell
- Products
- Stock
- Customers
- Reports
- Settings and owner tools

The prototype is built with Kotlin and Jetpack Compose. The local domain/database layer will be implemented only after the UI is complete and reviewed.

## Build

The GitHub Actions workflow installs Gradle 8.13 and runs the V3 debug APK build, unit-test task and lint on pushes to `rebuild/v3-foundation`.

A Gradle wrapper is not yet committed. Use the workflow or a local Gradle 8.13 installation until wrapper generation is completed.

## Development rules

1. Keep `main` untouched.
2. Keep V2 reference branches/history intact.
3. Complete and review the UI before production database/domain work.
4. Keep UI mock data isolated from production data.
5. Never present simulated payment, backup, camera recognition or WhatsApp actions as completed real operations.
6. Do not reintroduce removed features without an explicit scope decision.
