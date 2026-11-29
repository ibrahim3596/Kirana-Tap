# RetailPOS V3 — UI Completion Checklist

**Working branch:** `rebuild/v3-foundation`  
**Rule:** Complete in order. Do not start the production data/backend stage until every UI acceptance item is checked and the UI is reviewed.

This checklist is the execution tracker. Update it in the same commit as each completed UI slice. A task is complete only when its screen, interaction, navigation and relevant states are implemented—not when a placeholder has merely been added.

## 0. Repository reset and UI-stage foundation

- [ ] UI-001 — Verify V3 branch head and keep `main` untouched.
- [ ] UI-002 — Remove old V2 Android Activities and the V2 screen/navigation implementation from the V3 branch.
- [ ] UI-003 — Remove old V2 DAO/entities/Room/migration, staff, supplier/purchase, tax/GST, expiry/batch and legacy payment implementation from the active V3 tree.
- [ ] UI-004 — Remove obsolete V2 Android tests from the active tree; retain V2 branch history as the reference.
- [ ] UI-005 — Remove temporary CI marker files and obsolete V2-only workflow from this branch.
- [ ] UI-006 — Remove superseded V2 progress/handoff/spec documents from active docs; retain only the current V3 product and engineering plans.
- [ ] UI-007 — Replace project README and Gradle dependencies with the minimal V3 UI-stage setup.
- [ ] UI-008 — Establish V3 build verification on this branch and resolve compile/lint failures.
- [ ] UI-009 — Confirm the single-Activity launcher starts without staff gate or old database initialization.

## 1. Design system and app shell

- [ ] UI-010 — Finalise brand palette, semantic colors, typography, spacing, corner radius and elevation.
- [ ] UI-011 — Build reusable buttons, text fields, search, cards, status tags, list rows, dialogs and empty states.
- [ ] UI-012 — Build responsive screen headers and owner-focused navigation.
- [ ] UI-013 — Add back navigation and overlay/sheet conventions for secondary screens.
- [ ] UI-014 — Add in-memory mock data provider with stable demo products, customers, bills, stock and expenses.
- [ ] UI-015 — Add prototype-only indicators and ensure no demo action is represented as a persisted operation.

## 2. First launch, shop setup and Home

- [ ] UI-020 — Welcome / first-run setup screen.
- [ ] UI-021 — Shop name and optional phone form with validation.
- [ ] UI-022 — Home dashboard with today's sales and bill count.
- [ ] UI-023 — Gross-profit card with visible demo/cost-coverage context.
- [ ] UI-024 — Outstanding customer Udhaar summary.
- [ ] UI-025 — Low-stock and out-of-stock attention.
- [ ] UI-026 — Recent bills and quick actions.
- [ ] UI-027 — Home empty state and populated state.

## 3. Sell / POS

- [ ] UI-030 — Fast product search by name, SKU and barcode.
- [ ] UI-031 — Product results with photo/icon, price, unit and stock.
- [ ] UI-032 — Cart add/remove and quantity controls.
- [ ] UI-033 — Loose quantity entry and clear unit labels.
- [ ] UI-034 — Saved master selling price shown read-only in checkout.
- [ ] UI-035 — Optional customer selection for Udhaar.
- [ ] UI-036 — Cash payment form and change calculation.
- [ ] UI-037 — UPI handoff preview with explicit not-connected state.
- [ ] UI-038 — Udhaar payment path with customer requirement.
- [ ] UI-039 — Checkout summary, validation and demo completion.
- [ ] UI-040 — Demo receipt details and share/reprint preview.
- [ ] UI-041 — Cart empty, insufficient-stock, invalid-input and recovery presentation.
- [ ] UI-042 — End-to-end Sell → payment → receipt demo journey.

## 4. Product catalogue

- [ ] UI-050 — Product list with search and stock indicator.
- [ ] UI-051 — Add product form.
- [ ] UI-052 — Edit product details.
- [ ] UI-053 — Master selling price and unit-cost editing only from Product details.
- [ ] UI-054 — SKU and optional barcode entry.
- [ ] UI-055 — Product units: piece, kg, g, litre and ml.
- [ ] UI-056 — MRP (optional), opening stock and low-stock threshold.
- [ ] UI-057 — Archive confirmation and product empty state.
- [ ] UI-058 — Prevent duplicate barcode in the UI prototype.

## 5. Intelligent product capture

- [ ] UI-060 — Capture entry point from Products.
- [ ] UI-061 — Capture entry point from unknown barcode in Sell.
- [ ] UI-062 — Camera preview placeholder and simulated recognition progress.
- [ ] UI-063 — Known-barcode sample flow.
- [ ] UI-064 — Unknown-barcode sample flow.
- [ ] UI-065 — Low-confidence OCR sample flow.
- [ ] UI-066 — Suggested name, brand, variant/pack and barcode review.
- [ ] UI-067 — Duplicate-product suggestion state.
- [ ] UI-068 — Manual correction before save.
- [ ] UI-069 — Save product and return it to Products or the active bill.
- [ ] UI-070 — Clear not-connected messaging for camera, barcode scanner and OCR.

## 6. Stock

- [ ] UI-080 — Stock summary cards: total, low and out of stock.
- [ ] UI-081 — Stock list search/filter.
- [ ] UI-082 — Product stock detail and movement history.
- [ ] UI-083 — Receive stock form with quantity and unit cost.
- [ ] UI-084 — Manual stock adjustment with increase/decrease.
- [ ] UI-085 — Require adjustment reason.
- [ ] UI-086 — Update in-memory stock and movement list in prototype.
- [ ] UI-087 — Prevent negative stock and invalid quantities.
- [ ] UI-088 — No supplier, batch, expiry or FEFO fields anywhere.

## 7. Customers / Udhaar

- [ ] UI-090 — Customer directory and name/phone search.
- [ ] UI-091 — Add customer form.
- [ ] UI-092 — Customer balance and ledger summary.
- [ ] UI-093 — Credit bill detail.
- [ ] UI-094 — Partial/full collection form.
- [ ] UI-095 — Update in-memory balance after collection.
- [ ] UI-096 — WhatsApp reminder preview with deliberate handoff boundary.
- [ ] UI-097 — Select customer in checkout for Udhaar.

## 8. Returns and refunds

- [ ] UI-100 — Search/select original bill.
- [ ] UI-101 — Show original bill lines and quantities.
- [ ] UI-102 — Select returned items and quantities.
- [ ] UI-103 — Require return reason.
- [ ] UI-104 — Refund method/amount preview.
- [ ] UI-105 — Return confirmation and receipt/history.
- [ ] UI-106 — Update mock stock and customer Udhaar state.
- [ ] UI-107 — Invalid/over-quantity return state.

## 9. Expenses and reports

- [ ] UI-110 — Reports overview with date-range affordance.
- [ ] UI-111 — Today's sales, bills, units and payment mix.
- [ ] UI-112 — Gross profit and cost-coverage state.
- [ ] UI-113 — Per-bill sales and profit detail.
- [ ] UI-114 — Best-selling products by units/value/profit.
- [ ] UI-115 — Expense entry and validation.
- [ ] UI-116 — Expense list and total.
- [ ] UI-117 — Gross profit clearly separated from operating result.
- [ ] UI-118 — Empty, unknown-cost and incomplete-data states.
- [ ] UI-119 — Report figures reconcile to the mock bills, returns and expenses.

## 10. Settings and owner tools

- [ ] UI-120 — Shop identity and receipt display settings.
- [ ] UI-121 — Owner app-lock screen/settings preview.
- [ ] UI-122 — Encrypted backup entry and confirmation state.
- [ ] UI-123 — Restore entry, file-selection preview and warning state.
- [ ] UI-124 — Help, privacy and app information.
- [ ] UI-125 — No staff, supplier, GST/tax, expiry or cloud-sync controls.

## 11. UI-wide quality and sign-off

- [ ] UI-130 — Test every visible button, field, tab, route and back action.
- [ ] UI-131 — Check small Android screen width and normal screen width.
- [ ] UI-132 — Check large text/font scaling and scroll behaviour.
- [ ] UI-133 — Consistent colors, typography, spacing, cards and interaction states.
- [ ] UI-134 — Loading, empty, error, validation, confirmation and offline states.
- [ ] UI-135 — Accessibility labels, contrast, focus order and touch target review.
- [ ] UI-136 — Capture screenshots of every completed screen and major state.
- [ ] UI-137 — Complete setup → capture/add product → sell → receipt → Udhaar → collect → stock → return → reports demo journey.
- [ ] UI-138 — Remove all dead buttons and placeholder navigation.
- [ ] UI-139 — Record final UI review notes and known limitations.
- [ ] UI-140 — UI sign-off: freeze the screen contracts before backend implementation.

## 12. Backend gate — do not start before UI-140

- [ ] BE-001 — Agree domain models and paise/quantity/costing policies.
- [ ] BE-002 — Define Room schema and migrations.
- [ ] BE-003 — Build product and stock repositories/use cases.
- [ ] BE-004 — Build sales, checkout, payment and receipt transaction flows.
- [ ] BE-005 — Build customer ledger and collections.
- [ ] BE-006 — Build returns/refunds and reversals.
- [ ] BE-007 — Build expenses and reconciled reporting.
- [ ] BE-008 — Build encrypted backup/restore and owner security.
- [ ] BE-009 — Replace the mock provider with production implementations.
- [ ] BE-010 — Offline, migration, process-death and financial reconciliation verification.
