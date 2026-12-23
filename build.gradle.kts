buildscript {
    dependencies {
        // Kotlin est intégré au plugin Android 9 ; cette ligne fixe sa version (identique au plugin Compose ci-dessous).
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("io.github.takahirom.roborazzi") version "1.82.0" apply false
}
