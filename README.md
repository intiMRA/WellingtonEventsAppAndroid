# What's on Welly (Android)

The Android version of the iOS app "What's on Welly": Wellington events as a list and on a map, festivals, and
Burger Wellington. Kotlin, Jetpack Compose and Material 3, built only with free and open-source libraries.

`PLAN.md` is the reference: architecture, libraries, data layer, features, permissions, and every deliberate
difference from the iOS app (§7).

## Build

Needs JDK 21 and the Android SDK.

```
./gradlew assembleDebug          # debug APK
./gradlew testDebugUnitTest lint # unit tests and lint
```

Category reports need two keys in `local.properties` (git-ignored); see `secrets.example.properties`. Without
them the app builds and runs, but a report can't be sent.

## Release

Pushing a `v<versionName>` tag on `main` runs `.github/workflows/release.yml`, which builds, tests, signs and
publishes the APK as a GitHub Release. The signing set-up and the repository secrets it needs are in `PLAN.md`
under "Releasing".

## Third-party licences

The licences of the libraries the app ships are generated at build time into the APK
(`res/raw/aboutlibraries.json`) and attached to each GitHub Release.
