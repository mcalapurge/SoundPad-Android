plugins { id("com.android.application") }

android {
    namespace = "app.soundpad"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.soundpad"
        minSdk = 34
        targetSdk = 34
        // Goes up with every release, whatever the name says: Android refuses an update with a lower one.
        versionCode = 4
        versionName = "0.1.0-alpha"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The RG477V and the Apple-silicon emulator are both arm64.
        ndk { abiFilters += "arm64-v8a" }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    buildTypes {
        // ANDROID_SERIAL=emulator-5554 ./gradlew -Pcoverage :app:createDebugCoverageReport shows which lines the tests reach
        debug { enableUnitTestCoverage = hasProperty("coverage"); enableAndroidTestCoverage = hasProperty("coverage") }
        release {
            isMinifyEnabled = false
            // Signed with this computer's test key; use your own before publishing.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isReturnDefaultValues = true }
    lint { disable += setOf("OldTargetApi", "ExpiredTargetSdkVersion") }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}

// Tests never go to a real device: they would replace the app and its projects there.
tasks.configureEach {
    if (name.startsWith("connected") && name.endsWith("AndroidTest")) doFirst {
        if (!System.getenv("ANDROID_SERIAL").orEmpty().startsWith("emulator-")) throw GradleException("Tests run on the emulator only. Use tools/test.sh.")
    }
}
