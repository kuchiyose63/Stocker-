# Pertahankan model data Stocker untuk serialisasi/deserialisasi JSON
-keep class com.mastiwul.stocker.model.** { *; }

# Aturan wajib untuk Apache POI (Ekspor/Impor Excel .xlsx)
-keep class org.apache.poi.** { *; }
-keep class org.openxmlformats.** { *; }
-keep class org.etsi.** { *; }
-keep class org.w3.** { *; }
-keep class schemaorg_apache_xmlbeans.** { *; }
-keep class javax.xml.** { *; }
-keep class org.apache.xmlbeans.** { *; }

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
