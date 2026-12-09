# Release build (phone only)

`gradlew assembleRelease` (APK, phones only) or `gradlew bundleRelease` (AAB for Google Play, phone and emulator ABIs; Play gives each phone only its own part) builds the
arm64-v8a-only app. The adb speed test and the smoke hook are debug-only.

## Signing key (do this once, yourself)

The key and its passwords never go in this repo. Keep a backup of the .jks file: without it you
cannot update the app on Google Play (with Play App Signing it is only your upload key, which
Google can reset).

1. Create the key (keytool comes with Android Studio's JDK); it asks for the passwords:

       "C:\Program Files\Android\Android Studio\jbr\bin\keytool" -genkeypair -v -keystore %USERPROFILE%\.tsp-unbroken\upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000

2. Create `%USERPROFILE%\.tsp-unbroken\keystore.properties` (outside the repo):

       storeFile=C:/Users/<you>/.tsp-unbroken/upload.jks
       storePassword=...
       keyAlias=upload
       keyPassword=...

   (Or point the TSP_SIGNING environment variable at a properties file elsewhere.)

3. `gradlew bundleRelease` now signs `app/build/outputs/bundle/release/app-release.aab`.
   Without the file the build still works but is unsigned.

Before each upload raise `versionCode` (and `versionName`) in app/build.gradle.kts.

## Checking the shrunk release on the emulator

The release build is shrunk by R8 (`app/proguard-rules.pro` keeps what Python calls by name).
To try it on the emulator before publishing: `.\gradlew.bat assembleRelease -PemulatorRelease=true`
builds it with the emulator ABI and the debug key. Never upload that file.
