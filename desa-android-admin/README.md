# DESA Android Admin App

Native Kotlin + Jetpack Compose (Material 3) administration app for the **Dedan Kimathi University Engineering Students Association (DESA)** Executive Council and Secretariat.

This repository is intended to be hosted in a **separate GitHub repository** (`desa-android-admin`) and connects strictly over HTTPS + Bearer tokens to the versioned DESA web backend (`/api/v1/mobile/admin/*`). **No Supabase service-role key or database credential is ever embedded in the Android app.**

## Architecture

- **Clean Architecture Multi-Module Layout**:
  - `:app` — Navigation shell (bottom navigation on phones, navigation rail on tablets), `MainActivity`, inactivity lock, product flavors (`staging`, `production`), R8/network security config.
  - `:core:model` — Typed DTOs, domain models, `Africa/Nairobi` date/time validation utilities.
  - `:core:auth` — Android Keystore-backed `EncryptedSharedPreferences`, `BearerAuthInterceptor`, single-flight `TokenRefreshAuthenticator`, `BiometricAuthHelper`.
  - `:core:network` — Retrofit + OkHttp + Kotlinx Serialization client targeting `/api/v1/mobile/admin/*`.
  - `:core:database` — Room cache & offline drafts (`NewsDraft`, `GalleryDraft`, `PendingSyncMutation`), DataStore preferences, WorkManager `SyncMutationWorker`.
  - `:core:ui` — Material 3 DESA Navy (`#071325` / `#050D1A`) & Gold (`#E5A93C`) theme, accessible badges, confirmation dialogs.
  - `:feature:auth`, `:feature:dashboard`, `:feature:meetings`, `:feature:records`, `:feature:content`, `:feature:settings`.

## Setup

1. Copy this `desa-android-admin/` folder into your new standalone repository and open it in **Android Studio Ladybug (or newer)** with **JDK 17**.
2. Generate Gradle wrapper locally if not already initialized:
   ```bash
   gradle wrapper --gradle-version 8.10.2
   ```
3. Configure API base URLs in `app/build.gradle.kts` (`staging` vs `production` flavors):
   - `staging`: defaults to your staging URL or `http://10.0.2.2:3000/api/v1/mobile/admin/` for local emulator testing (`debug` build type only).
   - `production`: `https://esa-dekut.vercel.app/api/v1/mobile/admin/` (HTTPS only; cleartext disabled).

## Release Signing & Play Distribution

1. Create an upload keystore outside the repository (never commit `.jks`/`.keystore` or `keystore.properties`):
   ```bash
   keytool -genkey -v -keystore desa-admin-upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias desa-admin
   ```
2. Provide `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` via CI secrets or local `keystore.properties` (git-ignored).
3. Build a signed release App Bundle:
   ```bash
   ./gradlew bundleProductionRelease
   ```
4. Distribute via **Google Play Console -> Internal / Closed Testing track** restricted to authorized DESA Executive Council testers. Never publish debug or staging APKs publicly.

## Rollback Plan

- **Mobile Client Rollback**: Halt Play rollout in Google Play Console and promote the prior verified version code on the Closed/Production track.
- **Session/Security Incident Rollback**: Revoke active sessions in `portal_admin_sessions` (`UPDATE portal_admin_sessions SET revoked_at = now() WHERE client_type = 'android';`), rotate `MOBILE_JWT_SECRET` on the Next.js server, and update `ADMIN_EMAILS`.

## Credits

- **Designed for the Engineering Community**
- **Adiel Mairani**
- **Bruce Boge**
