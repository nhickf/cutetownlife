# mobile-release-kit R8 starter rules for KMP / Compose Multiplatform apps (Android release builds).
# Most libraries ship consumer rules (Koin, Ktor, Apollo, Room, kotlinx.serialization, Coil, DataStore);
# these cover what they can't know about your app. Prune what you don't use, and test any change with a
# real release build on a device: R8 problems only show at runtime.
# com.creativegrpcx.cutetownlife is the app's base package.

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# ---- kotlinx.serialization: @Serializable classes are looked up through their generated serializer()
# (Navigation keys saved on the back stack, DTOs, polymorphic types).
-keepclassmembers @kotlinx.serialization.Serializable class com.creativegrpcx.cutetownlife.** {
    static ** Companion;
    *** Companion;
    static **$* *;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.creativegrpcx.cutetownlife.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class com.creativegrpcx.cutetownlife.**
-keep,includedescriptorclasses class <1>$$serializer { *; }

# ---- Room (KMP): the generated database is created by reflection on Android (<Name>_Impl).
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class com.creativegrpcx.cutetownlife.**_Impl { *; }

# ---- Koin: modules are plain lambdas; ViewModels are created through their constructors.
-keep class * extends androidx.lifecycle.ViewModel { <init>(...); }

# ---- Ktor: the client engine is found with ServiceLoader on JVM/Android.
-keep class io.ktor.client.engine.** implements io.ktor.client.HttpClientEngineContainer
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
# Ktor 3.1's OkHttp engine brings okhttp-sse 4.12 while OkHttp may resolve to 5.x (no okhttp3.internal.Util).
# Harmless unless you open server-sent-event streams; delete if you do and fix the versions instead.
-dontwarn okhttp3.internal.Util

# ---- Apollo: generated operations/adapters are referenced directly. Keeping their names gives readable
# errors; narrow the package to where your generated code lives (Apollo's `packageName`).
-keepnames class com.creativegrpcx.cutetownlife.**.graphql.** { *; }

# ---- WorkManager (if used) instantiates workers by class name.
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
