---
description: Automatically install the latest debug APK onto the connected ADB device after every successful Android debug build.
---

# Auto-Install Debug APK Policy

- **Install After Build:** Whenever `:app:assembleDebug` (or a full Gradle build producing `app/build/outputs/apk/debug/app-debug.apk`) succeeds, immediately check `adb devices -l` and install the APK onto the connected device with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
- **Fallback for Streamed Install Failures:** If `adb install -r` fails (for example with an empty error on Nokia 8.1), retry with `adb install -r --no-streaming app/build/outputs/apk/debug/app-debug.apk`.
- **No Device Attached:** If `adb devices` shows no connected device or emulator, note that in the summary instead of failing the task.
