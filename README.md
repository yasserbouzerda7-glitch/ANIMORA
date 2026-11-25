# ANIMORA — Cinematic Anime Streaming & Discovery for Android

ANIMORA is a modern native Android anime discovery, episode tracking, streaming source management, and community platform built with **Kotlin** and **Jetpack Compose**.

---

## Features

- **Cinematic Dark UI**: Material 3 dark theme with deep charcoal, dark purple, and electric blue accents.
- **Multilingual & Full RTL Support**: Seamless **Arabic (RTL)**, **French**, and **English** localization.
- **Anime Discovery & Catalog**:
  - Featured hero banner, latest releases, top-rated anime, seasonal catalog, and genre/status filtering powered by **Jikan** & **AniList** APIs.
  - Skeleton loading placeholders and responsive adaptive layouts.
- **Media3 Video Player**:
  - Built-in **ExoPlayer (Media3)** supporting HLS (`m3u8`) and direct streams with episode switching and watch-progress tracking.
- **Authentication & Cloud Sync (Supabase + Google)**:
  - Native Google Sign-In via **Jetpack Credential Manager** and **Supabase OAuth/PKCE** (`animora://auth/callback`).
  - Persistent user sessions (`DataStore`) with automatic token refresh, favorites, watch history, and community reviews synced with **Supabase** and cached locally in **Room**.
- **Admin Source Management**:
  - Role-gated admin controls for managing anime streaming sources backed by Supabase Row-Level Security (`supabase_schema.sql`).

---

## Tech Stack

- **Language**: Kotlin (`2.4.21`)
- **UI**: Jetpack Compose, Material Design 3, Navigation Compose, Coil
- **Media Playback**: AndroidX Media3 (`ExoPlayer`, `HLS`, `UI`)
- **Networking**: Retrofit, OkHttp, Moshi
- **Persistence**: Room (with KSP), DataStore Preferences
- **Authentication & Backend**: Jetpack Credential Manager (`googleid`), Supabase REST/Auth, `supabase_schema.sql`
- **Build System**: Gradle (`9.3.1`), Android Gradle Plugin (`9.1.1`), Secrets Gradle Plugin (`2.0.1`)
- **Testing**: JUnit 4, Robolectric, Kotlin Coroutines Test

---

## Project Structure

```text
├── .github/workflows/build-apk.yml   # GitHub Actions CI/CD (tests, APK build & Release)
├── .env.example                      # Public template for environment variables
├── supabase_schema.sql               # Hardened Supabase PostgreSQL tables & RLS policies
├── build.gradle.kts                  # Root Gradle configuration
├── settings.gradle.kts               # Gradle repositories & module setup
└── app/
    ├── build.gradle.kts              # App dependencies, SDK config & Secrets plugin
    └── src/
        ├── main/java/com/example/
        │   ├── core/                 # Auth, i18n, networking (Jikan/AniList/Supabase), security
        │   ├── data/                 # Room entities/DAOs, DataStore session, repositories
        │   └── ui/                   # Compose theme, components, navigation & screens
        └── test/                     # Unit & Robolectric tests
```

---

## Configuration & Environment Variables

Sensitive keys must **never** be committed to Git. ANIMORA uses the **Secrets Gradle Plugin** reading from `.env` (gitignored) with `.env.example` as fallback.

1. Copy `.env.example` to `.env`:
   ```bash
   cp .env.example .env
   ```
2. Fill in your **public client** configuration values in `.env`:
   ```env
   SUPABASE_URL=https://your-project-ref.supabase.co
   SUPABASE_ANON_KEY=your_supabase_anon_publishable_key
   GOOGLE_WEB_CLIENT_ID=your_google_web_client_id.apps.googleusercontent.com
   ```
   > **Security note:** Never put a Supabase `service_role` key or Google OAuth `client_secret` in `.env` or Android client code.
3. Apply `supabase_schema.sql` in your **Supabase SQL Editor**, and configure the OAuth redirect URL `animora://auth/callback` in **Supabase → Authentication → URL Configuration**.

---

## Building & Testing Locally

### Prerequisites
- JDK 21 (or JDK 17+)
- Android SDK (compileSdk `36`, minSdk `24`, targetSdk `36`)
- Gradle `9.3.1`

### Build Debug APK
```bash
gradle assembleDebug
```
The generated APK is located at:
`app/build/outputs/apk/debug/app-debug.apk`

### Run Unit & Robolectric Tests
```bash
gradle :app:testDebugUnitTest
```

---

## Automated GitHub APK Builds

The included workflow (`.github/workflows/build-apk.yml`) automatically runs unit tests, builds `ANIMORA.apk`, uploads it as a Workflow Artifact, and publishes it to **GitHub Releases** on every push.

To include your Supabase & Google configuration in CI builds:
1. Open your GitHub repository **Settings → Secrets and variables → Actions**.
2. Add repository secrets:
   - `SUPABASE_URL`
   - `SUPABASE_ANON_KEY`
   - `GOOGLE_WEB_CLIENT_ID`
3. Under **Settings → Actions → General → Workflow permissions**, ensure **Read and write permissions** is enabled so the workflow can attach the APK to Releases.
