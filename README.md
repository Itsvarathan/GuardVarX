# GuardVarX · Android

![Build version](https://img.shields.io/badge/build-0.1.0-1864da) ![Android](https://img.shields.io/badge/Android-8.0%2B-147969) ![Kotlin](https://img.shields.io/badge/Kotlin-Compose-6045ce)

GuardVarX explores how nearby Android phones can exchange messages when internet access drops out. The prototype includes Bluetooth Low Energy, Wi-Fi Direct and local network transports. Delivery depends on nearby devices and radio conditions. **Do not rely on this prototype for emergency response.**

[Device support PDF](GuardVarX_Product_Specs_and_Device_Support.pdf) · [HTML specification](GuardVarX_Product_Specs_and_Device_Support.html) · [Android source](android/)

## How the pieces fit together

```mermaid
flowchart TD
  A[Compose screens] --> B[Guard service and relay manager]
  B <--> C[Local repository]
  B --> D[Bluetooth LE]
  B --> E[Wi-Fi Direct]
  B --> F[LAN signaling]
```

Start with [the transport package](android/app/src/main/java/com/guardvarx/app/transport/). Compare MeshRelayManager.kt with BleTransport.kt and WifiDirectTransport.kt to see where routing and radio-specific code live.

## Run a debug build

1. Open the **android** folder in Android Studio. Select JDK 17, install Android SDK 35 and let Gradle sync.
2. Connect an Android 8.0 or newer phone with USB debugging enabled. Select the **app** configuration and press **Run**.
3. For a peer test, repeat on a second phone. Enable Bluetooth and Wi-Fi, grant the requested nearby-device permissions and try a short message with mobile data off.

From the repository root on Windows, build the APK with PowerShell.

```powershell
Set-Location android
.\gradlew.bat assembleDebug
```

Find the debug APK under `app/build/outputs/apk/debug/`. On macOS or Linux, use `sh gradlew assembleDebug` from the Android folder.

## Development notes · 0.1.0

The [Gradle configuration](android/app/build.gradle.kts) declares version 0.1.0 (build 1). This source snapshot includes mesh relaying, file transfer and audio/video modules. No signed release is attached.
