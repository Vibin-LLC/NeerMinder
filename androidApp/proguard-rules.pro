# NeerMinder Android R8 / ProGuard Rules

# Keep shared Kotlin Multiplatform models & kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keep class com.neerminder.shared.model.** { *; }
-keep class com.neerminder.shared.store.** { *; }
-keep class com.neerminder.shared.sync.** { *; }
-keep class com.neerminder.android.wear.WearWatchPrefs** { *; }
-keep class com.neerminder.android.sync.** { *; }

-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class * {
    *** Companion;
}

# Keep Wear OS Data Layer listener service & Glance widgets & Quick Tile & Workers
-keep class com.neerminder.android.wear.PhoneWearListenerService { *; }
-keep class com.neerminder.android.widget.** { *; }
-keep class com.neerminder.android.services.** { *; }

# Health Connect & Play Billing
-keep class androidx.health.connect.client.** { *; }
-keep class com.android.billingclient.api.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
