plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.iamahmedgamal.reader"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.iamahmedgamal.reader"
        minSdk = 24
        targetSdk = 35
        versionCode = (project.findProperty("vcode") as String?)?.toInt() ?: 1
        versionName = "0.1." + ((project.findProperty("vcode") as String?) ?: "0")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Phone builds ship arm64 only (much smaller). The emulator test build keeps x86_64.
        if (project.hasProperty("arm64")) ndk { abiFilters += "arm64-v8a" }
    }
    signingConfigs {
        // Fixed throwaway key so test builds always install over each other. The Play upload key is separate and never committed.
        create("test") {
            storeFile = file("keys/test.jks"); storePassword = "testpass123"; keyAlias = "test"; keyPassword = "testpass123"
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("test")
            // Shrunk even in test builds so the APK fits private sharing limits and CI tests what ships.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            testProguardFiles("proguard-rules.pro")
        }
        release {
            // Shrinking stays off by default so a plain release build is reproducible and fast; pass
            // -Pminify to produce the small build that goes to a phone by message (size matters there).
            isMinifyEnabled = project.hasProperty("minify")
            isShrinkResources = project.hasProperty("minify")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST", "org/bouncycastle/pqc/**")
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.media:media:1.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // All free / Apache-2.0
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("com.github.adaptech-cz.Tesseract4Android:tesseract4android:4.7.0")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    implementation("net.dankito.readability4j:readability4j:1.0.8")
    // on-device voice: Apache-2.0 runtime, MIT wrapper. The AAR carries four ABIs; the arm64 filter
    // above is what keeps the other three out of the APK.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.23.2")
}
