# Pertahankan model data Stocker untuk serialisasi/deserialisasi JSON
-keep class com.mastiwul.stocker.model.** { *; }

# Pertahankan penuh Apache POI & XMLBeans (wajib karena memakai reflection & TypeSystemHolder)
-keep class org.apache.poi.** { *; }
-keep class org.openxmlformats.** { *; }
-keep class org.etsi.** { *; }
-keep class org.w3.** { *; }
-keep class schemaorg_apache_xmlbeans.** { *; }
-keep class org.apache.xmlbeans.** { *; }
-keep class javax.xml.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.io.** { *; }
-keep class org.apache.commons.collections4.** { *; }
-keep class org.apache.logging.log4j.** { *; }

# Pertahankan TypeSystemHolder agar pembacaan/penulisan .xlsx tidak crash saat runtime
-keepclassmembers class * extends org.apache.xmlbeans.XmlObject {
    public static final org.apache.xmlbeans.SchemaType type;
}
-keepclassmembers class * {
    public static org.apache.xmlbeans.SchemaTypeSystem typeSystem;
}

# Pertahankan atribut & inner class untuk refleksi
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Abaikan kelas referensi opsional desktop/OSGi/XML-DSig dari Apache POI & Log4j
-dontwarn aQute.bnd.**
-dontwarn org.osgi.**
-dontwarn org.etsi.**
-dontwarn org.w3.**
-dontwarn org.apache.poi.**
-dontwarn org.apache.logging.log4j.**
-dontwarn org.openxmlformats.**
-dontwarn org.apache.xmlbeans.**
-dontwarn javax.xml.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn org.w3c.dom.**
-dontwarn org.slf4j.**
-dontwarn org.apache.commons.logging.**
-dontwarn org.apache.commons.compress.**
