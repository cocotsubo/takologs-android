import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

// Clé de publication, toujours hors du dépôt : keystore.properties à la racine (ignoré par Git), ou ailleurs avec
// -PtakologsKeystore=/chemin/keystore.properties. `storeFile` se lit à partir du dossier de ce fichier.
val keystorePath = findProperty("takologsKeystore") as String?
val keystoreFile = keystorePath?.let { file(it) } ?: rootProject.file("keystore.properties")
if (keystorePath != null) require(keystoreFile.exists()) { "Clé de publication introuvable : $keystoreFile" }
val keystore = Properties().apply { if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) } }

android {
    namespace = "com.takohelp.takologs"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.takohelp.takologs"
        minSdk = 26
        targetSdk = 35
        versionCode = 6000
        versionName = "60.0"
    }

    signingConfigs {
        if (!keystore.isEmpty) create("publication") {
            storeFile = keystoreFile.resolveSibling(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sans la clé de publication, l'APK est signé avec la clé de debug : pour essayer, jamais pour publier.
            signingConfig = signingConfigs.findByName("publication") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { noCompress += "json" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Robolectric télécharge android-all à l'exécution : dépôt configurable (miroir) si besoin.
            (project.findProperty("robolectricRepo") as String?)?.let { url -> it.systemProperty("robolectric.dependency.repo.url", url) }
            // Rendu matériel : ombres et flous (RenderEffect) apparaissent dans les captures.
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            it.maxHeapSize = "3g"
            // Les classes de tests tournent côte à côte.
            it.maxParallelForks = (findProperty("testForks") as String?)?.toInt() ?: (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 3)
        }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    // Déjà embarquée par security-crypto : X25519, HKDF et ChaCha20-Poly1305 des messages (mêmes algorithmes que l'iPhone).
    implementation("com.google.crypto.tink:tink-android:1.8.0")
    // QR code d'invitation à une session partagée.
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.82.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.82.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-junit-rule:1.82.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
