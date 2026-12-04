# kotlinx.serialization: keep generated serializers for the network and cache models.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers @kotlinx.serialization.Serializable class nz.wellingtonevents.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class nz.wellingtonevents.app.**$$serializer { *; }
