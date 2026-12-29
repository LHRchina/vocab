# Keep Coil / AndroidSVG and Room output intact under R8.
-dontwarn org.xmlpull.v1.**
-dontwarn com.caverock.androidsvg.**
-keep class com.caverock.androidsvg.** { *; }
