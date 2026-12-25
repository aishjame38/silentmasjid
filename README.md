# Silent Masjid

Native Android app that automatically enables Do Not Disturb mode while you are inside a configured mosque geofence and restores your previous sound state when you leave.

## Build

Open this repository in Android Studio, select the `app` module, and run it on an Android device. The app requires:

- Location permission
- Background location set to **Allow all the time**
- Do Not Disturb access
- A location-enabled Android device

In the app, tap **Show nearby mosques**, select your mosque from the list, and choose a radius. Selecting a mosque turns on geofence automation; after the initial permission and mosque setup, the app silences the phone on arrival and restores the previous sound mode when you leave. If your mosque is missing from map data, stand at its entrance and tap **Use my current location instead**.

## Download the APK from GitHub

Each push builds a debug APK. On GitHub, open **Actions**, select **Build Android APK**, open the latest successful run, and download the `silent-masjid-debug-apk` artifact. Extract the ZIP on your phone and install `app-debug.apk`.