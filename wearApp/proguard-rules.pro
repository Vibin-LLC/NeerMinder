# NeerMinder Wear OS R8 / ProGuard Rules

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keep class com.neerminder.shared.model.** { *; }
-keep class com.neerminder.shared.store.** { *; }
-keep class com.neerminder.wear.WearLocalPrefs** { *; }
-keep class com.neerminder.wear.WatchWearListenerService { *; }
-keep class com.neerminder.wear.*ComplicationService { *; }
-keep class com.neerminder.wear.HydrationTileService { *; }

-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class * {
    *** Companion;
}

-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
