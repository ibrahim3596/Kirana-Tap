# RetailPOS V3

RetailPOS V3 is an offline-first Android shop-management and POS app built with Kotlin and Jetpack Compose for kirana and neighborhood retail shops.

## Current State (`main`)

- **UI & Design System:** 3-tab Daylight Monochrome + Deep Emerald (`#047857`) Jetpack Compose UI (`Shop`, `Bill`, `Sales`) supporting compact (~327 dp) screens and `1.3x` font scaling.
- **Offline-First Persistence:** Room database (`retailpos_v3.db`, schema `v2`, 14 entities, 8 DAOs) with WAL mode, exported schemas, and atomic checkout transactions.
- **Pure-Kotlin Domain Layer:** `domain/` holds money parsing/formatting (integer-paise half-up), unit precision, GS1 barcode validation, and moving-average costing with zero Android/Compose dependencies.
- **Camera & Catalog:** CameraX `1.4.2` + ML Kit Barcode (`17.3.0`) & Text Recognition/OCR (`16.0.1`), local collective scan cache, and a bundled 46k-SKU SQLite catalog (`app/src/main/assets/catalog/global_catalog.sqlite.gz`, `noCompress += "gz"`).
- **Payments, Sharing & Exports:** Dynamic UPI QR code generation, WhatsApp bill/reminder sharing, `PrintManager` PDF receipt printing, Android contact picker, and CSV report exports.
- **Security & Backups:** Opt-in PBKDF2 PIN (with 5-attempt lockout) + Biometric App Lock, `android:allowBackup="false"`, and SAF-picked AES-256-GCM `.rpos` encrypted backups.
- **Multi-Device Cloud Auth & Sync:** Supabase Postgres + RLS (`supabase/migrations/001`–`003`), Phone SMS/WhatsApp OTP + Google OAuth (`retailpos://auth/callback`), Keystore-encrypted session tokens, and `sync_outbox` + append-only delta sync.

## Repository Layout

```text
.
├── .agents/rules/               # Local Gradle build & push policy
├── .github/workflows/           # CI workflow (android-build.yml)
├── app/
│   ├── schemas/                 # Exported Room schemas (1.json, 2.json)
│   └── src/
│       ├── main/assets/catalog/ # Bundled global_catalog.sqlite.gz
│       ├── main/java/com/retailpos/app/
│       │   ├── camera/          # CameraX, ML Kit barcode/OCR, product thumbnails
│       │   ├── cloud/           # Supabase client, transport, outbox & sync coordinator
│       │   ├── data/            # RoomRetailStore, GlobalCatalogRepository, backups
│       │   ├── database/        # Room DB v2, 14 entities, 8 DAOs
│       │   ├── domain/          # Pure-Kotlin models, money, units & costing policies
│       │   ├── security/        # PBKDF2 PIN, BiometricPrompt, AES-256-GCM .rpos
│       │   ├── share/           # UPI QR, WhatsApp share, PDF print, CSV export
│       │   └── ui/              # 3-tab Compose UI, theme, RetailStoreContract
│       ├── test/                # 56 JVM unit tests (9 files)
│       └── androidTest/         # 27 Compose UI & Room instrumented tests (3 files)
├── docs/                        # DECISIONS.md, PROGRESS.md, BACKLOG.md
├── gradle/wrapper/              # Gradle 8.13 wrapper
├── scripts/                     # Catalog build script (build_retailpos_catalog.py)
└── supabase/migrations/         # Postgres schema, RLS & RPC migrations (001–003)
```

## Configuration (`local.properties`)

To enable live Supabase authentication and multi-device sync, add your project credentials to `local.properties` (gitignored):

```properties
SUPABASE_URL=https://<your-project>.supabase.co
SUPABASE_ANON_KEY=<your-anon-key>
```

The app builds and runs offline without these values; cloud auth/sync actions require them at build time (`BuildConfig.SUPABASE_URL` / `BuildConfig.SUPABASE_ANON_KEY`).

## Build & Test Commands

```bash
# Run JVM unit tests, debug APK build, lint, and androidTest Kotlin compilation
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:compileDebugAndroidTestKotlin

# Run connected Compose UI & Room instrumented tests (emulator/device)
./gradlew :app:connectedDebugAndroidTest
```
