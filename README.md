# Snapmap (Android)

Native Android app (Kotlin, Jetpack Compose) for discovering and sharing photo spots on a map.
Backend: Supabase (PostgreSQL + PostGIS, Auth, Storage). Map: **Google Maps** on phones with
Google Play services; on phones without them (e.g. Huawei) the app switches automatically to
MapLibre Native with OpenStreetMap data from OpenFreeMap, so the map works everywhere.

Version 1.0.0 (milestones M1 to M12 of the project plan).

## Features
| Who | Can do |
| --- | --- |
| Guest | Browse the map (clustered markers), list places near you or in the visible area, search by name, filter by category, open a place, view its photos full screen |
| Member | Everything a guest can, plus: sign up / log in / log out (session kept after restart), onboarding, profile with avatar, bio and own posts, edit profile, add a place (long-press the map), upload a post of 1 to 10 photos with a caption, report a place or a post |

Guests who try a member action get a "Log in to continue" prompt. The real access control is the
row-level security in the database, not the hidden buttons.

## Requirements
- Android Studio 2026.2 or newer (uses its bundled JDK; do not build with Java 8)
- Android SDK platform 37.1 (Gradle downloads it automatically)
- Any Android 8.0+ emulator or phone (Google Play services are not required)

## One-time setup
1. **Supabase**: create a project, then open *SQL Editor* and run both files in
   `supabase/migrations/` once, in name order. In *Authentication > Providers > Email*, turn
   **Confirm email off** (the app signs the user in right after sign-up) and set the minimum
   password length to 8.
2. Add to `local.properties` (this file is git-ignored; never commit keys):
   ```
   SUPABASE_URL=https://<project-ref>.supabase.co
   SUPABASE_PUBLISHABLE_KEY=<publishable / anon key>
   # Google Maps SDK for Android; without it the app uses the MapLibre map everywhere
   MAPS_API_KEY=<Google Cloud API key>
   # optional, only for the member-flow tests and seed scripts
   DEMO_ACCOUNT_EMAIL=<email of a test account>
   DEMO_ACCOUNT_PASSWORD=<its password>
   ```
   Never use the Supabase **service-role** key in the app. Without the URL and key the app
   still runs and shows a "not connected" message.

3. **Google Maps key** (Google Cloud Console, project "snapmap"): enable *Maps SDK for
   Android*, then under *Credentials* restrict the key to *Android apps*, package
   `edu.just.snapmap`, with the SHA-1 of each signing key that builds the app:
   - release (`snapmap-release.jks`): `D4:9B:2E:5F:11:74:39:61:13:7E:07:7E:7B:4A:53:5F:EA:95:7F:54`
   - debug (this PC's `~/.android/debug.keystore`): `E1:E2:AF:29:5F:12:7A:5B:2A:F0:51:B7:A7:9E:FD:2B:85:EF:06:93`

   and under *API restrictions* allow only *Maps SDK for Android*.

### Optional test data (database only, never in the app)
- `supabase/seed/test_pois.sql`: 12 Bay Area places (run in *SQL Editor*; the file shows the delete statement).
- `python supabase/seed/seed_demo_photos.py`: generated placeholder photos on 5 of those places,
  posted by the demo account through the normal RLS rules (needs `pip install pillow`).
  `--delete` removes them.

## Build
```
gradlew assembleDebug        # debug APK: app/build/outputs/apk/debug/
gradlew assembleRelease      # signed, R8-shrunk APK: app/build/outputs/apk/release/
```

### Release signing
The release build is signed with `snapmap-release.jks`, configured by `keystore.properties`
(both in the project root and both git-ignored):
```
storeFile=snapmap-release.jks
storePassword=...
keyAlias=snapmap
keyPassword=...
```
**Keep a private backup of both files.** An update to an installed app must be signed with the
same key. Without `keystore.properties` the release build is produced unsigned.

## Tests
| Command | What runs | Needs |
| --- | --- | --- |
| `gradlew testDebugUnitTest` | 73 JVM unit tests: ViewModels (with fakes in `src/test/.../testing`), mappers, error mapping, formatters | nothing |
| `gradlew connectedDebugAndroidTest` | 10 instrumented tests on a running emulator or phone: Supabase integration (read-only), the member flow (add place, post photos, report, failed upload leaves no files; cleans up after itself), and UI flows through the real app | Supabase keys; demo account for the member tests (skipped without it) |
| `python supabase/tests/smoke_test.py` | 30 backend checks of RLS, the PostGIS functions and Storage policies, using only the publishable key | Supabase keys; leaves two throwaway users (delete in *Authentication > Users*) |

The demo login is passed to the test runner only (see `testInstrumentationRunnerArguments` in
`app/build.gradle.kts`); it is never compiled into the app.

## Project layout
```
app/src/main/java/edu/just/snapmap/
  di/               AppContainer: creates the Supabase client, repositories and ContentEvents once
  core/             design system (theme, components), image compression, location, utilities
  data/remote/      Supabase client, SupabaseGateway, DTOs, mappers, error mapping
  data/repository/  one repository per feature; the only code that talks to Supabase
  domain/model/     plain models used by the UI
  ui/               screens + ViewModels by feature: map, poi, photo, auth, profile,
                    createpoi, upload, report, navigation
supabase/migrations/  database schema, PostGIS functions, RLS and storage policies
supabase/seed/        optional development data
supabase/tests/       backend smoke test (publishable key only)
```

## How the code fits together
- **Screens never call Supabase.** A screen talks to its ViewModel; the ViewModel calls
  repositories; repositories run every call through `SupabaseGateway.call`, which turns any
  exception into an `AppResult.Failure(AppError)`. Each `AppError` has one user-facing message
  in `strings.xml`, so no raw exception text reaches the user.
- **Dependency injection is manual.** `AppContainer` builds each object once. ViewModels get
  repositories through their constructors (see each `Factory`), so unit tests pass fakes.
- **Writes go through SQL functions** where several rows must change together: `create_poi`
  and `create_post` check login and inputs on the server. Uploads go to
  `photos/<user id>/<uuid>.jpg`; storage policies only allow a user's own folder.
- **Screens refresh each other through `ContentEvents`.** After a place or post is created, the
  repository emits an event; the map reloads and selects the new place, and an open place page
  reloads its photos.
- **Navigation** is type-safe (`ui/navigation/Routes.kt`). Member-only actions go through
  `requireMember` in `SnapmapNavHost`, which shows the log-in prompt to guests.
- **The map engine is chosen in `ui/map/SnapmapMap.kt`**: `GoogleSnapmapMap` (maps-compose with
  marker clustering) when Google Play services and a key are present, otherwise
  `MapLibreSnapmapMap`. Both take the same plain models and callbacks, so no screen knows which
  one is used. A map change must be made in both files.
- **Images** are re-encoded on the phone (`core/image/ImageCompressor`): EXIF rotation applied,
  location metadata dropped, 2048 px for posts and a 512 px square for avatars.

## Adding a feature (checklist)
1. SQL change: add a new file in `supabase/migrations/` (never edit an applied one), with RLS
   policies, then add checks to `supabase/tests/smoke_test.py`.
2. Repository method returning `AppResult`, plus its fake in `src/test/.../testing/Fakes.kt`.
3. ViewModel with a `Factory`, unit tests, then the screen and its route.
4. Strings in `res/values/strings.xml`, never hard-coded.

## Known limitations
- Places and posts can't be edited or deleted in the app yet (the RLS policies already allow
  owners to; it is UI work only).
- Reports are stored but there is no moderation screen: review them in the Supabase *Table
  editor* (the API deliberately can't read them).
- Two places very close together can have overlapping names on the Google map until you
  zoom in (Google's clustering only groups 4 or more markers).
- The emulator's GPS stays at the Googleplex (Mountain View); `adb emu geo fix` is ignored. Use
  the emulator's *Extended controls > Location* to move it.
- The release APK is about 53 MB because it includes MapLibre's native code for every CPU type.
  Publishing as an Android App Bundle (`gradlew bundleRelease`) lets Google Play ship each
  phone only its own.

## Troubleshooting
| Symptom | Cause / fix |
| --- | --- |
| "Snapmap is not connected to its server yet" | `SUPABASE_URL` / `SUPABASE_PUBLISHABLE_KEY` missing from `local.properties`; rebuild after adding them |
| Build fails with "unsupported class file" or Java 8 errors | Gradle is using the Java on PATH; use Android Studio's JDK (`File > Settings > Build Tools > Gradle > Gradle JDK`) |
| Sign-up works but the user isn't logged in | Email confirmation is on in Supabase; turn it off (setup step 1) |
| Release build crashes on start with `IllegalAccessError` | Don't restrict R8 with `optimization.packageScope`; let it optimize the whole app |
| Google map is blank grey, logcat says "Authorization failure" | The key's Android restriction doesn't list this build's SHA-1 (debug and release differ), or *Maps SDK for Android* isn't enabled |
| Huawei / no-Play phone shows the OpenStreetMap map | Expected: Google Maps needs Google Play services |
| Deleting a storage file silently does nothing | Storage needs a SELECT policy for the owner (migration `20261212000100`) |

## Library versions (checked 2026-12-12)
AGP 9.5.3, Gradle 9.6.0, Kotlin 2.5.0, Compose BOM 2026.12.00, supabase-kt 3.9.0 (Ktor 3.6.0),
MapLibre Android SDK 13.8.0, maps-compose 10.0.0, play-services-maps 20.1.0, Coil 3.7.0, navigation-compose 2.10.2.
See `gradle/libs.versions.toml`.
