# RetailPOS V3 Progress Log

## Verified Milestones (`main` through `25887a7`)

| Milestone | Key Commits | CI / Verification | Summary |
| :--- | :--- | :--- | :--- |
| **Stage A — UI Prototype & Journeys** | `9d321f0` | CI `46764244266` (green, `compact` + `standard`) | Completed Compose UI prototype, stabilized ANRs/compact layout, verified 25/25 UI journeys and 47+47 screenshots. |
| **Stage B — Local-First Room & Security** | `3ab9b3d`–`8b9d2ac` | CI `46859857403` (green, `compact` + `standard`) | Implemented `RetailPosDatabase` (Room WAL), `RoomRetailStore`, pure-Kotlin `domain/`, PBKDF2 PIN + Biometric lock, and AES-256-GCM `.rpos` backups. |
| **CameraX & ML Kit OCR** | `104b872` | CI `46889963449` (green, `compact` + `standard`) | Wired CameraX `1.4.2`, ML Kit Barcode `17.3.0` + OCR `16.0.1`, `ProductOcrParser`, and product thumbnails. |
| **Share, Print & Contacts** | `6f51c67` | Local & unit tests | Added WhatsApp bill/reminder sharing, `PrintManager` PDF receipt printing, and Android contact picker. |
| **Supabase Auth, Sync, UPI QR & CSV** | `9781500`, `ae5e1fd` | Local & unit tests | Added Supabase migrations `001`–`003`, Phone OTP + Google OAuth, `sync_outbox` (Room `v2`), dynamic UPI QR, family join flow, CSV exports, and 15-day trial UI. |
| **Dec 3 Audit Hardening** | `0332fbc`–`1e620ca` | Local & unit tests | Fixed P0 data/sync integrity, P1 security/auth (401 refresh, main-thread PIN lockout, `FileProvider`), and moved `RoomRetailStore` DB access off the main thread. |
| **Dec 4–5 46k-SKU Catalog & Scanner** | `5c6b8f3`–`54a7d47` | Local & unit tests | Bundled 46k-SKU `global_catalog.sqlite.gz` (`noCompress += "gz"`), singleton `GlobalCatalogRepository`, intelligent scanner/collective catalog, and removed `"Open UPI app"` button. |
| **Dec 9 3-Tab UI & R8 Hardening** | `25887a7` | Local build & tests | Shipped 3-tab Daylight Monochrome + Deep Emerald UI (`Shop`, `Bill`, `Sales`) and R8/ProGuard keep rules for Room, `kotlinx.serialization`, and Supabase DTOs. |

## Current Test Suite

- **JVM Unit Tests:** `56` `@Test`s across `9` files:
  - `RetailMockStoreTest.kt` (27)
  - `DomainPoliciesTest.kt` (7)
  - `SupabaseClientTest.kt` (5)
  - `GlobalCatalogRepositoryTest.kt` (4)
  - `UpiAndExportTest.kt` (4)
  - `ShareAndContactsTest.kt` (3)
  - `ProductOcrParserTest.kt` (2)
  - `PinAndBackupTest.kt` (2)
  - `P0SyncAndIntegrityTest.kt` (2)
- **Instrumented Tests (`androidTest`):** `27` `@Test`s across `3` files:
  - `RetailPosJourneyTest.kt` (22)
  - `RoomPersistenceAndSecurityTest.kt` (5)
  - `TestDeviceWindowHelper.kt` (helper)
