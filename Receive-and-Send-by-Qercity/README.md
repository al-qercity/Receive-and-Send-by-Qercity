# Receive & Send

**Receive & Send** is an offline file-transfer app for Android. It runs a small web portal on your Android phone so computers and other devices on the same Wi-Fi network or hotspot can exchange files with it through a browser.

## Features

- Receive files from a computer or phone browser onto your Android device.
- Share files selected in the app so trusted browsers can download them.
- Connect over local Wi-Fi or a mobile hotspot; no internet connection is required for local transfers.
- Open the portal using the `receive.local` address on networks that support local-name discovery, or use the backup IP address shown in the app.
- Protect browser access with a six-digit PIN and per-browser trust management.
- Optionally require approval on the phone before an incoming batch is uploaded.
- View, open, share, and delete received files.
- Choose a save folder and customize the app theme.
- No account, cloud storage, advertisements, or analytics.

## Security notice

The local web portal uses **HTTP, not HTTPS**. The PIN controls access to the portal, but it does **not** encrypt network traffic. Use Receive & Send only on a trusted private Wi-Fi network or hotspot. Do not expose the server to the public internet or use it on an untrusted network. Stop the server when you have finished transferring files.

## Getting started

1. Install and open **Receive & Send** on your Android phone.
2. Connect the phone and the browser device to the same Wi-Fi network, or connect the browser device to the phone's hotspot.
3. In Receive & Send, start the server on the Home screen.
4. On the other device, open the browser address shown in the app. Use the backup IP address if `receive.local` does not resolve.
5. Enter the six-digit PIN shown on the phone.
6. Use the browser's upload panel to send files to Android. To download files from Android, add them in the app's **Send** tab and use the browser's download panel.

## Build from source

### Requirements

- Android Studio with Android SDK Platform 37 installed.
- A JDK version supported by the Android Gradle Plugin used in this project.

### Build a debug APK

Open this project directory in Android Studio, allow Gradle to sync, then run the app on an emulator or connected Android device.

On macOS or Linux, you can also build from a terminal:

```bash
./gradlew assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Run the unit tests with:

```bash
./gradlew test
```

The app supports Android 7.0 (API 24) and newer.

## Release signing

A release build requires your own signing keystore. Keep the keystore and passwords out of Git. The release signing configuration reads these environment variables:

- `KEYSTORE_PATH` — path to your keystore (defaults to `my-upload-key.jks` in the project root).
- `STORE_PASSWORD` — keystore password.
- `KEY_PASSWORD` — key password.

Never commit signing keys, passwords, or other credentials to this repository.

## Project structure

```text
app/                    Android application source and resources
gradle/                 Gradle wrapper and version catalog
build.gradle.kts        Root Gradle build configuration
settings.gradle.kts     Project and module settings
```

## Notes

The web portal is intended for devices connected to the same local network as the Android phone. Browser behavior can vary by device and network configuration; use the backup IP address when local-name discovery is unavailable.
