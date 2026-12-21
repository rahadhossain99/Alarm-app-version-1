-keep class com.rahat.glassalarm.data.** { *; }
-keep class com.rahat.glassalarm.engine.** { *; }
-keep enum com.rahat.glassalarm.** { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
}
-keep class org.json.** { *; }
-dontwarn kotlin.**
