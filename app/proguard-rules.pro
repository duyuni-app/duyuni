# Strip debug/verbose/info/warn/error logs in release builds
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
    public static *** w(...);
    public static *** e(...);
}

# Preserve line numbers for crash debugging while hiding original file names
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute Source

# Standard attributes needed for Kotlin, Coroutines, Reflection, and Annotations
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# App data models & Room entities
-keep class com.duyuni.app.model.** { *; }
-keep class com.duyuni.app.data.UserSession { *; }
-keep class com.duyuni.app.data.ReleaseAsset { *; }
-keep class com.duyuni.app.data.UpdateInfo { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}

# ViewModel & AndroidViewModel constructors used via reflection by viewModel()
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}

# Compose & Credential Manager / Google Identity
-keepclassmembers class androidx.compose.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Firebase Auth & Firestore
-keepattributes Exceptions
-keep class com.google.firebase.auth.** { *; }
-keep class com.google.firebase.firestore.** { *; }
-dontwarn com.google.firebase.**

# OkHttp / Retrofit / Conscrypt / Annotations optional compile-time references
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
