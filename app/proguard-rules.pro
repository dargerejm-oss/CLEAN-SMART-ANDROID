# Clean Smart : allègement de l'APK (R8). On enlève le code inutilisé sans renommer les classes,
# pour que tout ce qui est chargé par son nom (messagerie, services Android) continue de marcher.
-dontobfuscate

# Messagerie (javax.mail / Jakarta) : fournisseurs IMAP chargés par leur nom
-keep class javax.mail.** { *; }
-keep class com.sun.mail.** { *; }
-keep class javax.activation.** { *; }
-keep class com.sun.activation.** { *; }
-keep class myjava.awt.datatransfer.** { *; }
-dontwarn javax.mail.**
-dontwarn com.sun.mail.**
-dontwarn javax.activation.**
-dontwarn java.awt.**
-dontwarn javax.security.**

# Archives ZIP (Google Takeout) : compressions facultatives absentes
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.objectweb.asm.**

# Chiffrement du mot de passe (security-crypto / Tink)
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**

# L'appli elle-même (widget, travaux de nuit, service, récepteurs déclarés dans le manifeste)
-keep class com.jmdargere.cleansmart.** { *; }
