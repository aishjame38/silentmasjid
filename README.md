# Silent Masjid

Native Android app that automatically enables Do Not Disturb mode while you are inside a configured mosque geofence and restores your previous sound state when you leave.

## Build

Open this repository in Android Studio, select the `app` module, and run it on an Android device. The app requires:

- Location permission
- Background location set to **Allow all the time**
- Do Not Disturb access
- A location-enabled Android device

In the app, stand at the mosque, tap **Set mosque at my current location**, choose a radius, then enable **Automatic silent mode**.

## Download the APK from GitHub

Each push builds a debug APK. On GitHub, open **Actions**, select **Build Android APK**, open the latest successful run, and download the `silent-masjid-debug-apk` artifact. Extract the ZIP on your phone and install `app-debug.apk`.