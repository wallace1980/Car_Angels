# LiteRT-LM is called from native code and inspects tool classes by reflection.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.ai.edge.litert.** { *; }

# Optional JPEG 2000 decoder of PDFBox. Only text is read with PDFBox; Android draws the pages.
-dontwarn com.gemalto.jp2.JP2Decoder

# ML Kit creates these by name. Without their constructors, text recognition fails in release builds only.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
