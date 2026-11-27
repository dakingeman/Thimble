plugins {
    id("com.android.application")
}
// R329: three apps from one code base, picked in Android Studio's Build Variants or by the Gradle task name:
//  - thimble: the real browser, "Thimble", io.github.dakingeman.thimble (never change this ID once it is published)
//  - preview: "Thimble Preview" for testers, its own ID, so it sits beside the real Thimble
//  - lab: Claude's test app "Browser Lab" on the Odin. Its debug build has the test switches; release builds never do
android {
    namespace = "io.github.dakingeman.browserlab"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        minSdk = 29
        ndk { abiFilters += "arm64-v8a" }
        targetSdk = 34
        manifestPlaceholders["appLabel"] = "Thimble"
        manifestPlaceholders["appIcon"] = "@mipmap/ic_launcher"
        manifestPlaceholders["appRound"] = "@mipmap/ic_launcher_round"
    }
    // Debug builds on Emre's PC sign with the Browser Lab test key (Android's standard public debug key, password "android"),
    // so a test build made here installs over the one already on the Odin. Release builds are signed with the real key, never this.
    val labTestKey = rootProject.file("../../Browser Lab/test-key/debug.keystore")
    if (labTestKey.exists()) signingConfigs { getByName("debug") { storeFile = labTestKey; storePassword = "android"; keyAlias = "androiddebugkey"; keyPassword = "android" } }
    flavorDimensions += "app"
    productFlavors {
        create("thimble") {
            dimension = "app"
            applicationId = "io.github.dakingeman.thimble"
            // 1.0.0 = 10000, 1.0.1 = 10001, 1.1.0 = 10100: always higher than the last release
            versionCode = 10000
            versionName = "1.0.0"
        }
        create("preview") {
            dimension = "app"
            applicationId = "io.github.dakingeman.thimble.preview"
            manifestPlaceholders["appLabel"] = "Thimble Preview"
            versionCode = 528
            versionName = "Preview 4"
        }
        create("lab") {
            dimension = "app"
            applicationId = "io.github.dakingeman.browserlab"
            manifestPlaceholders["appLabel"] = "Browser Lab"
            manifestPlaceholders["appIcon"] = "@drawable/ic_lab"
            manifestPlaceholders["appRound"] = "@drawable/ic_lab"
            versionCode = 528
            versionName = "lab 528"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false }
    packaging { jniLibs { useLegacyPackaging = true } }      // keeps the engine's files packed: a smaller download
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.systemProperty("lab.shots", rootProject.file("shots").absolutePath) } } }
}
dependencies {
    implementation("org.mozilla.geckoview:geckoview-arm64-v8a:161.0.20261118180411")   // Firefox's engine (the Odin is arm64)
    implementation(files("libs/androidsvg-aar-1.4.aar"))   // draws Inlay's handheld picture (SVG)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")      // tests only: draws the overlay with Android's real drawing code
}
