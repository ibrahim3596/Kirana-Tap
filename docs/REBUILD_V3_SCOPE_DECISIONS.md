# RetailPOS V3 — Feature Inventory & Scope Decisions

**Repository:** `ibrahim3596/retailappgpt`  
**V3 branch:** `rebuild/v3-foundation`  
**Audited V2 baseline:** `retailpos-v2-ui-latest` at `423458b0cdfd72f2e2eb7b74557290feb20c4b32`  
**Purpose:** Decide what V3 should retain, rebuild, defer or remove before implementation.

---

## 1. Executive decision

V2 was not just a billing app. It already contained a substantial offline-first retail workflow:

- Sell / POS, checkout, receipts, discounts, split payment, held bills and cart recovery
- Product master, SKU, primary/alternate barcodes, product variants and intelligent capture
- Stock, batch/expiry, FEFO, inventory movements, receiving and adjustments
- Customers, credit sales and Khata ledger
- Suppliers, purchase invoices, free quantity/schemes and supplier payables
- Returns, refunds and stock/Khata reversal
- Expenses and owner analytics
- Local staff PIN access and role-based permissions
- GST/tax settings, receipt/store settings and encrypted backup/restore
- Voice billing in Indian languages, barcode scanning, OCR and catalog matching

**Recommendation:** Keep nearly all of the real retail capabilities in the V3 product scope. Rebuild the client, application architecture, navigation and user experience from a clean foundation. Port business rules only after reviewing them and writing tests around their intended behaviour. Do not copy the old Compose screens, root navigation/orchestration, old Room schema or compatibility layers wholesale.

A capability being present in source code does not automatically make it release-ready. The status distinctions below are intentional.

## 2. What the audited V2 branch actually contains

### A. SELL / checkout

| Existing capability | V3 decision | Notes |
|---|---|---|
| Search products by name, SKU or barcode | **INCLUDE — P0** | Local search is essential to the counter workflow. |
| Camera barcode scan | **INCLUDE — P0** | Fast known-product lookup and unknown-barcode handoff. |
| Add/remove products from cart | **INCLUDE — P0** | Core workflow. |
| Recently sold products | **INCLUDE — P1** | Fast repeat billing. |
| Store-scoped favourite products | **INCLUDE — P1** | Persist favourites locally. |
| Quantity plus/minus and direct quantity entry | **INCLUDE — P0** | Validate against available stock. |
| Decimal/loose-goods quantities | **INCLUDE — P0** | kg, g, litre, ml and count units. |
| Unit-aware quantity increments | **INCLUDE — P1** | Sensible increments for weighed goods. |
| Edit item selling price | **INCLUDE — P1** | Permission-gated and auditable. |
| Item-level discount | **INCLUDE — P1** | Permission-gated, shown on the bill and receipt. |
| Bill-level fixed/percentage discount | **INCLUDE — P0** | Role limits and discount allocation must be consistent. |
| GST/tax calculation preview | **INCLUDE — P0** | One shared pricing engine for preview and posted sale. |
| Customer selection during billing | **INCLUDE — P0** | Required for credit/Khata sales. |
| Cash payment, tendered amount and change | **INCLUDE — P0** | Must work offline. |
| UPI payment handoff / VPA | **INCLUDE — P1** | Make the external handoff clear. Do not label it provider-confirmed without a provider callback/reference. |
| Card payment recording | **INCLUDE — P1** | Cashier-confirmed until terminal/provider integration exists. |
| Credit payment / Khata | **INCLUDE — P0** | Must post customer ledger and sale atomically. |
| Split payment | **INCLUDE — P1** | Validate each tender part and the exact total. |
| Hold bill and resume bill | **INCLUDE — P0** | Persist lines and price/discount snapshot. Validate stale stock before checkout. |
| Durable active cart / pending checkout recovery | **INCLUDE — P0** | Process-death recovery, stale-line review and safe retry. |
| Checkout idempotency | **INCLUDE — P0** | A retry must not create a second sale or stock movement. |
| Receipt preview and regeneration from historical sale data | **INCLUDE — P0** | Must never recalculate old invoices from today's product settings. |
| Share/reprint through Android chooser | **INCLUDE — P1** | Keep separate from sale posting. |
| Thermal printer integration | **DEFER — P2** | Add after device and printer compatibility testing. |

**Important payment boundary:** V2 validates payment amounts and offers UPI handoff foundations, but its documentation explicitly says external UPI/card success is not independently confirmed. V3 must preserve that honesty until a real provider/terminal confirmation flow exists.

### B. Product Master / catalog

| Existing capability | V3 decision | Notes |
|---|---|---|
| Create, edit, archive and search products | **INCLUDE — P0** | Core catalog. |
| Product name and brand | **INCLUDE — P0** | Keep structured fields. |
| Product variant/flavour | **INCLUDE — P1** | V2 adds a variant field in Room migration 25→26. |
| Retailer SKU | **INCLUDE — P0** | Store-scoped uniqueness. Never confuse SKU with a global barcode. |
| Primary barcode | **INCLUDE — P0** | Normalize and validate before save. |
| Multiple/alternate barcodes | **INCLUDE — P1** | Multiple packages/identifiers can resolve to the same product. |
| Barcode type / GTIN, EAN, UPC handling | **INCLUDE — P1** | Preserve identifier type and canonical normalization. |
| Products without barcodes | **INCLUDE — P0** | Manual search and product creation must still work. |
| MRP, selling price and purchase price | **INCLUDE — P0** | Preserve the distinction between retail price and cost. |
| Selling unit and stock quantity | **INCLUDE — P0** | Support loose and count-based goods. |
| Low-stock threshold | **INCLUDE — P1** | Store/product configurable. |
| HSN and product GST metadata | **INCLUDE — P1** | Implement with explicit validation and receipt rules. |
| Product image picker / image display | **INCLUDE — P2** | Useful for catalog clarity, but not a blocker for billing. |
| Product list filters | **INCLUDE — P1** | Search, category, stock state and archived state. |

### C. Intelligent Product Capture

V2 contains a more advanced product-identification pipeline than a normal barcode scanner.

| Existing capability | V3 decision | Notes |
|---|---|---|
| CameraX live camera pipeline | **INCLUDE — P1** | Isolate camera lifecycle from screen logic. |
| ML Kit barcode scanning | **INCLUDE — P0** | Known barcode lookup. |
| OCR/text recognition | **INCLUDE — P1** | Extract printed name, brand, MRP and pack data where evidence exists. |
| Image-label/category hints | **INCLUDE — P2** | Hint only; not authoritative product identity. |
| Multi-frame observations and consensus | **INCLUDE — P1** | V2 aggregates evidence over recent frames. |
| Barcode normalization and validation | **INCLUDE — P0** | Reject malformed and irrelevant payloads. |
| QR/payment/link payload rejection | **INCLUDE — P0** | A payment or arbitrary QR code must not become a product. |
| Pack-size parsing and unit compatibility | **INCLUDE — P1** | Weight, volume, count and package parsing. |
| Local catalog candidate matching | **INCLUDE — P1** | Prefer exact local barcode/product matches. |
| Public catalog lookup fallback | **INCLUDE — P2** | Network-assisted enrichment only; local POS must still work without it. |
| Local cache of catalog matches | **INCLUDE — P1** | Avoid repeated network dependence. |
| Candidate ranking/confidence/explanation | **INCLUDE — P1** | Evidence-based, bounded confidence. |
| Local-vs-public catalog conflict handling | **INCLUDE — P1** | Ask the retailer to review conflicting identities. |
| Review-before-save | **INCLUDE — P0** | Never auto-confirm an uncertain visual guess. |
| Preserve retailer's SKU, price, stock and tax settings | **INCLUDE — P0** | External catalog data must not silently overwrite store-controlled values. |
| Correction feedback / learning signals | **INCLUDE — P2** | Keep only bounded, explainable signals; no uncontrolled self-learning. |
| Unknown barcode → add product → return exact product to active bill | **INCLUDE — P1** | Avoid duplicate products and repeated scanning. |
| Automatic authoritative category/unit inference | **DEFER — P2** | V2 does not claim this is complete. |
| Remote AI image-recognition service / offline product dataset | **DEFER — P3** | Cost, accuracy, privacy and offline behaviour need separate decisions. |

**Rule for V3:** recognition may suggest identity; the retailer confirms the product and controls price, purchase cost, stock, tax and SKU.

### D. Inventory / stock

| Existing capability | V3 decision | Notes |
|---|---|---|
| Stock on hand per product | **INCLUDE — P0** | Local authoritative quantity. |
| Healthy / low / out-of-stock state | **INCLUDE — P1** | One shared rule set. |
| Low-stock threshold | **INCLUDE — P1** | Avoid hard-coded assumptions. |
| Inventory movement ledger | **INCLUDE — P0** | Every sale, receive, return, damage or adjustment is traceable. |
| Manual stock adjustment | **INCLUDE — P0** | Permission-gated, reason required and auditable. |
| Receive stock | **INCLUDE — P0** | Must be consistent with purchase posting. |
| Batch / lot tracking | **INCLUDE — P1** | Required when the item has meaningful batch data. |
| Expiry dates and expiry warnings | **INCLUDE — P1** | Batch-aware. |
| Expired stock excluded from sale | **INCLUDE — P0** | Never silently sell an expired batch. |
| FEFO allocation (first-expiry, first-out) | **INCLUDE — P0** | Checkout must allocate from eligible batches. |
| Inventory value | **INCLUDE — P2** | Use known cost basis, never invent missing cost. |
| Damage/stock-loss movement | **INCLUDE — P1** | Separate from ordinary sale/adjustment. |
| Expiry dashboard and alerts | **INCLUDE — P2** | Clear actions and configurable windows. |
| Stock transfers between locations | **DEFER — P3** | Multi-location is outside first V3 release. |

### E. Customers / Khata / receivables

| Existing capability | V3 decision | Notes |
|---|---|---|
| Customer profiles | **INCLUDE — P0** | Name, phone and address foundations exist. |
| Search customers | **INCLUDE — P0** | Fast selection during credit billing. |
| Credit sales | **INCLUDE — P0** | Must require a customer and post a ledger entry atomically. |
| Khata balance | **INCLUDE — P0** | Derived from ledger entries, not a separately edited number. |
| Customer transaction statement | **INCLUDE — P1** | Sales, payments, returns and adjustments. |
| Record customer payment / collection | **INCLUDE — P0** | Support partial and full settlement. |
| Receivables total | **INCLUDE — P1** | Owner reporting. |
| Credit-sale return reversal | **INCLUDE — P0** | Return must reduce the customer's outstanding balance correctly. |
| Credit limit / customer risk rules | **DEFER — P2** | Add only with clear business policy and UI. V2 profile model is basic. |

### F. BUY / suppliers / purchasing

V2 includes a purchase model that distinguishes paid quantity, free quantity, cost, scheme discount and supplier payable. This is important for real general-trade stores.

| Existing capability | V3 decision | Notes |
|---|---|---|
| Supplier profiles | **INCLUDE — P1** | Name, phone, address and notes. |
| Supplier selection / add supplier during purchase | **INCLUDE — P1** | Keep simple; no ERP-style purchase order requirement. |
| Purchase invoice number | **INCLUDE — P1** | Optional retailer-entered supplier invoice reference. |
| Multiple product lines per purchase | **INCLUDE — P0** | Duplicate product lines must be resolved before posting. |
| Paid/ordered quantity | **INCLUDE — P0** | Quantity actually purchased. |
| Free quantity / schemes | **INCLUDE — P0** | Free units increase stock but not paid purchase cost. |
| Purchase rate | **INCLUDE — P0** | Cost per paid unit. |
| Scheme discount | **INCLUDE — P1** | Reconcile gross and net purchase economics. |
| Effective unit cost | **INCLUDE — P1** | Net cost divided by received paid + free stock. |
| Batch and expiry on received stock | **INCLUDE — P1** | Preserve expiry traceability. |
| Amount paid to supplier | **INCLUDE — P0** | Support partial settlement at purchase. |
| Supplier payable ledger | **INCLUDE — P0** | Purchase net less paid amount. |
| Atomic purchase posting | **INCLUDE — P0** | Purchase, lines, batch, stock movement and supplier ledger commit together. |
| Supplier purchase history | **INCLUDE — P1** | V2 has a history screen foundation. |
| Supplier statement / later payments | **INCLUDE — P1** | Complete the supplier payable loop. |
| Purchase correction / edit policy | **INCLUDE — P2** | Use reversals/audit trail, not silent mutation. |
| Purchase returns / debit notes | **DEFER — P2** | Needs a proper supplier-credit/refund model. |
| Supplier integrations / automatic ordering | **DEFER — P3** | Not needed for the first product. |

### G. Returns / refunds

| Existing capability | V3 decision | Notes |
|---|---|---|
| Find a recent original sale | **INCLUDE — P1** | Search by receipt/transaction/date/customer should improve on recent-list-only selection. |
| Select returned line items | **INCLUDE — P0** | Return only the selected items. |
| Partial and full quantity return | **INCLUDE — P0** | Cannot exceed original sold quantity less prior returns. |
| Return reason | **INCLUDE — P0** | Required for audit. |
| Refund method validation | **INCLUDE — P0** | Must obey original payment/credit rules. |
| Restore stock | **INCLUDE — P0** | Atomic with return record. |
| Restore original batch/cost allocation where available | **INCLUDE — P1** | Do not lose cost traceability. |
| Reverse customer Khata for credit returns | **INCLUDE — P0** | Must reconcile. |
| Return/refund permissions | **INCLUDE — P0** | Enforce at repository/use-case boundary. |
| Refund receipt and audit history | **INCLUDE — P1** | Add a dedicated return document and event history. |
| Exchange workflow | **DEFER — P2** | Not present as a complete V2 workflow. |

### H. Expenses / accounting / analytics

| Existing capability | V3 decision | Notes |
|---|---|---|
| Record expenses | **INCLUDE — P1** | Amount, category, date, payment method and note. |
| Recent expense list and total | **INCLUDE — P1** | Simple shopkeeper workflow. |
| Today's sales and bill count | **INCLUDE — P1** | Owner dashboard. |
| Items sold | **INCLUDE — P1** | Return-adjusted where appropriate. |
| Cash / UPI / card / credit payment mix | **INCLUDE — P1** | Reconcile to transaction records. |
| COGS / purchase-cost allocation | **INCLUDE — P1** | V2 allocates cost during FEFO checkout. |
| Gross profit | **INCLUDE — P1** | Must explain missing historical cost data. |
| Return-adjusted net sales and COGS | **INCLUDE — P1** | Same definitions across all reports. |
| Top products | **INCLUDE — P2** | Return-aware ranking. |
| Inventory attention counts | **INCLUDE — P1** | Low/out/expiring. |
| Customer receivables and supplier payables | **INCLUDE — P1** | Owner financial position. |
| Day-end expected vs counted cash | **INCLUDE — P1** | Cash variance and reconciliation. |
| Operating result after expenses | **INCLUDE — P2** | Clear separation from gross profit. |
| Exportable reports | **INCLUDE — P2** | CSV/PDF after report definitions are stable. |
| Forecasting / AI business predictions | **DEFER — P3** | Do not ship decorative or unsupported predictions. |

**Reporting safety:** V2 documentation notes that sales recorded before cost allocations existed have no tracked historical COGS. V3 must show cost/profit coverage or “unknown” for those records rather than presenting missing cost as real zero cost.

### I. Staff / security / store operations

| Existing capability | V3 decision | Notes |
|---|---|---|
| First-run owner setup | **INCLUDE — P0** | Secure store initialization. |
| Local username + PIN | **INCLUDE — P0** | Offline-capable staff access. |
| OWNER / MANAGER / CASHIER roles | **INCLUDE — P0** | Use explicit, testable policies. |
| Bill discount limits by role | **INCLUDE — P0** | V2 rules: owner 100%, manager 50%, cashier 10%. Reconfirm policy before release. |
| Item discount and selling-price override permissions | **INCLUDE — P1** | Enforce in business operation, not just UI. |
| Void, return, inventory, reports, product, staff and settings permissions | **INCLUDE — P0** | Permission matrix exists in V2; audit every operation. |
| Failed PIN lockout | **INCLUDE — P1** | V2 locks after 5 failures for 5 minutes. |
| Switch cashier / sign out | **INCLUDE — P1** | Clear active session safely. |
| Staff activity audit | **INCLUDE — P1** | Record who changed prices, stock, discounts or refunds. |
| PIN reset/change and session timeout | **INCLUDE — P2** | Not fully implemented in V2. |
| Cloud identity / Google / phone sign-in | **DEFER — P2** | Do not make local POS use depend on internet. |
| Store profile | **INCLUDE — P1** | Name and phone. |
| Currency and tax/GST mode | **INCLUDE — P0** | India-first defaults; validate supported modes. |
| UPI VPA | **INCLUDE — P1** | Store setting for UPI handoff. |
| Receipt header/footer | **INCLUDE — P1** | Store-branded receipt. |
| Display density | **DEFER — P2** | Keep only if shop testing proves it useful. |

### J. Offline / backup / platform

| Existing capability | V3 decision | Notes |
|---|---|---|
| Room local database | **INCLUDE — P0** | Core operations remain local-first. |
| Offline product search and billing | **INCLUDE — P0** | Must not wait for a server request. |
| Local cached catalog lookup | **INCLUDE — P1** | Network enriches, but never blocks billing. |
| Persisted held bills | **INCLUDE — P0** | Survive process death. |
| Active-cart recovery | **INCLUDE — P0** | Validate old lines before allowing checkout. |
| Pending checkout/idempotency recovery | **INCLUDE — P0** | Recover safely after interruption. |
| Encrypted local backup/restore | **INCLUDE — P1** | V2 uses password-derived AES-GCM and checksum/store/schema validation; rebuild and test. |
| Automatic Android OS backup | **DELETE / KEEP DISABLED** | POS/customer data must not be silently copied into an unencrypted device backup. |
| Cloud sync and multi-device | **DEFER — P2** | Separate product milestone with conflict and idempotency design. |
| Multiple stores / branches / locations | **DEFER — P3** | Current V2 screens use a hard-coded `local-store` context. V3 should use a proper StoreContext from day one, even if only one store is supported initially. |

## 3. Legacy-main-only capabilities — do not confuse with the audited V2 branch

The repository's `main` branch is a different older implementation. It contains a `com.example` Android client and a separate TypeScript Express/Prisma/PostgreSQL server. That line includes:

- Supabase authentication/deep-link handling
- A REST authentication and sync service
- Server-side users, stores, products, invoices, stock movements, customer ledger and expenses
- Sync commands/logs/conflicts and local sync workers
- WorkManager alert workers for inventory, sync and Khata
- An older Room model and a separate UI/ViewModel implementation

Those are not part of the selected `retailpos-v2-ui-latest` branch's active client tree. The V2 branch audited here contains no `server/` directory and its product direction is local-first.

**V3 decision:** do not mix the old `com.example` codebase into the new client. Do not reintroduce cloud sync or Supabase simply because the legacy branch contains it. First stabilise V3 local operations; then separately decide whether to revive, replace or retire the old backend. If cloud sync is later approved, define a versioned API and sync contract rather than copying old sync code blindly.

## 4. What to rebuild / delete from the active V3 codebase

These are codebase decisions, not instructions to erase history or delete the reference branches.

### Delete from the V3 working tree

1. **All V2 UI and app-shell implementation.** Rebuild the screens and navigation; do not carry old Composables forward as the V3 UI.
2. **The oversized `MainActivity` orchestration.** V2 mixes navigation, Room access, cart state, checkout orchestration, voice parsing and feature actions in one large composable/activity. Replace with a thin Activity, navigation graph, ViewModels and use cases.
3. **Multiple feature Activities.** V2 has separate `PurchaseActivity`, `ReturnActivity` and `ExpenseActivity` alongside the staff gate and main activity. V3 should use one Activity with a coherent navigation graph.
4. **Single-module-only structure as an architectural constraint.** V2 Gradle includes only `:app`. Establish clear core/feature boundaries and split into Gradle modules where they provide real ownership and compile-time boundaries.
5. **Old UI/API compatibility wrappers and aliases** such as `UiApiCompatibility`, `CoroutineCompatibility`, `DaoCompatibility` and duplicate legacy helpers after V3 call sites are migrated.
6. **Duplicate/obsolete models and redundant rule implementations.** Keep one authoritative rule per concept; remove duplicates only after test and caller audit.
7. **All 50 files under `tmp/`.** They are CI trigger/verification marker files, not product assets or user data.
8. **Stale or contradictory progress docs from active documentation.** Move historical handoffs and temporary progress notes into `docs/archive/v2/`; keep only current V3 product spec, architecture, data model, security, offline strategy, testing plan and roadmap in the active docs.
9. **Generic decorative AI panels and placeholder insights.** Keep only store-data-backed operational advice that offers a clear action. The POS should not depend on an AI service.
10. **Any committed APKs, debug keystores, dummy CI marker files or generated build output** if encountered in other branches. Build artefacts belong in workflow outputs/releases, not source control.
11. **The stale `com.example` test/source fragments** that no longer match the V2 app package, once their assertions have been moved or proven obsolete.

### Do not port without redesign

- The V2 database schema and the sequence of 26 migrations as the V3 schema.
- Direct DAO access from Composables.
- Hard-coded global `LOCAL_STORE_ID` throughout UI and repositories.
- Money stored/calculated as `Double` without a central paise/rounding policy.
- Fast SHA-256-only PIN hashing as the security design for a production PIN verifier.
- The old backup schema version constant and restore path.
- Old route names, dialog-heavy screen composition or separate Activity navigation.
- The old legacy cloud-sync stack.

### Preserve as reference, not as active V3 implementation

- `main`, `retailpos-v2`, `retailpos-v2-ui-latest` and their Git history.
- Existing migration SQL and representative database fixtures until the V3 data migration/restore strategy is settled.
- Business-rule tests and domain logic after independent review.
- Existing API/backend code in the legacy branch until a deliberate backend decision is made.

## 5. V2 defects and incomplete areas V3 must explicitly correct

1. **Backup version mismatch:** `RetailDatabase` is Room schema **26** and registers migration 25→26 for the product `variant` field. However, `DatabaseBackupManager.CURRENT_SCHEMA` is still **25**. The backup manifest therefore reports 25 while the SQLite database has user_version 26; restore validates user_version against 25 and can reject a backup created by the same build. V3 backup versioning must derive from one authoritative schema source and be end-to-end tested.
2. **Stale documentation:** multiple V2 handoff/readiness documents still say Room 25 even though the audited branch database is 26. Documentation must be generated/updated with the actual schema and exact commit.
3. **No exported Room schemas:** V2 database annotation uses `exportSchema = false`. V3 should export and commit schema snapshots and test every supported migration boundary.
4. **Single hard-coded store context:** screens use `local-store`. V3 needs a proper current-store context even if initial release supports one store only.
5. **Money representation:** core V2 entities use `Double` for monetary values. V3 should use paise/integer money in domain and persistence boundaries with one tested tax, discount, refund and rounding policy.
6. **Staff PIN security:** V2 documents salted SHA-256. V3 should use a dedicated password/PIN KDF with per-account salt, persisted lockout and explicit reset/recovery rules.
7. **UPI/card confirmation:** the app does not have verified provider/terminal confirmation. Maintain cashier-confirmed state until real integration is implemented.
8. **Cost coverage:** legacy sales can lack COGS allocation. Reports must mark unknown cost coverage rather than count missing cost as genuine zero.
9. **Purchase/returns depth:** V2 has useful foundations, but supplier statement/payment/correction and supplier-return flows are not all complete. Make them complete vertical slices rather than shipping partial menu items.
10. **Device proof:** V2 has 73 unit-test source files and one Android database smoke-test file, but source-level tests do not replace fresh-build and physical-device acceptance. The selected UI branch's last recorded CI attempt for commit `423458b0cdfd72f2e2eb7b74557290feb20c4b32` failed at Kotlin compilation in `ProductReviewScreen.kt`; later test/lint/APK steps were skipped.

## 6. Recommended V3 release scope

### Must ship (P0)

- Owner setup and local staff access
- Product master with SKU/barcode/manual product path
- Local search and fast POS cart
- Decimal/loose-goods quantities
- Stock validation and inventory movement ledger
- Checkout with cash and credit/Khata
- GST/tax/discount calculation and persisted sale snapshots
- Atomic sale, stock and customer ledger posting
- Idempotent checkout and active-cart recovery
- Receipt generation from saved transaction data
- Customer profiles and Khata
- Core inventory receiving and adjustment with permissions
- Offline operation for product, sell, stock and Khata

### Ship in the first complete V3 rollout (P1)

- Barcode scanner and safe unknown-barcode/product capture review
- Recently sold and favourites
- Cash change, UPI handoff, card recording and validated split payment
- Bill/item discounts and authorized price override
- Held bills and resume validation
- Batch/expiry and FEFO
- Suppliers and purchases with paid/free quantity, schemes and payable ledger
- Full/partial returns, refunds, stock restoration and credit reversal
- Staff switching, role permissions and audit history
- Expenses
- Owner analytics, receivables/payables and day-end cash
- Encrypted backup/restore
- Indian-language voice billing, after the standard manual path is stable

### Later, only after core acceptance (P2/P3)

- Thermal printer hardware integration
- Cloud backup and multi-device sync
- Multiple stores / locations / stock transfers
- Automated supplier integrations and purchase returns
- Advanced product recognition service and offline product datasets
- Forecasting and predictive recommendations
- Enterprise ERP integrations

## 7. Target V3 navigation

1. **Sell** — default landing destination for cashier; search/scan, quick-add, cart and charge.
2. **Products** — product master, barcode aliases, create/edit and capture review.
3. **Stock** — on-hand, batches, expiry, receiving, adjustments and movement history.
4. **Customers** — customer search, Khata, collection and statements.
5. **Buy** — suppliers, purchase entry, purchase history and supplier payables.
6. **Reports** — sales, returns, COGS/margin coverage, expenses, receivables, payables and day-end.
7. **More** — staff, store settings, backup/restore and help.

Navigation can be role-aware, but hiding a button is never a substitute for authorizing the underlying operation.

## 8. Scope freeze rule

V3 is not a feature-count contest. It is a dependable store operating system. Do not add a module just because a class or placeholder screen existed in V2.

A feature is included only when its user flow, business rule, persistence, permission boundary, offline/error state, recovery behaviour, tests and reporting effects are defined. Every financial or stock mutation must reconcile with its ledger and report. Every external integration must have an explicit success/failure signal.

**Default decision:** preserve the useful retail capabilities, rebuild the application, simplify the product surface, and postpone cloud/AI/enterprise expansion until daily Sell → Buy → Collect → Report workflows are trustworthy.
