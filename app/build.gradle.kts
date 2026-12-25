plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.aaftab.orion"
    buildFeatures { viewBinding = true }
    compileSdk = libs.versions.sdk.get().toInt()
    buildToolsVersion = libs.versions.buildTools.get()
    defaultConfig {
        applicationId = "com.aaftab.orion"
        minSdk = 31
        targetSdk = libs.versions.sdk.get().toInt()
        versionCode = 12
        versionName = "0.1.2"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    testOptions.unitTests.all {
        it.maxParallelForks = 1
    }
}

dependencies {
    implementation(libs.coroutines)
    testImplementation(libs.junit)
}

// Opt-in local evaluation only. No native runtime or model enters release builds.
val wakePrototype = providers.gradleProperty("orionWake").orNull == "true"
android.sourceSets.getByName("release").kotlin.directories.add("src/manual/java")
if (wakePrototype) {
    android.sourceSets.getByName("debug").manifest.srcFile("src/wake/AndroidManifest.xml")
    android.sourceSets.getByName("debug").kotlin.directories.add("src/wake/java")
    android.sourceSets.getByName("debug").res.directories.add("src/wake/res")
    val cache = rootProject.file(".tools/kws")
    android.defaultConfig.testInstrumentationRunner = "com.aaftab.orion.WakeBenchmark"
    android.sourceSets.getByName("androidTest").kotlin.directories.add("src/wakeDeviceTest/java")
    android.sourceSets.getByName("androidTest").assets.directories.add(rootProject.file(".tools/wake-fixtures").path)
    check(cache.resolve("arm64.aar").isFile) { "Run scripts/prepare-wake first" }
    android.sourceSets.getByName("testDebug").kotlin.directories.add("src/wakeTest/java")
    android.sourceSets.getByName("debug").assets.directories.add(cache.resolve("assets").path)
    dependencies { debugImplementation(files(cache.resolve("arm64.aar"))) }
} else {
    android.sourceSets.getByName("debug").kotlin.directories.add("src/manual/java")
}
