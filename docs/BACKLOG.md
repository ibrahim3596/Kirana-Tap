# RetailPOS V3 Backlog

## Open Live & Physical-Device Checks

- **`WL-007` — Live Auth Verification:** Test Phone SMS/WhatsApp OTP and Google OAuth (`retailpos://auth/callback`) end-to-end with live `SUPABASE_URL` and `SUPABASE_ANON_KEY` in `local.properties`.
- **`WL-008` — Supabase Migrations & Invites:** Deploy `supabase/migrations/001_retailpos_multi_device.sql`, `002_hardening.sql`, and `003_sync_contract_fixes.sql` to live Supabase and verify `create_shop_invite` / `join_shop_by_code` / `revoke_shop_invite`.
- **`WL-009` / `WL-061` — Two-Phone Concurrent Sync:** Run the daily shop journey across two physical devices joined via invite code and verify concurrent `sync_outbox` push/pull reconciliation.
- **`UI-135` — Physical-Device TalkBack:** Audit live TalkBack announcements, focus order, and touch targets on a physical Android device.
- **`WL-018` / `WL-030` — Physical-Device CameraX & OCR:** Test live CameraX barcode scanning, ML Kit OCR pack capture, and unknown-item routing under real store lighting.
- **Live Share & Contacts:** Verify WhatsApp/WhatsApp Business intent handoff and Android contact picker permissions on physical devices.

## Open UI Polish (Verify Against `25887a7`)

- Check `CaptureReviewPage` caption clipping at `1.3x` font scale on compact (~327 dp) screens.
- Check `"Bank"` chip wrapping in `ExpenseEntryPage` on compact screens.
- Fix singular/plural copy (`"1 items"` / `"1 entries"`).

## Build, CI & Repo Hygiene

- **Release Signing & R8 CI:** Configure release signing (`keystore.properties`) and add a release R8 build check in CI.
- **Optimize `.github/workflows/android-build.yml`:**
  - Split JVM unit tests/lint into a dedicated fast job separate from the emulator matrix.
  - Fix `concurrency` group so stale runs on the same ref cancel properly.
  - Remove dual Gradle cache (`setup-java` + `setup-gradle`).
  - Add `pull_request` trigger.
  - Align emulator API level with `targetSdk = 36`.
- **Branch Cleanup (Done):** Pruned 46 stale/merged remote branches on `origin` (keeping `main` and 4 review branches).

## Deferred Post-V3

- **`WL-049` — Live Billing / Razorpay:** Subscription catalog, trial lifecycle enforcement, and Razorpay entitlement backend.
- **Localization:** Multi-language UI strings beyond English/INR.
- **Online Storefront & Multi-Store:** Customer-facing catalog/ordering and multi-branch management.
