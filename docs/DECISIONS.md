# RetailPOS V3 Architecture & Product Decisions

## 1. Locked Product Scope & Daily Loop

RetailPOS V3 is designed around a single walkthrough-led daily loop for kirana and neighborhood shop owners, plus an equal-access code-based join path for trusted partners/family members:

**Setup (`Set Up Shop` / `Join a Shop`) → Stock (`Barcode` / `Loose` items) → `Make Bill` → `Complete Pending Items` → `My Sales` / `Best Items`**

- **UI Architecture:** 3-tab Daylight Monochrome + Deep Emerald (`#047857`) Compose UI (`Shop`, `Bill`, `Sales`) with an original visual identity.
- **Trial & Pricing Copy:** 15-day free trial + `₹100/month` copy (billing backend deferred post-V3).

### Confirmed Removals (Out of Scope for V3)

- GST / tax slabs / HSN codes
- Expiry dates / batch tracking / FEFO
- Supplier invoices / supplier ledgers / purchasing workflows
- Complex staff roles and granular permissions
- Editing a product's master selling price from inside checkout
- Online storefront & multi-store management (deferred post-V3)
- Launch localization (deferred post-V3)

## 2. Financial & Data-Integrity Contracts

- **Integer-Paise Money:** All monetary values are stored as `Long` paise. Rupee inputs are parsed with half-up rounding (`RetailMoney.parseRupeesToPaise`); zero selling prices are rejected.
- **Immutable Sale Snapshots:** Completed `sale_bills` and `sale_bill_lines` record point-in-time product names, unit prices, and unit costs so later catalog edits never rewrite historical bills.
- **Moving-Average Costing & Unknown-Cost Honesty:**
  - Stock additions recalculate moving-average unit cost in integer paise (`RetailCosting`).
  - Products without a known purchase cost keep `unitCostPaise = null` (never `0L`), and profit reporting explicitly distinguishes known vs. partial/unknown cost.
  - Quick-sale unknown-barcode items enter `Pending Items` until their cost and remaining stock are backfilled.
- **Atomic Idempotent Checkout:** Checkout executes inside a single Room transaction guarded by a `checkoutToken` to prevent duplicate bills on double-tap or retry.
- **Derived Udhaar Ledger:** Customer Udhaar balances are derived from append-only `customer_ledger_entries` rather than ad-hoc mutable balance overrides.
- **Unknown-Barcode Non-Deduction & Capture Rules:**
  - Quick-selling an unknown barcode does not drive stock negative; it creates a pending item for later setup.
  - Intelligent capture review requires explicit user confirmation before saving scanned OCR/catalog suggestions.
  - UPI/QR payment payloads (`upi://...`) and non-retail strings are rejected as product barcodes (`RetailUnits.isValidRetailBarcode`).

## 3. Security & Sync Contracts

- **Device & Backup Security:**
  - `android:allowBackup="false"` in `AndroidManifest.xml`.
  - User-triggered backups use SAF-picked AES-256-GCM encrypted `.rpos` archives (`EncryptedBackupArchive`).
  - Opt-in App Lock uses PBKDF2-HMAC-SHA256 PIN hashing (`PinHasher`) with a 5-attempt lockout, paired with `BiometricPrompt`.
- **Supabase Multi-Device Auth & Sync:**
  - Postgres + Row-Level Security (`is_shop_member` / `is_shop_owner`) across `supabase/migrations/001`–`003`.
  - Phone SMS/WhatsApp OTP and Google OAuth (`retailpos://auth/callback`), with session tokens stored in Android Keystore-backed encrypted preferences.
  - Offline mutations enqueue to `sync_outbox` (Room `v2`) and reconcile via append-only delta sync (`CloudSyncCoordinator`).
- **In-App UPI QR:** UPI checkout renders an in-app dynamic UPI QR code (`UpiPaymentHelper`); there is no standalone `"Open UPI app"` button.
