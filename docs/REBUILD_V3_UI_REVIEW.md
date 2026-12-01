# RetailPOS V3 UI Review

**Review date:** 30 November 2026  
**Branch:** `rebuild/v3-foundation`  
**Review type:** Source-level and automated prototype review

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

## Remaining manual acceptance

The following require a physical Android device or emulator and are still open:

- Tap through every screen and back route.
- Check small and normal widths, large text/font scaling and scrolling.
- Verify TalkBack labels, focus order, touch targets and color contrast.
- Capture screenshots of all screens and major states.
- Run the full owner journey on one device, then repeat on a second device after verified sync exists.

No physical-device screenshot or hardware-scanner test is claimed by this review.
