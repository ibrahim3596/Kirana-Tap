# RetailPOS V3 R8 / ProGuard rules

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.retailpos.app.**$$serializer { *; }
-keepclassmembers class com.retailpos.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.retailpos.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# Room entities, DAOs, and database
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers class com.retailpos.app.database.** { *; }

# Backup archive @Serializable models
-keep class com.retailpos.app.security.Backup** { *; }

# Supabase DTOs & cloud client contracts
-keep class com.retailpos.app.cloud.SupabaseSession { *; }
-keep class com.retailpos.app.cloud.CloudShopInfo { *; }
-keep class com.retailpos.app.cloud.CloudInviteInfo { *; }
-keep class com.retailpos.app.cloud.CloudMemberInfo { *; }
-keep class com.retailpos.app.cloud.CloudResult { *; }
-keep class com.retailpos.app.cloud.CloudResult$* { *; }
-keep class com.retailpos.app.cloud.SupabaseClient { *; }
-keep class com.retailpos.app.cloud.SyncOutboxWriter { *; }
-keep class com.retailpos.app.domain.SubscriptionSnapshot { *; }

# Razorpay native checkout SDK
-keepattributes *Annotation*
-keep class com.razorpay.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-dontwarn com.razorpay.**
