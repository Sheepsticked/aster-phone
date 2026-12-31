# Development

The app is written in Kotlin with Jetpack Compose and uses the Linphone SDK for SIP.

## Build

You need JDK 17 or newer and the Android SDK with platform 37.

```sh
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleDebug
```

The APK is in `app/build/outputs/apk/debug/`. The debug app has a blue icon and installs next to the release app.

## Test

```sh
./gradlew testDebugUnitTest
```

These tests run without a phone. They also save a picture of every screen in `app/build/screenshots/`. The images in
`docs/screenshots/` are copies of some of them.

The layout of the Aster page is tested on a phone or an emulator:

```sh
./gradlew connectedDebugAndroidTest
```

## Sign a release

Create `~/.android-keys/asterphone-signing.properties`, or use another path with `-Pasterphone.signing=PATH`:

```properties
storeFile=/path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Then run `./gradlew assembleRelease`. Keep this file and the keystore outside the repository.

## How it stays reachable

The app does not use push notifications. A foreground service keeps the process running, so the SIP registrations stay
active. Android requires a notification for this service, and only the user can hide it.
