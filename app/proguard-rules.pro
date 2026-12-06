-keep class com.iamahmedgamal.reader.** { *; }
-keep class com.tom_roush.** { *; }
-keep class com.googlecode.tesseract.** { *; }
-keep class net.dankito.readability4j.** { *; }
-keep class org.jsoup.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn **
-keep class kotlin.** { *; }
-keep class kotlinx.** { *; }
-dontwarn kotlin.**

# the bundled voice loads its model through onnxruntime reflection
-keep class ai.onnxruntime.** { *; }
