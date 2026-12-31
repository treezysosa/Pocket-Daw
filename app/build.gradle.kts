plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "studio.pocket"
    compileSdk = 35
    ndkVersion = "27.2.12479018"
    defaultConfig {
        applicationId = "studio.pocket.daw"
        minSdk = 29
        targetSdk = 35
        versionCode = 28
        versionName = "0.3.0-alpha7.1"
        externalNativeBuild.cmake.arguments += "-DANDROID_STL=c++_shared"
        externalNativeBuild.cmake.arguments += "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    val signingPath = providers.environmentVariable("POCKET_KEYSTORE").orNull
    if (signingPath != null) {
        val production = signingConfigs.create("production") {
            storeFile = file(signingPath)
            storePassword = providers.environmentVariable("POCKET_STORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("POCKET_KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("POCKET_KEY_PASSWORD").get()
        }
        buildTypes.getByName("release").signingConfig = production
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; prefab = true }
    externalNativeBuild.cmake {
        path = file("src/main/cpp/CMakeLists.txt")
        version = "3.22.1"
    }
}

dependencies {
    implementation(project(":engine"))
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.oboe:oboe:1.9.3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.compose.material3:material3")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}

// Use AGP's resolved location, which also honors CI-specific Android user homes.
val testCertificate = android.signingConfigs.getByName("debug").storeFile!!
tasks.register<Exec>("signTestApk") {
    dependsOn("assembleDebug", "assembleRelease")
    workingDir(rootDir)
    environment("POCKET_TEST_STORE", testCertificate.absolutePath)
    commandLine("bash", "tests/sign-test.sh")
}
