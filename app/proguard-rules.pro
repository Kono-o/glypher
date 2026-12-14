# Nothing SDK keep rules come from :glyph's consumer-rules.pro.
# kotlinx.serialization: keep generated serializers for the .glyph model.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class dev.glypher.core.model.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.glypher.core.model.**$$serializer { *; }
