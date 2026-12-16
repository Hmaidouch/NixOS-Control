# Keep sshj classes because the library performs reflection and class lookup
# for key providers, key exchange algorithms and transport implementations.
-keep class net.schmizz.** { *; }
-keep class com.hierynomus.** { *; }
-dontwarn net.schmizz.**
-dontwarn com.hierynomus.**

# BouncyCastle is registered as a JCA Security provider at runtime.
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
-dontwarn java.awt.**

# Optional dependencies referenced by sshj / BouncyCastle that are not shipped.
-dontwarn org.slf4j.**
-dontwarn com.jcraft.**
-dontwarn net.i2p.**
-dontwarn org.apache.**

# Room generated database implementations and entities.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
