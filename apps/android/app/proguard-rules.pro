# Los modelos guardados se leen por nombre de campo.
-keepclassmembers class mx.fame.app.nucleo.** { *** Companion; }
-keepclasseswithmembers class mx.fame.app.nucleo.** { kotlinx.serialization.KSerializer serializer(...); }
-dontwarn org.bouncycastle.**

