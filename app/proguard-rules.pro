# GözDostum ProGuard / R8 Rules
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class com.gozdostum.core.ai.cloud.** { *; }
-keep class com.gozdostum.core.data.local.entity.** { *; }
