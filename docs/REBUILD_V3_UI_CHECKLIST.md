# RetailPOS V3 — UI Completion Checklist

**Working branch:** `main` (Stage A UI stabilization verified on `main`; `rebuild/v3-foundation` retained as earlier reference)  
**Rule:** Complete the UI in order. Do not begin production data/domain implementation until the UI is reviewed. The shared-shop sync backend is a later, separate milestone and must not be represented as connected in the UI prototype.

This checklist is the execution tracker. Update it in the same commit as each completed UI slice. A task is complete only when its screen, interaction, navigation and relevant states are implemented—not when a placeholder has merely been added.

## 0. Repository reset and UI-stage foundation

- [x] UI-001 — Verify V3 branch head and keep `main` untouched.
- [x] UI-002 — Remove old V2 Android Activities and the V2 screen/navigation implementation from the V3 branch.
- [x] UI-003 — Remove old V2 DAO/entities/Room/migration, staff, supplier/purchase, tax/GST, expiry/batch and legacy payment implementation from the active V3 tree.
- [x] UI-004 — Remove obsolete V2 Android tests from the active tree; retain V2 branch history as the reference.
- [x] UI-005 — Remove temporary CI marker files and obsolete V2-only workflow from this branch.
- [x] UI-006 — Remove superseded V2 progress/handoff/spec documents from active docs; retain only the current V3 product and engineering plans.
- [x] UI-007 — Replace project README and Gradle dependencies with the minimal V3 UI-stage setup.
- [x] UI-008 — Establish V3 build verification on this branch and resolve compile/lint failures.
- [x] UI-009 — Confirm the single-Activity launcher starts without staff gate or old database initialization.

## 1. Design system and app shell

- [x] UI-010 — Finalise warm-orange primary CTAs, teal support colour, semantic states, typography, spacing, corner radius and elevation tokens.
- [x] UI-011 — Build reusable buttons, text fields, search, cards, status tags, list rows, dialogs and empty states.
- [x] UI-012 — Build responsive screen headers and owner-focused navigation.
- [x] UI-013 — Add back navigation and overlay/sheet conventions for secondary screens.
- [x] UI-014 — Add in-memory mock data provider with stable demo products, customers, bills, stock and expenses.
- [x] UI-015 — Add prototype-only indicators and ensure no demo action is represented as a persisted operation.

## 2. First launch, shop setup and Home

- [x] UI-020 — Welcome / first-run setup screen.
- [x] UI-021 — Shop name and optional phone form with validation.
- [x] UI-022 — Home dashboard with today's sales and bill count.
- [x] UI-023 — Gross-profit card with visible demo/cost-coverage context.
- [x] UI-024 — Outstanding customer Udhaar summary.
- [x] UI-025 — Low-stock and out-of-stock attention.
- [x] UI-026 — Recent bills and quick actions.
- [x] UI-027 — Home empty state and populated state.

## 3. Sell / POS

- [x] UI-030 — Fast product search by name, SKU and barcode.
- [x] UI-031 — Product results with photo/icon, price, unit and stock.
- [x] UI-032 — Cart add/remove and quantity controls.
- [x] UI-033 — Loose quantity entry and clear unit labels.
- [x] UI-034 — Saved master selling price shown read-only in checkout.
- [x] UI-035 — Optional customer selection for Udhaar.
- [x] UI-036 — Cash payment form and change calculation.
- [x] UI-037 — UPI handoff preview with explicit not-connected state.
- [x] UI-038 — Udhaar payment path with customer requirement.
- [x] UI-039 — Checkout summary, validation and demo completion.
- [x] UI-040 — Demo receipt details and share/reprint preview.
- [x] UI-041 — Cart empty, insufficient-stock, invalid-input and recovery presentation.
- [x] UI-042 — End-to-end Sell → payment → receipt demo journey (screen route plus automated daily-sale journey test).

## 4. Product catalogue

- [x] UI-050 — Product list with search and stock indicator.
- [x] UI-051 — Add product form.
- [x] UI-052 — Edit product details.
- [x] UI-053 — Master selling price and unit-cost editing only from Product details.
- [x] UI-054 — SKU and optional barcode entry.
- [x] UI-055 — Product units: piece, kg, g, litre and ml.
- [x] UI-056 — MRP (optional), opening stock and low-stock threshold.
- [x] UI-057 — Archive confirmation and product empty state.
- [x] UI-058 — Prevent duplicate barcode in the UI prototype.

## 5. Intelligent product capture

- [x] UI-060 — Capture entry point from Products.
- [x] UI-061 — Capture entry point from unknown barcode in Sell.
- [x] UI-062 — Camera preview placeholder and simulated recognition progress.
- [x] UI-063 — Known-barcode sample flow.
- [x] UI-064 — Unknown-barcode sample flow.
- [x] UI-065 — Low-confidence OCR sample flow.
- [x] UI-066 — Suggested name, brand, variant/pack and barcode review.
- [x] UI-067 — Duplicate-product suggestion state.
- [x] UI-068 — Manual correction before save.
- [x] UI-069 — Save product and return it to Products or the active bill.
- [x] UI-070 — Clear not-connected messaging for camera, barcode scanner and OCR.

## 6. Stock

- [x] UI-080 — Stock summary cards: total, low and out of stock.
- [x] UI-081 — Stock list search/filter.
- [x] UI-082 — Product stock detail and movement history.
- [x] UI-083 — Receive stock form with quantity and unit cost.
- [x] UI-084 — Manual stock adjustment with increase/decrease.
- [x] UI-085 — Require adjustment reason.
- [x] UI-086 — Update in-memory stock and movement list in prototype.
- [x] UI-087 — Prevent negative stock and invalid quantities.
- [x] UI-088 — No supplier, batch, expiry or FEFO fields anywhere.

## 7. Customers / Udhaar

- [x] UI-090 — Customer directory and name/phone search.
- [x] UI-091 — Add customer form.
- [x] UI-092 — Customer balance and ledger summary.
- [x] UI-093 — Credit bill detail.
- [x] UI-094 — Partial/full collection form.
- [x] UI-095 — Update in-memory balance after collection.
- [x] UI-096 — WhatsApp reminder preview with deliberate handoff boundary.
- [x] UI-097 — Select customer in checkout for Udhaar.

## 8. Returns and refunds

- [x] UI-100 — Search/select original bill.
- [x] UI-101 — Show original bill lines and quantities.
- [x] UI-102 — Select returned items and quantities.
- [x] UI-103 — Require return reason.
- [x] UI-104 — Refund method/amount preview.
- [x] UI-105 — Return confirmation and receipt/history.
- [x] UI-106 — Update mock stock and customer Udhaar state.
- [x] UI-107 — Invalid/over-quantity return state.

## 9. Expenses and reports

- [x] UI-110 — Reports overview with date-range affordance.
- [x] UI-111 — Today's sales, bills, units and payment mix.
- [x] UI-112 — Gross profit and cost-coverage state.
- [x] UI-113 — Per-bill sales and profit detail.
- [x] UI-114 — Best-selling products by units/value/profit.
- [x] UI-115 — Expense entry and validation.
- [x] UI-116 — Expense list and total.
- [x] UI-117 — Gross profit clearly separated from operating result.
- [x] UI-118 — Empty, unknown-cost and incomplete-data states.
- [x] UI-119 — Report figures reconcile to the mock bills, returns and expenses.

## 10. Settings and owner tools

- [x] UI-120 — Shop identity and receipt display settings.
- [x] UI-121 — Owner app-lock screen/settings preview.
- [x] UI-122 — Encrypted backup entry and confirmation state.
- [x] UI-123 — Restore entry, file-selection preview and warning state.
- [x] UI-124 — Help, privacy and app information.
- [x] UI-125 — No complex staff-role, supplier, GST/tax or expiry controls; basic shared-shop joining is in scope.

## 11. UI-wide quality and sign-off

- [x] UI-130 — Test every visible button, field, tab, route and back action (25/25 automated Compose instrumentation journeys in `RetailPosJourneyTest` + JVM mock-store tests passed across both `compact` and `standard` in CI run `46764244266` on `9d321f0`).
- [x] UI-131 — Check small Android screen width and normal screen width (verified on CI emulator `compact` `900x1600`, `440 dpi` [~327 dp width] and `standard` profiles; physical-device hardware pass remains listed in `REBUILD_V3_UI_REVIEW.md`).
- [x] UI-132 — Check large text/font scaling and scroll behaviour (verified at `font_scale=1.3` across all 25 `compact` UI tests and screenshots; 2-row cart lines, `LazyColumn` scroll targeting, and `10.sp` compact bottom-nav labels verified).
- [x] UI-133 — Consistent semantic color, typography, spacing, card, radius and interaction-state tokens; source-level contrast checks recorded in the UI review.
- [x] UI-134 — Loading, empty, error, validation, confirmation and offline states (exercised across JVM/instrumentation suites and exported screenshots on `9d321f0`).
- [ ] UI-135 — Accessibility labels, contrast, focus order and touch target review (source-level contrast, labels, Back/icon semantics and 48–52 dp targets verified; live TalkBack and focus-order review on a physical Android device remains open).
- [x] UI-136 — Capture screenshots of every completed screen and major state (47 valid PNG screenshots each for `compact` and `standard` extracted and inspected from CI run `46764244266`).
- [x] UI-137 — Complete setup → capture/add product → sell → receipt → Udhaar → collect → stock → return → reports demo journey (passed in `RetailPosJourneyTest` on both profiles).
- [x] UI-138 — Static callback/route audit found no dead visible buttons; preview-only integrations are explicitly labelled.
- [x] UI-139 — Record source-level UI review notes, verified boundaries and remaining device-only limitations in `docs/REBUILD_V3_UI_REVIEW.md`.
- [x] UI-140 — UI sign-off: freeze the screen contracts before backend implementation (signed off after green CI run `46764244266` on `9d321f05da99c2cfa36e432de79eb4178148689f` and screenshot audit; hardware-only checks remain tracked separately).

- [x] UI-141 — Product detail screen shows selling price, purchase cost, unit, barcode/SKU/MRP, stock status and movement history; master-price changes open the separate editor.

## 12. Backend gate — do not start before UI-140

- [x] BE-001 — Agree domain models and paise/quantity/costing policies (`domain/MoneyAndUnitPolicies.kt`, `domain/CostingAndFinancialPolicies.kt`, `domain/DomainModels.kt`, verified by `DomainPoliciesTest` including zero-Android-import boundary check).
- [x] BE-002 — Define Room schema and migrations (`RetailPosDatabase` v1, 12 tables, 7 DAOs, exported schema `schemas/com.retailpos.app.database.RetailPosDatabase/1.json`, verified via `MigrationTestHelper`).
- [x] BE-003 — Build product and stock repositories/use cases (`RoomRetailStore`: barcode aliases, pending barcode items, moving-average stock batch receipt, loose stock, stock adjustments).
- [x] BE-004 — Build sales, checkout, payment and receipt transaction flows (`RoomRetailStore`: persisted active cart `active_cart_lines`/`active_cart_meta`, idempotent checkout via `checkoutToken`, atomic stock deduction & receipt snapshot).
- [x] BE-005 — Build customer ledger and collections (`RoomRetailStore`: customer credit/payment ledger entries, partial vs full balance collection, automatic credit bill settlement).
- [x] BE-006 — Build returns/refunds and reversals (`RoomRetailStore`: item return validation, Cash/UPI/Udhaar refund, stock restoration, credit settlement on full return).
- [x] BE-007 — Build expenses and reconciled reporting (`RoomRetailStore`: expenses, period filtering, net sales, known-cost coverage %, pending-item cost backfill recalculating historical bill profit).
- [x] BE-008 — Build encrypted backup/restore and owner security (`PinHasher` salted PBKDF2 PIN hash + 5-attempt lockout, `BiometricUnlockHelper` `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`, `BackupCryptoCodec` AES-256-GCM `.rpos` archives via Android SAF, atomic `RoomBackupManager`).
- [x] BE-009 — Replace the mock provider with production implementations (`RetailStoreProvider` defaults to `PersistentRoom` with empty initial DB; `PrototypeFixture` reserved for `RetailPosJourneyTest` UI-140 regression suite).
- [x] BE-010 — Offline, migration, process-death and financial reconciliation verification (CI run `46859857403` on `8b9d2ac8bb540cacd247841e2d90c0bb06fdb058` passed `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:compileDebugAndroidTestKotlin`, and `29/29` `:app:connectedDebugAndroidTest` on both `compact` and `standard` profiles).


## 13. Walkthrough-led requirements (30 November 2026)

The supplied Vanik/Vaanik walkthrough transcript is now the reference workflow for the V3 UI. These items supersede earlier single-user assumptions.

### Onboarding and shop access
- [x] WL-001 — Mobile-number entry and four-digit PIN creation screen.
- [x] WL-002 — Tutorial with Next, Skip and replay-from-Profile entry.
- [x] WL-003 — Set Up a Shop / Join a Shop choice screen.
- [x] WL-004 — Shop owner enters a name and proceeds to Dashboard.
- [x] WL-005 — Profile displays a generated six-digit joining code.
- [x] WL-006 — Join screen accepts a six-digit code format and shows the preview-only boundary; the prototype explicitly refuses to grant access without server verification.
- [ ] WL-007 — Real OTP/PIN authentication, secure PIN storage and reset/recovery (local PBKDF2 PIN + `BiometricPrompt` lock complete; Supabase Phone SMS/WhatsApp OTP + Google Gmail OAuth wired in `SupabaseClient` & `CloudAccountSyncCard`; requires live `SUPABASE_URL`/`SUPABASE_ANON_KEY` in `local.properties` for end-to-end verification).
- [ ] WL-008 — Server-verified invitation code, expiry/revocation and access control (equal-access family `shop_members`, `shop_invites`, RLS policies, and `create_shop_invite` / `join_shop_by_code` / `revoke_shop_invite` RPCs implemented in `supabase/migrations/001_retailpos_multi_device.sql` and `SupabaseClient`; requires live Supabase deployment).
- [ ] WL-009 — Shared-shop data sync, offline queue, conflict resolution and multi-device reconciliation (Room v1->v2 `sync_outbox` / `sync_state` migration, append-only `stock_movements` & `customer_ledger_entries` sync, and `CloudSyncCoordinator` implemented & unit-tested; requires live Supabase deployment and `WL-061` 2-device verification).

### Dashboard and stock setup
- [x] WL-010 — Dashboard makes Make Bill the primary action.
- [x] WL-011 — Dashboard has separate Stock Barcode Items and Stock Loose Items actions.
- [x] WL-012 — Pending Items count and completion entry point on Dashboard.
- [x] WL-013 — My Sales and Best Items are directly reachable.
- [x] WL-014 — Barcode stock form captures barcode, name, total distributor cost, piece count and selling price per piece.
- [x] WL-015 — Existing barcode stock receipt adds quantity and updates moving-average cost.
- [x] WL-016 — Loose stock form captures name, unit, total cost, purchased quantity and selling price per unit.
- [x] WL-017 — Loose-item selling price can be edited from Product details.
- [ ] WL-018 — Physical camera barcode scanning on supported Android devices (CameraX 1.4.2 + ML Kit Barcode 17.3.0 & OCR Text Recognition 16.0.1 wired & verified in CI; live physical lens verification remains open).
- [x] WL-019 — Verify purchase-cost rounding and moving-average cost with automated tests.

### Make Bill and Pending Items
- [x] WL-020 — Known local barcode resolves to the saved product and adds it to the bill.
- [x] WL-021 — Unknown barcode can be sold immediately after entering a selling price.
- [x] WL-022 — Sold-before-stock product does not deduct nonexistent inventory.
- [x] WL-023 — Unknown-barcode sale creates a Pending Items record.
- [x] WL-024 — Pending item completion captures purchase price per piece and remaining stock.
- [x] WL-025 — Completing a pending item makes future barcode scans resolve as a normal stock item.
- [x] WL-026 — Sell screen keeps loose-item quantity entry and stock validation.
- [x] WL-027 — Checkout creates a digital receipt in the demo flow and updates demo stock/sales.
- [x] WL-028 — Persist the interrupted bill and restore safely after process death (persisted in `active_cart_lines` + `active_cart_meta`, verified across `RoomRetailStore` & `ActivityScenario<MainActivity>` restarts in `RoomPersistenceAndSecurityTest`).
- [x] WL-029 — Real WhatsApp share intent for a digital bill, with user confirmation (`BillShareFormatter`, `WhatsAppShareHelper`, and `ReceiptPrintHelper` `PrintManager` PDF adapter wired with confirmation dialog and fallback chooser).
- [ ] WL-030 — Camera barcode scanning and unknown-item routing tested on physical devices.

### Customers, sales and profile
- [x] WL-040 — Credit checkout can use an existing customer or enter a mobile number.
- [x] WL-041 — My Sales lists sales and credit orders with customer phone details.
- [x] WL-042 — Credit orders have a Paid action that updates demo Khata balance.
- [x] WL-043 — WhatsApp payment-reminder preview is available from a credit order.
- [x] WL-044 — Best Items ranks products by sales quantity and shows known revenue/profit.
- [x] WL-045 — Profile offers language selection and tutorial replay.
- [x] WL-046 — Profile displays a 30-day trial placeholder and monthly/annual plan preview.
- [x] WL-047 — Real Android contact picker and permission handling (`PickContactButton` using `ACTION_PICK` on `ContactsContract.CommonDataKinds.Phone.CONTENT_URI` with Indian mobile normalization and graceful fallback in Checkout Udhaar & Add Customer).
- [x] WL-048 — Real WhatsApp handoff and payment reminder verification (`CustomerDetailPage` confirmation dialog -> `WhatsAppShareHelper` targeting customer's 10-digit mobile via `wa.me` / `ACTION_SEND` fallback, verified via `ShareAndContactsTest` and `RetailPosJourneyTest`).
- [ ] WL-049 — Subscription catalog, trial lifecycle, payment and entitlement backend.


- [x] WL-065 — Make Bill has a dedicated Loose Items selector alongside barcode items.
- [x] WL-066 — Receipt offers separate WhatsApp-share and reprint previews; neither claims an external action was completed.
- [x] WL-067 — Owner-auth and shop-choice screens do not expose a misleading Back action; setup can be exited deliberately to the choice screen.
- [x] WL-068 — Completing a pending item backfills its purchase cost into the earlier demo sale line so its known profit can be calculated.
- [x] WL-069 — Cart line opens an exact-quantity editor with unit-aware validation (whole pieces, decimal loose goods and available-stock limit).
- [x] WL-070 — Barcode-stock entry has a sample scan action for UI review while physical camera scanning remains a later device task.
- [x] WL-071 — Repeated scans reuse an existing pending product; barcode stock entry routes the owner to Pending Items instead of creating a duplicate.
- [x] WL-072 — Pending items can be re-quantified on a bill without a false zero-stock limit; stocked products still enforce available stock.
- [x] WL-073 — My Sales chart groups and totals real demo bills by day; it does not display fabricated trend values.
- [x] WL-074 — Shop setup can return to the setup/join choice, and expense entry records the selected payment method.
- [x] WL-075 — Paid credit orders and customer collections update a separate received-payments total without double-counting the original sale.
- [x] WL-076 — A full customer-balance collection marks outstanding credit orders Paid; partial collections do not.
- [x] WL-077 — Bottom-navigation labels and dashboard stock actions are sized for narrow-width layouts; physical-device fit check remains open under UI-131.
- [x] WL-078 — Dashboard Make Bill opens the scanner directly; Profile replaces the generic Settings label for account access.
- [x] WL-079 — Product detail allows direct selling-price updates; historical bill prices remain immutable and future bills use the new price.
- [x] WL-080 — Completing a pending item confirms that it is now stocked and subsequent scans will reuse the saved details.
- [x] WL-081 — Main form labels are associated with text fields; cart removal is labelled; warning colors adapt for light and dark themes.
- [x] WL-082 — Customer account credit-order cards also expose the Paid action and update the same collection ledger.
- [x] WL-083 — Failed known-barcode scans return to Sell with a visible insufficient-stock message; a successful scan clears the prior notice.
- [x] WL-084 — Home dashboard shows known gross profit with cost coverage and warns when purchase costs are missing.
- [x] WL-085 — A credit return that settles the customer's balance also marks the outstanding credit orders Paid.
- [x] WL-086 — Paid credit bills can be refunded by Cash/UPI; unpaid credit bills continue to use an Udhaar reduction.
- [x] WL-087 — Cart/receipt/return line totals and rupee-to-paise parsing use consistent paise rounding for fractional quantities.
- [x] WL-088 — Product capture duplicate matches provide a direct Use existing product route to Product details, the bill or Pending Items.
- [x] WL-089 — An order-level Paid action that clears the customer balance settles all of that customer's outstanding credit orders.
- [x] WL-090 — Mobile fields use phone keypad with ten-digit input cap; joining code uses numeric keypad and six-digit cap.
- [x] WL-091 — Product master and capture flows reject zero selling prices before a catalogue item is created.
- [x] WL-092 — Currency values prefilled into edit fields use fixed en-IN decimal formatting compatible with the rupee-to-paise parser.
- [x] WL-093 — Repeated screen gutters, card gaps and chip spacing use shared design-system tokens.

### Walkthrough acceptance
- [x] WL-060 — Complete owner signup → tutorial → shop setup → barcode stock → loose stock → Make Bill → Pending Items → My Sales → Udhaar Paid → Best Items → Profile (`ownerCanCompleteTheWalkthroughDailyShopJourney` passed on `compact` and `standard` in CI run `46764244266`).
- [ ] WL-061 — Complete the same journey on a second phone using a verified joining code and confirm shared data sync.
- [x] WL-062 — Verify totals after returns, discounts, pending-cost completion and credit collections with mock-store regression tests.
- [x] WL-063 — Build, JVM tests, lint, and both `compact` + `standard` instrumentation suites (`25/25` each) passed on commit `9d321f05da99c2cfa36e432de79eb4178148689f` (CI run `46764244266`); debug APKs, test reports, and 47+47 screenshots uploaded.
- [x] WL-064 — Review screenshots and interaction states on compact phone dimensions (`900x1600`, `440 dpi`, `font_scale=1.3` emulator profile verified across 47 PNGs; physical-device check remains open for real hardware/TalkBack).

