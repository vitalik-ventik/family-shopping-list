# Keep data models & BuildConfig intact for R8 release builds
-keep class com.familyshopping.app.data.model.** { *; }
-keep class com.familyshopping.app.BuildConfig { *; }

# Keep ZXing / Firebase / Coroutines safe under R8
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn com.google.errorprone.annotations.**
