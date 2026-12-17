# Poker Club · Android

Kotlin / Jetpack Compose / Material 3. The launcher is `app.ardxwe.table.MainActivity`.
No Node, Expo, WebView or JavaScript bundle is part of the app.

## Build and run

Open the repository root in Android Studio with JDK 17, Android SDK 35 and Build Tools 35.0.0.
Select an Android 8.0+ device or emulator, then Run. The Gradle wrapper also works from a shell with JAVA_HOME and ANDROID_HOME configured.

```sh
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows use `gradlew.bat` or `.\build-local.ps1`. The latter also detects a local JDK and SDK under .tools.
The debug APK is for testing. Updating an installed copy requires the same signing certificate and a higher version code.
Do not uninstall a copy with unsaved local data just to work around a signing mismatch.

## Data

- Join with a six-digit code or an older password. Creating a club generates a password with leading zeros preserved. Keep it private. Anyone with it can edit games.
- By default the app uses `https://ardxwe-table.netlify.app/api/club`. The settings button on the join screen changes the server. Debug builds support a local HTTP development server such as `http://10.0.2.2:5173` on an emulator. Use a separate test club. Changing servers signs out.
- Room stores a snapshot of the active club and separate local drafts per server and club. Drafts are not sent to the server. Selected avatars sync separately. A same-signature upgrade attempts to import the active session and drafts from the previous Android AsyncStorage database.
- Open or send read-only game and club links from the Android share sheet. The app supports short links (#s and #cs) and offline inline links (#g and #c). Import history from a shared snapshot when creating a club.
- Scores use chips left minus buy-ins times the unit. A blank stack is uncounted. Zero is a valid stack. An imbalance requires confirmation. Positive net is red and negative net green, matching the web club.

## Verification

JVM tests use an in-memory HTTP fixture on loopback. No real club is touched.
On-device checks: create a test club, save the code, add two players, pick a photo, reopen a draft offline, confirm an imbalance, inspect standings and history, share a game, and switch clubs to verify draft isolation.
