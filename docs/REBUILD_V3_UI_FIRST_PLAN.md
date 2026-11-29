# RetailPOS V3 — UI-First Delivery Plan

**Repository:** `ibrahim3596/retailappgpt`  
**Branch:** `rebuild/v3-foundation`  
**Product scope:** See [REBUILD_V3_SCOPE_DECISIONS.md](./REBUILD_V3_SCOPE_DECISIONS.md)  
**Delivery order:** Complete and review the complete UI first; implement the application data/backend layer second.

## 1. Agreed delivery strategy

Do not build the database, repositories, server APIs or final business logic in parallel with the screen implementation.

First deliver a coherent, navigable, high-fidelity Android UI using seeded mock data and an in-memory prototype state. Finish the complete owner journey, review the screens as one product, and freeze the UI. Only then replace the mock data source with the real domain and persistence implementation.

The UI stage must not create the illusion that simulated operations are persisted or financially final. Clearly keep demo/prototype behaviour isolated from production operations.

### What "backend" means for this first release

The V3 core is offline-first for one shop. Its first backend stage means the app's **domain/business layer, Room database, repositories, transactions, migration and backup logic**. The walkthrough additionally requires a shared-shop experience across phones. Implement secure remote accounts, joining-code validation and data sync as a separate backend stage after local transactions are stable; do not claim that stage is complete in the UI prototype.

If a remote server is approved in a later product decision, design it as a separate integration after local workflows are stable. Do not make the UI depend on an assumed server API.

## 2. UI completion principles

- Design the app around one shop and an owner who can invite trusted members to join from other phones.
- Build one consistent design system before duplicating components across screens.
- Use realistic Indian retail examples, INR amounts, quantity units and product names.
- Make Sell the primary action and the fastest path through the app.
- Keep the UI calm, legible, high-contrast and usable on smaller Android phones.
- Prefer clear labels, sensible defaults, thumb-sized actions and minimal typing.
- The product should feel like a polished retail utility, not a generic admin dashboard.
- Create an original visual identity. Competitor screenshots are workflow references only; do not copy their branding, layouts, artwork or copy.
- Every visible action must work in the prototype or be explicitly marked as a not-yet-connected hardware/platform action.
- Include loading, empty, validation, error, confirmation and offline presentation states.
- Do not surface GST/tax, expiry/batches, suppliers/purchasing, staff management or in-checkout selling-price edits.

## 3. App structure and navigation

Use a single Activity and a coherent Compose navigation graph.

Primary navigation:

1. **Home**
2. **Sell** — visually prominent primary action
3. **Products**
4. **Stock**
5. **Customers**
6. **Reports**
7. **Settings** — accessible from a clear secondary entry point

Use nested routes/sheets for product details, capture review, payment, receipt, stock receive/adjust, customer ledger, collections, returns, expense entry and report drill-downs. Avoid a crowded bottom navigation bar; choose a compact bottom navigation plus a clearly organised More/settings surface if necessary.

## 4. Screen inventory and prototype interactions

### 4.1 First launch and shop setup

- Welcome / app introduction.
- Create shop profile: shop name and optional phone/contact.
- Set owner app lock or defer with a clearly explained choice.
- Confirm setup and land on Home.

**Prototype behaviour:** form validation, back navigation, sample shop profile and successful setup state. No cloud account, employee setup or joining code.

### 4.2 Home dashboard

- Shop name and current date.
- Today's sales, bill count and gross profit with cost-coverage indicator.
- Quick Sell action.
- Low-stock summary and low-stock product list.
- Outstanding customer Udhaar total.
- Recent bills / recent activity.
- Quick links to collect payment, receive stock and view reports.

**Prototype behaviour:** date selection/sample range, tap through to bill/customer/product detail, empty and populated dashboard states.

### 4.3 Sell / point of sale

- Product search by name, SKU and barcode.
- Search results with photo, name, unit, saved selling price and available stock.
- Barcode scan entry point.
- Product category/filter affordances only if they improve speed.
- Quick-add/recent items if useful.
- Cart with product lines, quantity controls, loose-unit entry, remove action and subtotal/discount/total.
- Optional customer selection for Udhaar.
- Payment choices: Cash, UPI handoff and Udhaar.
- Cash received and change due.
- Checkout confirmation and receipt view.
- Receipt share/reprint entry points.

**Prototype behaviour:** search/filter, add/remove/update quantity, customer selection, discount entry if enabled in product scope, payment selection, cash change calculation for demonstration, validation and receipt navigation. Use mock transaction data only.

**Price policy:** render the saved product selling price as read-only in the cart. Link to Product details for authorised master-price changes; do not embed a price editor in checkout.

### 4.4 Products

- Catalogue list with search.
- Stock/availability indicator.
- Product details.
- Create/edit product form.
- Product name, brand, optional variant/pack, SKU, one or more barcodes, unit, MRP where useful, selling price, purchase/unit cost, opening stock and low-stock threshold.
- Archive confirmation.
- Optional product image.

**Prototype behaviour:** form validation, add/edit/archive against in-memory mock state, barcode field entry, price editing from Product details and return to prior screen.

No GST, HSN or tax fields.

### 4.5 Intelligent product capture

- Start capture from Products and from the unknown-barcode path in Sell.
- Barcode scan state.
- Camera capture / package photo preview.
- Recognition progress and result state.
- Suggested product name, brand, variant/pack and unit with confidence/evidence cues.
- Duplicate-match suggestion.
- Review/edit form before save.
- Save and return to Product details or the active Sell cart.

**Prototype behaviour:** provide deterministic sample scan outcomes (known barcode, unknown barcode, duplicate candidate, low-confidence OCR, unreadable package). Let the owner edit every suggested value and reject the suggestion.

**Prototype limitation:** in the UI-only milestone, camera/ML Kit/OCR results are simulated. Do not claim real scanning or recognition until platform services are connected and tested on devices.

### 4.6 Stock

- Stock overview: total products, low stock and out of stock.
- Search/filter product stock list.
- Product stock detail and movement history.
- Receive stock form: product, quantity received, unit cost and date/note.
- Manual stock count/adjustment form with required reason.
- Clear confirmation and result state.

**Prototype behaviour:** update in-memory quantity, show movement history and low-stock state, validation for invalid quantities. No batches, expiry dates, FEFO or supplier details.

### 4.7 Customers / Udhaar

- Customer list and search by name/phone.
- Add/edit customer.
- Customer detail with outstanding balance.
- Ledger/statement showing credit sales, collections, returns and adjustments.
- Record partial/full payment form.
- WhatsApp reminder preview with a deliberate user action to hand off/send.

**Prototype behaviour:** select customer from Sell, record sample collection, update in-memory balance and show a reminder preview. No real WhatsApp send until platform intent is connected.

### 4.8 Returns

- Find original bill by receipt number/date/customer.
- Bill detail with eligible quantities.
- Select return items and quantities.
- Required return reason.
- Refund method and amount preview.
- Confirmation and return receipt/history.

**Prototype behaviour:** enforce the original quantity limit in the demo state, prevent duplicate return quantity, update sample stock and customer Udhaar view. All values are demo-only until the backend stage.

### 4.9 Reports, profit and best sellers

- Reports overview with today/week/month/custom range.
- Sales, bills, units and payment breakdown.
- Gross profit and cost coverage.
- Per-bill sales and profit detail.
- Best sellers ranked by units/revenue/profit.
- Expense overview and expense entry.
- Day-end summary and cash count/variance presentation if retained in the final scope.
- Drill-down from chart/list to source bills or products.

**Prototype behaviour:** date-range selection, chart/list switching where useful, bill/product drill-down, add expense form and empty/no-cost-data states. Use consistent seeded data that reconciles internally for UI demonstration.

**Critical presentation:** show that demo profit numbers are illustrative. In the real app, cost coverage must be visible and missing historical cost must be unknown, never zero.

### 4.10 Settings and owner tools

- Shop profile and shop name.
- Receipt header/footer or receipt preferences.
- Owner app lock settings.
- Backup and restore entry points with explanation/confirmation states.
- App information, help and privacy.
- No GST/tax controls, no complex staff-role administration, no supplier invoicing; keep the simple joining-code and sync-status UI.

**Prototype behaviour:** editable shop name/receipt preferences in mock state, app-lock configuration mock and backup/restore confirmation flows. Do not simulate a successful backup as though a real file was created.

## 5. Design system deliverables

Create tokens/components before screen-by-screen styling:

- Color roles: background, surface, elevated surface, primary, secondary, accent, success, warning, danger, outline and disabled.
- Typography scale with strong numeric styles for prices and totals.
- Spacing, corner radius, elevation and minimum touch-target rules.
- App bars, navigation, buttons, text fields, search fields, chips, cards, list rows, dialogs, bottom sheets, snackbars, empty states and loading indicators.
- Product row/card, price block, quantity stepper, bill summary and payment selector.
- Customer balance/ledger rows, stock status and profit/cost-coverage components.
- Light theme first; dark theme only after the light UI has consistency and contrast.
- Accessibility: content descriptions, text scaling, touch targets, focus order and semantic labels.

Avoid overly decorative illustrations, excessive cards, gradients or tiny text. Product imagery may be used where it helps identify goods; it must not make essential information unreadable.

## 6. Mock-data and UI architecture

During the UI stage, use a clearly isolated mock data provider and in-memory state.

- Seed realistic products (packaged and loose), customers, bills, stock movements, expenses and report data.
- Use stable IDs in fixtures so navigation and interactions remain deterministic.
- Keep composables presentational and state-driven.
- Keep screen state models separate from composables.
- Use a mock repository/provider boundary so the UI can later be connected to real implementations without rewriting screens.
- Do not introduce Room, real network clients or final financial transaction code just to make mock screens work.
- Never store demo data as real shop data.
- Mark simulated camera, payment, WhatsApp and backup actions clearly.

This is a UI prototype architecture, not the final production architecture. In the backend stage, replace mock implementations with tested domain/use-case/repository and Room implementations behind stable screen state contracts.

## 7. UI delivery sequence

1. **UI foundation:** app shell, design tokens, typography, reusable controls, navigation and mock state.
2. **Core home + sell:** first launch, Home, product search, cart, payment and receipt.
3. **Product journey:** catalogue, product detail/edit and intelligent capture review.
4. **Stock + customers:** stock list/receive/adjust and customer Udhaar/collection.
5. **Returns + reports:** return flow, dashboard, per-bill profit, best sellers and expenses.
6. **Settings + polish:** shop identity, receipt preferences, backup/lock presentation, empty/error/offline states, accessibility and navigation polish.
7. **UI review and freeze:** test every route; review visual consistency on target phone sizes; resolve usability issues; record screenshots and a sign-off checklist.

Do not start Phase 2 backend implementation until the UI completion gate is met.

## 8. UI completion gate

The UI is considered complete only when:

- Every screen in the inventory exists and is reachable through normal app navigation.
- The full demo path works: setup → add/capture product → sell → receipt → customer Udhaar → collect payment → stock update → return → reports.
- All visible buttons and fields work or are clearly labelled as not yet connected.
- Mock data is consistent enough that the demo journey is understandable.
- Loading, empty, validation, error, confirmation and offline states are present for relevant screens.
- Master selling-price edits are only available in Product details/settings.
- No GST/tax, expiry/batch, supplier/purchasing, staff or in-checkout price editing UI remains.
- Screens are reviewed at small and typical Android phone widths and with text scaling.
- Design system, spacing, typography, components and navigation feel consistent.
- UI screenshots and acceptance notes are recorded.
- No real backend, camera, payment provider or cloud operation is falsely represented as complete.

## 9. Backend stage begins after UI freeze

After sign-off, implement in this order:

1. Domain models and money/quantity/costing policies.
2. Room schema, migrations and database tests.
3. Product and stock repositories/use cases.
4. Sales, payments, idempotent checkout and receipt data.
5. Customer ledger/Udhaar and collections.
6. Returns/refunds with stock and ledger reversal.
7. Expenses, reporting and reconciled profit.
8. Encrypted backup/restore and owner lock.
9. Connect the UI's mock repository to real implementations, replacing demo fixtures.
10. Full offline, process-death, migration, financial reconciliation and physical-device verification.

The backend stage must not change a frozen UI flow without a documented usability or correctness reason. If a data rule exposes a genuine UX issue, revise the UI deliberately and update the sign-off record.


## Walkthrough transcript requirements added

Treat the supplied video transcript as a required UX reference. The UI prototype now needs first-run mobile/PIN entry, tutorial skip/replay, Set Up Shop/Join a Shop, barcode and loose stock forms based on total purchase amounts, unknown-barcode quick sale, Pending Items completion, phone-based Udhaar, My Sales with Paid/WhatsApp actions, Best Items, language/trial/plans and joining-code preview. Secure authentication, subscription billing, invitation validation and cross-device data sync remain backend/provider work.
