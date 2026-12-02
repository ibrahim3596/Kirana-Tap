# RetailPOS V3 UI Review

**Review date:** 2 December 2026  
**Branch:** `main` (`9d321f05da99c2cfa36e432de79eb4178148689f`, CI run `46764244266`)  
**Review type:** Source-level, automated CI matrix (`compact` + `standard`), and exported screenshot visual review

## UI scope implemented

The working V3 UI follows the Vanik walkthrough’s shop-owner flow:

- First-run mobile/PIN form, tutorial, Set Up / Join choice and shop profile.
- Dashboard with Make Bill, barcode stock, loose stock, Pending Items, My Sales, Best Items and Profile entry points; known gross profit shows cost coverage and an incomplete-cost warning.
- Barcode stock receipt and loose-stock receipt forms.
- Make Bill with barcode scan flow, barcode/loose item filters, cart quantity editor, discounts and cash/UPI/Udhaar choices.
- Unknown-barcode quick sale and Pending Items completion, including repeat-scan reuse and cost backfill; product capture duplicate matches route to the existing record.
- Digital receipt preview, customer phone-based credit, partial/full collections and order-level Paid state; credit returns that fully clear an account also settle the related order statuses.
- My Sales, Best Items, expense entry, returns, stock history, product details and Profile/owner tools. When an order-level payment clears a customer's balance, all that customer's credit orders move to Paid. Paid credit bills expose cash/UPI return methods, while unpaid bills reduce Udhaar.

All data remains in an in-memory demo provider. These screens demonstrate the proposed interaction flow; they are not a production POS or a persistent accounting system.

## Spacing consistency

Repeated screen gutters, card gaps and chip spacing are represented by shared design-system tokens and used across the main tabs, secondary screens and reusable rows.

## Currency input formatting

Currency values prefilled into price-edit fields use a fixed `en-IN` format so the decimal separator remains compatible with the rupee-to-paise parser regardless of the device's regional locale.

## Product-price validation

Product creation rejects a zero selling price at the store boundary; Product Editor and capture forms show a specific positive-price validation message. This prevents catalogue items that cannot produce a payable bill.

## Financial display consistency

Cart lines, receipt lines and return lines now use the same paise rounding rule as checkout. The rupee-to-paise parser rounds to paise rather than truncating extra decimal precision; a fractional loose-quantity regression test covers the half-paise boundary.

## Source-level interaction audit

The UI source was scanned for empty click/action callbacks. No visible button has an empty callback. Known-barcode scans that cannot be added due to insufficient stock return to Sell with an explicit notice; a subsequent successful scan clears it. The only empty Back callbacks are on the welcome and Set Up / Join choice screens, whose Back controls are explicitly hidden; those screens require their visible Next/Skip or choice actions.

The active V3 tree contains one launcher Activity and the V3 Compose screens. The old V2 implementation, its temporary CI marker files and obsolete V2-only flows are not present in the V3 working tree. Git history and older reference branches remain intact.

## Accessibility and visual-system checks

The theme now uses semantic color tokens, spacing, radii and elevation. The light-mode foreground/background contrast checks for the main button colors are:

| Token | Foreground/background | Contrast |
|---|---|---:|
| Primary orange | White on `#B94F12` | 5.01:1 |
| Supporting teal | White on `#176B62` | 6.33:1 |
| Positive green | White on `#287A4C` | 5.28:1 |
| Warning text (light) | `#9A3412` on white | 7.31:1 |

Dark-mode warning text uses a lighter amber. Form fields expose their labels through the text-field label slot. Mobile-number entry uses a phone keypad with digit-length limits; joining-code entry uses a numeric keypad. Primary and secondary actions use a 52 dp height; navigation labels are shortened for narrow screens.

These are source-level checks, not a replacement for TalkBack, contrast and font-scaling review on an actual device.

## Deliberate integration boundaries

The following actions are preview-only and must not be represented as live integrations:

- Mobile-number verification, PIN persistence, secure PIN reset and account recovery.
- CameraX barcode scanning and product OCR/recognition.
- Real WhatsApp bill sharing and payment reminders.
- Android contact picker.
- Verified joining codes and shared-shop sync across phones.
- UPI app handoff/payment confirmation.
- Trial expiry, subscription catalog, payment and entitlements.
- Encrypted backup/restore.

The UI displays boundaries where relevant. Production persistence, secure authentication, sync, payment provider integration and migration work remain gated behind UI sign-off.

## Remaining manual acceptance and Stage A screenshot review (`46764244266`)

Automated CI run `46764244266` on `9d321f05da99c2cfa36e432de79eb4178148689f` passed `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:compileDebugAndroidTestKotlin`, and `25/25` `:app:connectedDebugAndroidTest` journeys on both emulator profiles:

- **`compact`** (`900x1600`, `440 dpi`, `font_scale = 1.3`): `25/25` passed (`2389.366s`), `47/47` valid PNG screenshots extracted (`retailpos-v3-ui-screenshots-compact`).
- **`standard`** (default dimensions, `font_scale = 1.0`): `25/25` passed (`2625.672s`), `47/47` valid PNG screenshots extracted (`retailpos-v3-ui-screenshots-standard`).

Visual inspection of the exported PNGs confirmed clean hierarchy, readable contrast, synchronized frames, zero ANR modals, unclipped two-row cart lines, and complete unclipped bottom-navigation labels (`Home`, `Bill`, `Items`, `Stock`, `Udhaar`, `Sales`) on `compact`. Non-blocking minor polish observations on `compact` (`1.3x` font scale):

- In `capture-low-confidence.png`, the secondary camera-placeholder caption inside the fixed `150.dp` box clips slightly at the bottom at `1.3x` font scale (primary controls and review fields remain legible).
- In `expense-entry.png`, the `"Bank"` payment-method chip wraps onto two lines (`"Ba\nnk"`) in the 3-chip row.
- Singular/plural minor copy (`"1 items"`, `"1 entries"`) remains in count summaries.

The following require physical Android hardware or post-sign-off integration stages and remain open:

- Verify live TalkBack labels, focus order, and ergonomics on a physical Android device.
- Test CameraX barcode scanning and ML Kit/OCR capture under real lighting/camera hardware (`WL-018`, `WL-030`).
- Test live WhatsApp handoffs, contact picker permissions, and second-phone sync after Stage B/Phase 4 (`WL-047`, `WL-048`, `WL-061`).

No physical-device hardware test is claimed by this review; Stage A emulator and screenshot verification supports freezing screen contracts under `UI-140` before Stage B (`BE-001`..`BE-010`).

## Stage B local-first persistence & security verification (`46859857403`)

Stage B (`BE-001`–`BE-010`, `WL-028`) was implemented on `main` and verified green in CI run `46859857403` on commit `8b9d2ac8bb540cacd247841e2d90c0bb06fdb058`:

- **Build & static checks:** `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug`, and `:app:compileDebugAndroidTestKotlin` passed on both profiles.
- **Instrumentation matrix (`29/29` each):**
  - **`compact`** (`1h17m16s`): `29/29` passed (`25/25` `RetailPosJourneyTest` in `PrototypeFixture` mode + `4/4` `RoomPersistenceAndSecurityTest` in `PersistentRoom` mode, `3071.874s`).
  - **`standard`** (`1h19m50s`): `29/29` passed (`25/25` `RetailPosJourneyTest` + `4/4` `RoomPersistenceAndSecurityTest`, `2919.668s`).
- **Scope boundary:** Production launches use an empty Room database (`PersistentRoom`), opt-in App Lock (`PinHasher` + `BiometricPrompt`), and SAF-picked AES-256-GCM `.rpos` encrypted backups. CameraX/ML Kit OCR (`WL-018`, `WL-030`), WhatsApp/Contacts intents (`WL-047`, `WL-048`), and shared-shop sync (`WL-008`, `WL-009`, `WL-061`) remain decoupled behind explicit UI boundaries.
