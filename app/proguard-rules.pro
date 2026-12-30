# Le code est public : les noms restent lisibles dans les rapports de plantage. Seul le code inutile est retiré.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# org.json et les modèles sont lus/écrits à la main : rien à conserver par réflexion.
-dontwarn org.jetbrains.annotations.**

# Appels : la page WebRTC parle à l'app par cette méthode, invisible pour R8.
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }

# security-crypto (Tink) : annotations de compilation absentes à l'exécution
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**
