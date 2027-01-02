# E&U Driving School: student app

Native Android (Kotlin, Jetpack Compose, Material 3). Package `com.eu.drivingschool`, minSdk 24, target/compile SDK 35.

## 1. Database (the web portal's Lovable Cloud database)

1. In the SQL editor run `supabase/RUN_THIS.sql`. It adds the code table, functions and triggers.
2. Run `supabase/exam_setup.sql`, then `supabase/public_v8.sql`.
3. Add the code to the website with `supabase/website_code_snippet.tsx`.
4. To remove a student's access: `update public.student_app_codes set revoked = true where user_id = '...';`
5. App secrets: the portal's `VITE_SUPABASE_URL` and publishable (anon) key. Never the service role key.

A student gets a code once an enrollment on their account is `paid` or `partial`. Accounts without a login (no `user_id`) get none.

## 2. Build with GitHub Actions (no computer needed)

1. Put this folder's contents at the root of a **new** GitHub repository, including the hidden `.github` folder.
2. Settings > Secrets and variables > Actions: add `SUPABASE_URL` and `SUPABASE_ANON_KEY`.
3. Actions > Android APK > Run workflow (it also runs on every push to `main`).
4. Open the finished run and download the `app-debug` artifact. Unzip it and install `app-debug.apk`.

## 3. Build in Android Studio

1. File > Open this folder, and let Gradle sync (needs JDK 17 or newer and SDK 35).
2. Add to `local.properties` (not committed):
   ```
   SUPABASE_URL=https://YOUR-PROJECT.supabase.co
   SUPABASE_ANON_KEY=YOUR-ANON-KEY
   ```
3. Build > Build Bundle(s) / APK(s) > Build APK(s). Newer Android Studio versions call this Build > Generate App Bundles or APKs > Generate APKs.
4. Output: `app/build/outputs/apk/debug/app-debug.apk`.

## 4. Release builds and signing

`./gradlew assembleRelease` works without a key, but the APK is **unsigned and cannot be installed**.

Create a keystore once:

```
keytool -genkeypair -v -keystore eu-release.jks -alias eu -keyalg RSA -keysize 2048 -validity 10000
```

Then create `keystore.properties` next to this README:

```
storeFile=eu-release.jks
storePassword=...
keyAlias=eu
keyPassword=...
```

- Both files are git-ignored. Back them up in two places. If you lose the key you cannot update installed copies (Play App Signing lets you reset an upload key, but not a key you distribute with yourself).
- CI does not sign releases. To add that, store the keystore base64-encoded as a secret and decode it in the workflow.
- **Google Play:** from 31 August 2026 new apps and updates must target API 36, and Play takes an `.aab` (`./gradlew bundleRelease`). This project targets 35, so raise `compileSdk`/`targetSdk` (and the Android Gradle plugin) before submitting.

## Public app, videos and ads

The app opens without an account. Visitors practise the theory test (not recorded, no screen lock) and drive the course. Run `supabase/public_v8.sql` once.

**Videos:** upload the file in Storage > `course-videos`, then add a row:

```sql
insert into public.app_videos (title, description, storage_path, position)
values ('Starting the car', 'Seat, mirrors and ignition', 'lesson1.mp4', 1);
```

Everyone sees the title. Only an enrolled student who has entered their code can play it.

**AdMob:** debug builds show Google's test ads; release builds use the live ids in `app/build.gradle.kts`. Rewarded unit (not wired in yet): `ca-app-pub-4318946226709527/7960121032`. Never tap your own live ads. Create the consent message under Privacy and messaging in AdMob.

**Before Google Play:** publish a privacy policy, declare ads in the Data safety form, raise the target API to 36, and check the Payments policy. Videos unlocked by a payment made outside the app are likely to be rejected, and the app must not link or direct users to pay.

## Theory exam

Run `supabase/exam_setup.sql`, then the two private question files. The question files contain the answers: keep them off GitHub.

Each attempt is a random 50 (least seen first), marked on the server, 45 minutes, pass mark 70% (`PASS_PERCENT` in `ExamsScreen.kt`). The screen is pinned during the exam, and leaving it submits automatically.

## The 3D driving test

Seven levels in landscape: Beginner, Learner, Turning roads, Sloping roads, Nigerian bad roads, Muddy road and city traffic. It is built with React Three Fiber and Rapier (source in `web3d/`) and runs inside the app in a WebView, with no internet needed.

The built files in `app/src/main/assets/drive3d/` are committed, so GitHub Actions needs no Node. After changing anything in `web3d/`:

```
cd web3d && npm install && npm test && npm run build
```

All levels are open for testing. To unlock them one by one, set `LOCK_LEVELS = true` in `web3d/src/main.jsx` and rebuild.

## How access control works

For videos and recorded exams: sign in with the website email and password, then enter the account's code once. The database checks payment, code and revocation on every request; the app re-checks each time it comes to the foreground. Missing registration details can be filled in or skipped, and only blank fields are ever written.

- Exam marking returns only the total, with five exams an hour.

## Versions

Kotlin 2.1.20 (Compose compiler and serialization plugins use the same version), AGP 8.7.3, Gradle 8.11.1, supabase-kt 3.1.4, Ktor 3.1.2. Upgrade Kotlin, Ktor and supabase-kt together.

## App layout (version 2)

Tabs: Dashboard, Bookings, 3D Lab, Account. Run `supabase/portal_v9.sql` after `public_v8.sql`; the comments at its end show how staff add instructors, set lessons per package, confirm bookings and update licence status.

The 3D simulator is the Godot 4.7 project in `game/`. Its exported files are committed in `app/src/main/assets`, so CI needs no Godot. After changing the game run `sh tools/export-game.sh`. It plays inside the app through `GameActivity`.

`app/src/main/res/drawable-nodpi/training_car.png` is a placeholder render. Replace it with a photo of a school car (transparent background) under the same name.

## Version 3

- Game: 3.4 km road (town, roundabout, market, expressway, bridge, bad road, village, hills), 20 missions.
- Your own models: put GLB files in `game/models/custom/` (names are listed in the README there).
  GitHub builds the game from `game/` on every push.
- Supervisor attendance: run `supabase/attendance_v10.sql`. The script shows how to add a supervisor.
- Class notifications: the phone checks about every 15 minutes (not instant push).
