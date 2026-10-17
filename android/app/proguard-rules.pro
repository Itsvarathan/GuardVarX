# GuardVarX ProGuard / R8 Rules

# Preserve Kotlin reflection & coroutines
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep Compose Runtime
-keep class androidx.compose.** { *; }

# Keep Data Models and JSON serialization
-keep class com.guardvarx.app.data.** { *; }

# Keep Transport & Cryptographic classes
-keep class com.guardvarx.app.transport.** { *; }

# Keep Android Services and Receivers
-keep public class com.guardvarx.app.transport.GuardService { *; }
-keep public class com.guardvarx.app.MainActivity { *; }

# Keep system classes used by Bluetooth and Wi-Fi Direct
-dontwarn android.bluetooth.**
-dontwarn android.net.wifi.p2p.**
