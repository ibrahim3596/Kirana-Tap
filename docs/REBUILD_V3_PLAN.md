# RetailPOS V3 — Rebuild Plan

**Repository:** `ibrahim3596/retailappgpt`  
**Working branch:** `rebuild/v3-foundation`  
**Base:** `retailpos-v2-ui-latest` at `423458b0cdfd72f2e2eb7b74557290feb20c4b32`  
**Status:** Product scope frozen; implementation has not started.

The authoritative feature decisions are in [REBUILD_V3_SCOPE_DECISIONS.md](./REBUILD_V3_SCOPE_DECISIONS.md). This plan must stay aligned with that scope.

## 1. Product objective

Rebuild the Android app from a clean foundation as a **single-user, offline-first shop-management app** for one shop owner.

The daily product loop is:

**Add products → Sell → Track stock → Collect Udhaar → Understand profit.**

The priority is speed and reliability at a real shop counter. The app should feel simple to a shop owner who does not want to operate an ERP.

## 2. Scope boundaries

### Build

- Fast billing with name/SKU/barcode lookup, camera scan, loose quantities, cash and UPI handoff, and customer Udhaar.
- Product catalogue with master selling price, purchase cost, units, SKU, barcode and optional images.
- Intelligent product capture with barcode resolution, OCR/image suggestions, evidence, human review and correction.
- Simple stock counts, stock receive, manual adjustments, low-stock state and movement history.
- Customer profiles, Khata/receivables, payment collection and WhatsApp share/reminder handoff.
- Full/partial returns, refunds, stock restoration and customer-ledger reversal.
- Expenses, daily and per-bill sales/profit, best sellers and clear day-end reporting.
- Shop name, receipt preferences, owner-level app lock, offline data and encrypted backup/restore.

### Explicitly out of scope

- GST, tax, HSN and all tax calculation/reporting/receipt logic.
- Expiry dates, batches/lots, FEFO and expiry alerts.
- Suppliers, purchase invoices, supplier ledgers/payables and supplier returns.
- Staff accounts, roles, coworker invitations/joining codes and cashier switching.
- Editing master selling price inside the checkout/cart flow.
- Online storefront, customer delivery ordering, multi-device cloud sync and multi-store operations in the first release.

Stock can still be received without a supplier module. The owner enters the product, quantity and stock cost directly. Cost data is retained so profit can be calculated honestly.

## 3. Architecture target

Use Kotlin and Jetpack Compose with one Activity and a clean navigation graph. Establish boundaries without splitting every class into a module.

Suggested structure:

```
:app
:core:common
:core:model
:core:domain
:core:data
:core:database
:core:platform
:core:designsystem
:feature:home
:feature:sell
:feature:catalog
:feature:capture
:feature:inventory
:feature:customers
:feature:returns
:feature:reports
:feature:settings
```

Responsibilities:

- **app:** startup, one Activity, navigation, owner/shop context and dependency wiring.
- **core:domain:** use cases, validation, stock costing, sale/return/payment rules and repository interfaces. No Android/Compose dependencies.
- **core:model:** typed models and identifiers; money represented in integer paise.
- **core:data:** repository implementations, mapping and transaction orchestration.
- **core:database:** Room entities, DAOs, migrations and exported schemas.
- **core:platform:** camera, barcode/OCR, speech and encrypted backup adapters behind interfaces.
- **core:designsystem:** semantic colors, typography, spacing, reusable controls and accessibility.
- **feature modules:** focused screens, ViewModels and navigation routes.

A Compose screen must not call a DAO or mutate financial/stock state directly. All writes go through use cases/repositories and database transactions.

**Backend decision:** The selected V2 UI branch does not contain a backend. The older `main` branch has a separate legacy server, but it is not part of this rebuild baseline. Do not assume an active API contract or reintroduce Supabase/cloud sync. The first V3 milestone is local-first on one device; any future cloud backend is a separate product and architecture decision.

## 4. Core UX

### Primary navigation

- **Home:** today's sales/profit, low-stock products, recent bills and outstanding customer Udhaar.
- **Sell:** search/scan, cart, payment and receipt. This is the primary action.
- **Products:** catalogue, product details, master selling-price/cost editing and intelligent capture.
- **Stock:** on-hand, receive stock, adjust stock and movement history.
- **Customers:** Udhaar balances, payment collection and statements.
- **Reports:** sales, profit, best sellers and expenses.
- **Settings:** shop name, owner lock, receipt preferences and backup/restore.

Keep screens task-focused, thumb-friendly and legible on low-cost Android devices. Use high-contrast controls, limited typing, clear offline/error states and predictable back behaviour. Do not recreate a competitor's exact screens, branding, illustrations or wording.

### Sell

`Find or scan → Add → Review → Collect → Receipt`

- Local product search must remain fast and available offline.
- The Sell flow uses the product's saved master selling price.
- Price edits happen in Product details/settings and apply only to future sales.
- Support loose quantities and clear unit labels.
- Cash, UPI handoff and customer Udhaar are first-class payment paths.
- Do not show tax/GST rows or tax modes.
- A payment handoff is not a confirmed UPI payment unless a real provider callback/reference is available.
- Receipt generation and sharing are separate from checkout posting.

### Intelligent capture

Treat product capture as a first-class product capability:

- Exact local barcode match has priority.
- Reject QR/payment/link content as a product identity.
- OCR/image signals may suggest name, brand, variant and pack size, but must expose uncertainty.
- Owner reviews and corrects suggestions before save.
- Preserve owner-entered selling price, cost and stock.
- Detect duplicates and open the existing product where appropriate.
- When opened from Sell, return the successfully saved product to the active cart.
- Validate on physical devices with common Indian packaging, low light, glare and angled labels.
- Manual product creation always remains available.

## 5. Data integrity rules

- Use integer paise and one documented rounding policy.
- Store the product's master selling price and current unit cost separately.
- Since detailed supplier purchasing and batches are out of scope, use one explicit product-level costing policy (prefer moving-average cost updated by direct stock receipt).
- Snapshot product name, unit, quantity, selling price, discount and unit cost on each sale line.
- A later product price/cost change must never rewrite an old sale or receipt.
- A sale, payment, stock movement and customer ledger entry commit atomically.
- Returns reference the original sale lines and reverse the appropriate money, stock and customer-ledger effects.
- Checkout retries are idempotent.
- Missing historical cost is unknown/partial, not zero.
- Keep encrypted backup/restore versioning tied to one authoritative database schema version. Export Room schemas and test migrations/restore fixtures.
- No GST/tax or expiry/batch data model is required in the active V3 product.

## 6. Delivery strategy — UI first, backend second

The delivery sequence is intentionally UI-first. See [REBUILD_V3_UI_FIRST_PLAN.md](./REBUILD_V3_UI_FIRST_PLAN.md) for the complete screen inventory, mock-data approach and UI completion gate.

### Stage 1 — complete the UI with mock data

- Establish the Compose app shell, design system, navigation and in-memory mock state.
- Complete first-run shop setup, Home and the full Sell journey.
- Complete Products, product details/edit and intelligent product-capture review.
- Complete Stock receive/adjust/history and Customers/Udhaar/collection.
- Complete Returns/refunds, Reports/profit/best sellers/expenses and Settings.
- Add loading, empty, validation, error, confirmation and offline presentation states.
- Review all navigation and interactions on target phone sizes; record screenshots and sign-off.
- Keep camera/OCR, payments, WhatsApp and backup clearly simulated until their platform/data implementations exist.

**Gate:** Do not start production database/domain implementation until every listed screen exists, the end-to-end demo journey works, the UI is reviewed and the UI completion checklist is signed off.

### Stage 2 — implement the app backend/data layer

For the approved single-device offline-first release, "backend" means the local app data and business layer, not a hosted cloud server.

- Define domain models, integer-paise money, quantity and stock-costing policies.
- Build Room schema, migrations and transaction tests.
- Implement repositories and use cases for products and stock.
- Implement sales, payments, idempotent checkout, receipt snapshots and cart recovery.
- Implement customer Khata, collections and return/refund reversal.
- Implement expenses and reports with truthful cost-coverage handling.
- Implement encrypted backup/restore and owner-level app lock.
- Replace the UI mock provider with the real repository implementation without casually changing the frozen UI.
- Run offline, process-death, migration, financial reconciliation and physical-device verification.

A hosted server, Supabase, cloud sync, multi-device or multi-store is a separate later decision. Do not design the UI around an unapproved API.

## 7. Definition of done

V3 is ready only when:

- A single owner can initialize the shop without creating staff accounts.
- Product creation/editing and price changes work independently from checkout.
- The owner can bill by search, barcode or manual product selection.
- Unknown-product capture is reviewable, correctable and duplicate-safe.
- Sales, payments, stock movements, Udhaar and returns reconcile.
- Profit is calculated from sale-time cost snapshots and exposes incomplete cost coverage.
- Expenses are separated from gross profit and operating result.
- No GST/tax, expiry/batch, supplier or staff feature remains in the active app.
- Core operations remain available offline and recover after process interruption.
- Encrypted backup/restore has end-to-end evidence.
- The exact V3 commit builds and passes the agreed tests; do not claim a green build without that evidence.

## 8. Baseline caveats

The selected V2 UI baseline was not build-verified. The last recorded Android CI attempt for commit `423458b0cdfd72f2e2eb7b74557290feb20c4b32` failed during Kotlin compilation in `ProductReviewScreen.kt`; later test/lint/APK steps were skipped. The V2 handoff also records that wrapper/device verification was pending.

This environment can update the repository documents, but it does not have a local Android checkout/device with which to claim a V3 build or physical-device test. Implementation and verification must be reported only when actually completed.
