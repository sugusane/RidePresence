# RidePresence

RidePresence is an Android motorcycle-touring companion based on [Orbit RPC](https://github.com/shedaniel/orbit-rpc). It keeps Orbit's media-session detection (including YouTube Music) and adds in-app Google Navigation SDK routing in motorcycle mode.

## Features in this fork

- YouTube Music metadata from Android Media Sessions: track, artist, album art and playback state.
- In-app Google Navigation SDK with the `TWO_WHEELER` route mode.
- Live reached distance, remaining distance, route total, percentage and ETA from Navigation SDK route estimates.
- Current area label from road-snapped GPS coordinates using Android Geocoder.
- One touring Rich Presence containing destination/progress and the currently playing track.
- Local-only touring state. This fork does not upload or host a live map.

## Build requirements

- Android Studio with JDK 21.
- Android SDK Platform 37.
- A Google Cloud project with **Navigation SDK for Android** enabled and billing configured.
- A Google Maps Platform API key restricted to the Android app.

### Configure Google Navigation

1. Open the [Google Cloud Console](https://console.cloud.google.com/).
2. Enable **Navigation SDK for Android** for your project and attach a billing account.
3. Create an API key. Restrict it to Android apps and the Navigation SDK for Android API.
4. Add the following property to the root `local.properties` file, without removing the existing `sdk.dir` line:

   ```properties
   MAPS_API_KEY=YOUR_RESTRICTED_API_KEY
   ```

5. The debug application ID is `dev.sugusane.ridepresence.debug`. Use the debug SHA-1 from:

   ```powershell
   .\gradlew.bat signingReport
   ```

   Restrict the key to that package name and certificate fingerprint. Do not commit `local.properties` or the API key.

The manifest reads `MAPS_API_KEY` through the Gradle manifest placeholder. Without a real key, the project can compile with a placeholder, but Google Navigation cannot initialize on a device.

### Build the debug APK

From PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

APK output:

```
app\build\outputs\apk\debug\app-debug.apk
```

## First run

1. Install and open RidePresence.
2. Grant Notification Access so Android Media Sessions can expose YouTube Music playback metadata.
3. Sign in using the inherited Orbit account flow and enable presence sharing on the home screen.
4. Open **Start motorcycle touring**, enter a destination, and grant precise location permission.
5. Accept Google's Navigation SDK terms when prompted.
6. For more reliable navigation while the screen is off, open Android **App info → Permissions → Location** and choose **Allow all the time** when available. Google recommends this for background navigation accuracy on Android 14 and later. The Navigation SDK contributes the background-location permission through manifest merging, but the user still controls whether it is granted.
7. Start navigation. The app displays current location, reached/total distance, remaining distance, percentage and ETA. The touring Rich Presence also appends the currently playing media track when available.

The app does not collect or send a live-map URL. Location labels and route state are held locally and placed into the Discord activity while a touring session is active. Remember that Discord activity visibility depends on your Discord privacy and server settings.

## Motorcycle routing notice

Google's `TWO_WHEELER` route mode is intended for motorized two-wheeled vehicles such as motorcycles and scooters. Motorcycle routes may not always be optimal or available for every road. Always follow traffic signs, local restrictions and your own judgment; do not interact with the phone while riding. Stop safely before changing the destination or using the app.

## Discord transport status — important

This fork currently retains the inherited Orbit Discord Gateway and user-account token login so the initial touring signal can flow through the existing presence engine. The upstream Orbit README explicitly warns that automating a normal Discord user account is against Discord's Terms of Service. **This inherited transport is not the official Discord Social SDK RPC integration and should be treated as a temporary development blocker, not a recommended production setup.** Before public distribution or routine use, replace it with the official Discord Social SDK Android RPC flow and remove the inherited user-token login and storage.

## Upstream and licensing

This project is a fork of [shedaniel/orbit-rpc](https://github.com/shedaniel/orbit-rpc). Keep the upstream license, copyright notices, font license and attribution files intact when modifying or redistributing the project.
