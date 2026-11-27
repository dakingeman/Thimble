buildscript {
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral() }
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21") }   // GeckoView 160 is built with Kotlin 2.4
}
plugins {
    id("com.android.application") version "9.5.1" apply false
}
