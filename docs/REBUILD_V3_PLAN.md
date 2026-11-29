# RetailPOS V3 — Rebuild Foundation

**Repository:** `ibrahim3596/retailappgpt`  
**Working branch:** `rebuild/v3-foundation`  
**Base:** `retailpos-v2-ui-latest` at `423458b0cdfd72f2e2eb7b74557290feb20c4b32`  
**Status:** Planning baseline committed; implementation not started.

## 1. Rebuild decision

V3 is a new Android application architecture and user experience, not another reskin of the existing screens.

The existing V2 code is a reference implementation and source of business rules. It must be audited rule-by-rule before reuse. Do not blindly port old UI, large ViewModels, direct database calls from screens, or tangled navigation.

**Initial scope assumption:** rebuild the Android client. Keep the current TypeScript/Express/Prisma backend and its API contract stable during the first V3 milestones. Backend changes must be separately justified, versioned and tested. Do not replace the backend just to make the Android rewrite feel “complete”.

## 2. What must stay true

1. **Offline-first:** Room is the operational source of truth on the device. A cashier can complete permitted core work without an active connection.
2. **Financial integrity:** checkout, stock movement, tax, payment settlement, Khata and returns are atomic business operations with explicit rounding rules and idempotency.
3. **No silent identity guesses:** barcode/OCR/vision may suggest a product, but uncertain matches must be reviewable and correctable before saving.
4. **Store and role isolation:** every read/write is scoped to the active store; authorization is enforced in domain/use-case boundaries, not only by hiding buttons.
5. **Recoverability:** cart, held bills and pending checkout state survive process death safely; retries must not duplicate sales or stock mutations.
6. **Migration safety:** preserve existing store data and provide a tested upgrade path. Never solve a schema problem by silently clearing the user's database.
7. **Source of truth:** business rules live once in the domain layer. UI and API adapters call those rules rather than reimplementing them.

## 3. Target architecture

Use a modular Kotlin + Jetpack Compose application with clear dependency direction:

```
:app
:core:common
:core:model
:core:domain
:core:data
:core:database
:core:network
:core:platform
:core:designsystem
:feature:sell
:feature:catalog
:feature:inventory
:feature:customers
:feature:purchasing
:feature:returns
:feature:reports
:feature:staff
:feature:settings
```

### Responsibilities

- **app:** application startup, one activity, navigation graph, session/store context, dependency wiring.
- **core:domain:** use cases, repository interfaces, validation, checkout/payment/tax/stock/return rules. No Android or Compose dependencies.
- **core:model:** typed domain models and identifiers; money is represented in integer paise at business boundaries.
- **core:data:** repository implementations, domain/entity/network mapping, transaction orchestration.
- **core:database:** Room entities, DAOs, migrations and exported schemas. No screen-level SQL/DAO access.
- **core:network:** typed API client, authentication transport, sync protocol and retry policy.
- **core:platform:** camera, barcode scanner, OCR, speech, printer and encrypted backup adapters behind interfaces.
- **core:designsystem:** semantic colors, typography, spacing, components, accessibility and light/dark themes.
- **feature modules:** focused UI state holders, screen composables and feature-specific navigation/API boundaries.

Keep dependency direction inward: feature UI → domain interfaces; data/platform modules implement interfaces. A feature screen must not reach directly into Room or call HTTP endpoints.

## 4. Product experience

Design for a real Indian shop counter, not a generic SaaS dashboard.

### Primary navigation

- **Sell** — default landing destination for cashier operations.
- **Products** — catalog search, create/edit, barcode management and capture review.
- **Stock** — stock levels, batches, expiry, receiving and adjustments.
- **Customers** — profiles, Khata, payments and statements.
- **Buy** — suppliers, purchase entry, schemes/free quantity and payables.
- **Reports** — sales, returns, gross profit, payment mix, receivables, payables and day-end reconciliation.
- **More** — staff, store settings, backup and operational tools.

Navigation visibility is role-aware, but the corresponding use cases must independently enforce permissions.

### Sell flow

The key path is:

`Find or scan → Add → Review cart → Collect payment → Receipt`

Required behaviour:
- Very fast local search and barcode add.
- Clear cart totals, tax and discount breakdown.
- Decimal quantities for loose goods.
- Recent and favourite products.
- Hold/resume bills and durable cart recovery.
- Authorized item and bill discounts / price overrides.
- Cash, UPI, card, credit and validated split settlement.
- Explicit payment confirmation semantics; never claim a UPI/card payment succeeded just because an intent/app handoff opened.
- A receipt that can be reprinted/shared without reposting the sale.

### Visual direction

- Calm, high-contrast, light-first retail interface; dark mode supported.
- Strong typography hierarchy and predictable spacing.
- Thumb-friendly controls, large tap targets and limited typing.
- Keep the cart and primary charge action visible in the sell flow.
- Realistic Indian currency, tax and payment language.
- Intentional loading, empty, offline, conflict, error, disabled and confirmation states.
- Avoid decorative AI panels, gratuitous gradients and excessive dashboard cards.

## 5. Data and compatibility strategy

- Start by inventorying the existing Room schema, every migration, transaction boundary and API contract.
- Preserve the current application ID unless a deliberate package migration strategy is approved.
- Export Room schemas and commit migration fixtures.
- Test upgrade from every supported existing database version, including real representative backup fixtures.
- Introduce paise-based domain money and a single rounding policy. Convert legacy persisted amounts through explicit, reversible migration/mapping rules; do not mass-convert blindly.
- Preserve stable IDs, store ownership, invoice numbering and checkout idempotency semantics.
- Keep API payload compatibility with the existing backend until an explicit contract change is required.
- Keep secrets out of source control. Use local build configuration or CI secrets.

## 6. Build sequence

### Phase 0 — Baseline and product contract
- Freeze the old branches as references; do not rewrite `main`.
- Catalogue existing flows, entities, migration history, server routes and permissions.
- Turn the product requirements into acceptance tests and screen-flow maps.
- Mark every V2 capability as: reuse after audit, rewrite, defer or remove.

### Phase 1 — Clean application foundation
- Establish the modular Gradle build, package structure and dependency wiring.
- Build the app shell, navigation, session/store context and design system.
- Add logging, crash reporting hooks, typed error/loading states and accessibility foundations.
- Produce a clean debug APK before implementing full feature flows.

### Phase 2 — Domain and persistence
- Port/refactor money, tax, payment, stock, FEFO, Khata, purchase and return rules into pure domain code.
- Add repository interfaces and Room implementations.
- Add explicit migration coverage, transaction tests and store-isolation tests.
- Do not start broad screen development while core transaction tests are failing.

### Phase 3 — Vertical feature slices
Deliver one complete workflow at a time:
1. Sell: search, cart, pricing, checkout, payment, receipt, held bills and recovery.
2. Catalog: product create/edit, barcode and safe intelligent capture review.
3. Stock: batches, FEFO, expiry, receiving and authorized adjustments.
4. Customers/Khata: credit sales, collections and statements.
5. Buy: suppliers, purchase entry, free quantity/schemes and payables.
6. Returns: full/partial return, refund, stock restoration and credit reversal.
7. Reports: reconciled sales, returns, COGS, margin and day-end cash.
8. Staff/settings: roles, permission gates, backup and store configuration.

A slice is not done until UI, domain rules, persistence, offline/error states, permissions, recovery and tests all work together.

### Phase 4 — Verification and release
- Clean checkout build from a fresh environment.
- Unit tests, repository/database integration tests and full migration tests.
- Checkout retry/idempotency, process-death, stale-stock, return and store-isolation tests.
- Camera, barcode, OCR, speech and printer testing on physical Android devices.
- Offline and poor-network test pass.
- Performance, memory, accessibility, privacy and backup/restore review.
- Publish a release candidate only after evidence is recorded for each acceptance gate.

## 7. Known baseline debt

The selected V2 UI baseline is not build-verified. The last recorded Android CI attempt for commit `423458b0cdfd72f2e2eb7b74557290feb20c4b32` failed at Kotlin compilation in `ProductReviewScreen.kt` (reported errors around lines 290 and 333). Unit tests, lint and APK assembly were skipped after that failure.

The V2 handoff also records that the Gradle wrapper is missing and physical-device verification is pending. V3 must establish a reproducible build early and must not claim a green build until the exact V3 commit has passed.

## 8. Definition of done

V3 is ready for release only when:
- The app builds reproducibly from a clean checkout.
- All supported database upgrades preserve store data.
- Critical Sell/Buy/Khata/Return operations are atomic and idempotent.
- Core operations continue offline and recover safely after process death.
- Store isolation and staff permissions are verified at mutation boundaries.
- Camera/barcode/voice/printing have been tested on target hardware where supported.
- Reports reconcile to operational transactions.
- Accessibility, privacy, backup/restore and release signing checks pass.
- Physical-device acceptance evidence and a rollback plan are recorded.

## 9. Explicit non-goals for the first V3 release

Do not expand scope into multi-store enterprise, multi-device cloud sync, forecasting, supplier marketplace integrations or advanced remote AI recognition until the single-store offline-first Sell/Buy/Collect workflows are reliable.
