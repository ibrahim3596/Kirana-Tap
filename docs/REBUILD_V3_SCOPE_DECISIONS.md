# RetailPOS V3 — Product Scope Freeze

**Repository:** `ibrahim3596/retailappgpt`  
**Working branch:** `rebuild/v3-foundation`  
**Decision date:** 30 November 2026  
**Status:** Product direction narrowed from the V2 audit and competitor reference review. This document supersedes the earlier V3 feature-inventory recommendations wherever they conflict.

## 1. Product direction

Build a fast, offline-first shop-management app for a single shop owner. It should make the daily loop effortless:

**Add products → Sell → Track stock → Collect Udhaar → Understand profit.**

The product is not an ERP. Do not add modules just because they exist in the old code or in a competitor's app. Make the retained workflows complete and dependable.

## 2. Confirmed removals

The following are out of V3 scope. Remove their screens, navigation, settings, data-entry fields, calculations, reports and unused domain models rather than merely hiding menu items.

| Area | Decision |
|---|---|
| GST and tax | **REMOVE COMPLETELY.** No GST modes, tax rates, HSN fields, tax calculations, tax line items, tax reports or tax-specific receipt content. |
| Expiry and batch management | **REMOVE.** No expiry dates, batch/lot records, FEFO allocation or expiry alerts. |
| Suppliers and purchasing | **REMOVE.** No supplier directory, supplier ledgers, purchase invoices, supplier payables, purchase returns or supplier workflows. |
| Staff and coworker access | **REMOVE.** No staff invitations, joining codes, roles, cashier switching, staff PINs or staff activity screens. This is a single-user app. |
| In-checkout price editing | **REMOVE from the billing flow.** Do not let a cashier alter a product's master selling price while preparing a bill. |

Do not retain dormant GST/tax logic as a hidden toggle. The active product has no GST/tax feature.

## 3. Retained product scope

### A. Sell / billing

**Keep and make this the fastest workflow in the app.**

- Search by product name, SKU and barcode.
- Scan a barcode using the camera and add the matched product to the current bill.
- Add products manually when no barcode exists.
- Support count items and loose quantities (for example, kg, g, litre and ml).
- Edit quantity, remove a line, and review the bill before collecting payment.
- Support cash, UPI/payment handoff and customer Udhaar. Card recording can remain a later optional payment method.
- Record cash tendered and calculate change.
- Generate a receipt from the saved sale; sharing/reprinting must never post the sale again.
- Persist the active cart and recover safely after app/process interruption.
- Prevent duplicate checkout when the user retries after a slow or interrupted operation.
- Keep discounts only as a clearly separate, simple bill function; never represent a discount as a tax adjustment.

**Selling-price policy:** the product's master selling price is edited in Product details / Product settings. The Sell screen uses that saved price. A price change must apply to future bills and must not rewrite historical sale lines. Do not add a per-line price override to the billing screen.

### B. Product catalogue

**Keep.** This is the source of truth for what the shop sells.

- Create, edit, archive and search products.
- Product name, brand, optional variant/size, SKU and barcode.
- Support multiple barcodes/aliases for the same product where useful.
- Products without barcodes must be fully supported.
- Selling unit and unit-aware quantity entry for loose goods.
- MRP where relevant, master selling price and purchase/unit cost.
- Current stock quantity and low-stock threshold.
- Optional product photo.
- Selling price and purchase cost are managed from product details or stock-receive flow, not from the checkout line.
- No GST, tax or HSN fields.

### C. Intelligent product capture

**Keep. This must be a standout capability, not a fragile demo.**

The capture flow should reduce the work of setting up a product:

1. Scan a barcode and resolve an exact local product match first.
2. If it is unknown, capture the package with the camera.
3. Use OCR and image signals to suggest product name, brand, variant/pack size and other readable attributes.
4. Show the evidence and proposed values in a review screen.
5. Let the owner correct the fields before saving.
6. Save the product and barcode together, and return the saved product directly to the active bill when capture was started from Sell.

Quality requirements:
- Never turn a QR payment/link payload into a product barcode.
- Never invent a product identity, price, quantity or pack size.
- Never silently overwrite the shop's selling price, cost or stock with a catalogue/vision guess.
- Prefer exact local barcode matches over external suggestions.
- Detect likely duplicates and offer the existing product instead of creating another.
- Handle poor lighting, glare, angled packs, damaged labels, regional packaging and low-confidence OCR gracefully.
- Keep a manual entry path available at every point.
- Use a clear review-and-correct loop; uncertain recognition must never be auto-saved.
- Build a physical-device test set covering common Indian packaged goods and varied camera conditions before calling capture release-ready.

Barcode lookup is the dependable baseline. OCR/image enrichment improves the setup experience but must not block ordinary billing or offline use.

### D. Stock

**Keep simple stock control; remove expiry complexity.**

- Show on-hand quantity for each product.
- Show healthy, low-stock and out-of-stock states.
- Decrease stock atomically when a sale is completed.
- Add stock using a straightforward stock-receive form: product, quantity received and total/unit cost.
- Allow a manual stock count/adjustment with a reason.
- Keep a movement history for sale, stock received, adjustment, damage/loss and return.
- Provide low-stock filtering and a simple shopping/reminder list if it can be built without supplier purchasing.

Do not implement batches, lot numbers, expiry dates, FEFO or expiry alerts.

**Cost and profit integrity:** because supplier purchasing is removed, the owner must still be able to record the cost paid for newly received stock. Use a documented moving-average unit cost (or another explicitly tested single costing policy), update it on stock receipt, and snapshot the applicable unit cost on each sale line. Returns must reverse the original sale's cost effect. Missing historical cost must be labelled unknown, never silently treated as zero.

### E. Customers / Udhaar

**Retain customer credit tracking.** The supplier removal does not remove customer Khata.

- Create and search customer profiles using name and phone number.
- Attach a customer to a credit sale; cash sales can remain customer-optional.
- Show each customer's outstanding balance and transaction history.
- Record partial or full payments received.
- Derive the balance from ledger entries; do not let the user arbitrarily overwrite the balance.
- Support a one-tap WhatsApp reminder/share handoff, with the owner reviewing/sending the message.
- Returns on credit sales must reverse the correct customer balance.

Keep this focused on customer receivables. There is no supplier ledger or supplier payable module.

### F. Suppliers / purchasing

**Remove completely.** This section is retained here only to make the removal explicit. Stock receiving is a direct inventory action, not a purchase-invoice or supplier workflow.

### G. Returns / refunds

**Keep.**

- Find an original sale by receipt/transaction, date or customer.
- Select one or more original sale lines and return a partial or full quantity.
- Reject quantities that exceed the unreturned quantity.
- Require a return reason.
- Record the refund method and amount.
- Restore eligible stock and reverse customer Udhaar where applicable.
- Keep a return receipt/history and preserve the original sale; never silently edit a posted sale.

### H. Expenses / reports / profit

**Keep and make this excellent.** The owner should understand the shop without doing calculations manually.

- Record a shop expense with amount, category, date, payment method and note.
- Show today's sales, bill count, items sold and payment-method breakdown.
- Show sales and profit by day and by individual bill.
- Show top-selling products by quantity and sales value, with the profit contribution where cost data exists.
- Show customer Udhaar outstanding.
- Show low-stock products and stock value only where cost data is known.
- Show gross profit from sale-line cost snapshots.
- Show operating result after recorded expenses, clearly separated from gross profit.
- Support date-range/month views and a simple day-end summary.
- Keep every report reconciled to saved sales, returns, payments, stock movements and expenses.

Profit definitions must be visible and consistent. Use return-adjusted sales and cost. Mark incomplete cost coverage as unknown/partial; do not turn missing purchase cost into a fake high margin.

### I. Single-user security

**Remove staff management and all multi-user concepts.**

- One owner profile for one shop on the device.
- No staff roles, employee invitations, joining codes, cashier switching or role-based screens.
- Retain a simple owner-level app lock (PIN/device authentication) and safe session handling where appropriate.
- Do not build staff audit trails. Keep ordinary transaction history and timestamps for business records.

### J. Store identity, offline use and backup

**Keep.**

- Keep the existing product/app name unless a separate naming decision is made.
- Keep the shop/store name in the owner profile and show it on the home screen and receipts.
- Keep the app local-first: billing, product lookup, stock, customer ledger and reports must work without internet.
- Keep reliable encrypted backup and restore with integrity checks and a safe rollback path.
- Do not enable unencrypted Android OS backup for the POS database.
- Do not add cloud sync, multi-device or multi-store support to the first release.

## 4. Competitor reference: Vittakosh

The supplied screenshots are treated as workflow references, not as assets or a design to copy. They show:

- Barcode-based billing, a manual/loose-item path and cash/online/Udhaar collection.
- A sales screen with daily totals, profit, day-by-day sales and per-bill details.
- Customer Udhaar balances, transaction details and WhatsApp reminders.
- Stock-on-hand cards, low-stock indication and a quick stock-receive form.
- An online storefront with product search, loose/kg items, pickup and delivery.
- Staff joining by code.
- Best-selling product rankings.
- A multi-language onboarding screen.

V3 decisions from that comparison:
- Retain and improve billing, profit reporting, Udhaar, stock receiving and best-seller reporting.
- Do not build staff joining or staff roles.
- Do not copy the competitor's brand, logo, illustrations, screen composition, wording or assets. Create a distinct visual identity and interaction design.
- The online storefront and delivery-order workflow are **not approved for the first V3 release**. Revisit only after the offline shop-owner workflows are stable.
- Design strings so additional Indian-language translations can be added, but choose the actual launch languages as a separate release decision.

The owner also supplied this walkthrough URL: https://youtu.be/fVDVS6IfO1A. Direct retrieval did not expose its video/transcript in this review, so no claim is made that the video itself was watched. The competitor notes above are grounded in the supplied screenshots and the public app listing.

## 5. Simplified app navigation

Use a single-user, shop-owner-first information architecture:

1. **Home** — today's sales/profit, low stock, recent bills and amount customers owe.
2. **Sell** — search/scan, cart, payment and receipt; make this the primary action.
3. **Products** — catalogue, product settings, selling price/cost and intelligent capture.
4. **Stock** — on-hand, stock receive, manual adjustment and movement history.
5. **Customers** — Udhaar balances, payment collection and statements.
6. **Reports** — sales, profit, best sellers and expenses.
7. **Settings** — shop name, owner lock, receipt preferences, backup/restore.

Navigation may be simplified further after usability testing. Do not recreate the competitor's exact three-tab or screen layout.

## 6. Architecture and data rules

- Kotlin + Jetpack Compose, one Activity and a clear navigation graph.
- Compose screens must not call DAOs directly.
- Use ViewModels/use cases and repository interfaces for business operations.
- Local Room database is the operational source of truth for the first release.
- Store money as integer paise at business boundaries with one rounding policy.
- Snapshot sale-line name, unit, quantity, selling price, discount and cost at the time of posting. Historical bills/reports must not change when the catalogue price changes.
- Sale, payment, stock movement, customer ledger and return effects must commit atomically.
- Checkout and recovery must be idempotent.
- Export Room schemas and test supported migrations/backups.
- Keep camera, barcode/OCR, speech and backup behind platform interfaces.
- Do not carry forward V2's large MainActivity orchestration, direct UI-to-DAO calls, hard-coded store IDs, Double-based money, stale backup schema constant or obsolete compatibility wrappers without audit.
- Do not revive the legacy Supabase/cloud-sync stack for this single-device milestone.

## 7. Build order

### Phase 0 — product and data contract
- Freeze this scope.
- Inventory retained V2 business rules and identify code to reuse only after tests.
- Define the single-user data model, stock costing policy, sales/return snapshots and acceptance tests.
- Remove GST/tax, expiry/batch, supplier and staff concepts from the V3 target model.

### Phase 1 — clean foundation
- Establish a reproducible Gradle build, one Activity, navigation, design system, local database and owner profile.
- Add encrypted backup foundations and app-lock boundary.
- Produce a clean debug build.

### Phase 2 — core shop loop
- Product catalogue and master-price editing.
- Fast manual/barcode Sell flow, checkout, receipt and cart recovery.
- Stock receive/adjust and movement ledger.
- Customer Udhaar and payment collection.
- Returns and refund reversal.

### Phase 3 — differentiators
- Intelligent capture with evidence/review/correction and physical-device test coverage.
- Accurate sales/profit dashboard, per-bill profit, best sellers and expenses.
- Low-stock insights and reliable backup/restore.
- Localization plumbing and language selection after product validation.

### Phase 4 — release verification
- Clean build from a fresh checkout.
- Unit and database integration tests.
- Sale/return/payment/stock/Khata reconciliation tests.
- Offline, process-death, backup/restore and corruption-recovery tests.
- Physical-device barcode/OCR/camera tests under varied shop lighting.
- Accessibility, privacy, performance and release-signing checks.
- Record acceptance evidence before calling the app release-ready.

## 8. Release acceptance gates

V3 is not ready until:
- A single owner can set up the shop and start billing without staff setup.
- A product can be found by name or barcode, or created manually.
- Unknown product capture has a safe review/correction path and avoids duplicate products.
- Selling-price changes are managed outside checkout and do not alter historical bills.
- No GST/tax fields or calculations remain in the active product.
- Stock counts reconcile to sales, receives, adjustments and returns without batch/expiry machinery.
- Customer balances reconcile to credit sales, payments and returns.
- Profit reports use sale-time cost snapshots and clearly disclose missing cost coverage.
- Expenses are separated from gross profit and operating result.
- Core workflows work offline and survive process interruption.
- Encrypted backup/restore is tested end-to-end.
