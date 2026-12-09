# AURORA

AURORA is a native Android sunrise-alarm project: a calm, cinematic wake-up experience combining scenes, sound, gradual screen light and (in a later hardware integration step) Bluetooth smart lighting.

## Status
Foundation release 0.1.0: native Compose interface, six scene concepts, alarm scheduling foundation and CI debug-APK build. Audio/video playback, persistent alarm restoration, full-screen wake mode and DuoCo Strip BLE control remain planned milestones requiring device testing.

## Stack
- Kotlin + Jetpack Compose
- Android AlarmManager
- Bluetooth Low Energy integration planned for DuoCo Strip

## Build
Open in Android Studio (JDK 17, Android SDK 35) and sync Gradle. GitHub Actions builds `app/build/outputs/apk/debug/app-debug.apk` and publishes it as an artifact.

## Alarm behavior
Android can require the user to grant the **Alarms & reminders** special access before exact alarms can be scheduled. AURORA checks this and falls back to an inexact alarm if access is unavailable. See https://developer.android.com/develop/background-work/services/alarms.

## DuoCo Strip
The exact controller and BLE GATT protocol must be identified and tested before claiming compatibility. The current lighting screen is a UI placeholder and does not yet control the strip.

## Media licensing
No third-party media is bundled in this first commit. Add only assets whose licences permit redistribution inside an app, and record each asset in `MEDIA_CREDITS.md`. Do not hotlink arbitrary search results. Unsplash's standard licence is broad but excludes compiling its images to replicate a similar or competing service, so it will not be used as a bulk scene-library source.
