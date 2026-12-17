import java.io.File
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
    id("app.cash.paparazzi")
}

// Where the upload key comes from, resolved once at configuration time. Nothing key-shaped is in this
// repository: CI decodes RAWI_KEYSTORE_B64 (an Actions secret on this private repo) into a temp file, or
// RAWI_KEYSTORE_PATH points at the .jks, and RAWI_STORE_PASSWORD / RAWI_KEY_PASSWORD / RAWI_KEY_ALIAS carry
// the rest. With no key in the environment there is no upload signing config at all: release stays unsigned
// and debug falls back to the machine's debug keystore. A build that cannot sign says so, it does not invent a key.
val signingKeyFile: File? = run {
    val b64 = System.getenv("RAWI_KEYSTORE_B64")
    val path = System.getenv("RAWI_KEYSTORE_PATH")
    when {
        !b64.isNullOrBlank() -> {
            val out = File(System.getProperty("java.io.tmpdir"), "rawi-upload.jks")
            out.writeBytes(Base64.getMimeDecoder().decode(b64))
            out
        }
        !path.isNullOrBlank() -> File(path).takeIf { it.isFile }
        else -> null
    }
}

android {
    namespace = "com.rawi.reader"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.rawi.reader"
        minSdk = 26
        targetSdk = 34
        versionCode = 5
        versionName = "1.2.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // sherpa-onnx ships native libs for several ABIs; arm64 covers real phones
        // and keeps the debug APK small. Piper loading is guarded: on other ABIs
        // the app still works with Shakir / the system TTS engine.
        ndk {
            // Phones are arm64. An emulator is x86_64, so a device proof builds with -Pabi=x86_64;
            // the sherpa-onnx AAR ships both, so the same code runs on either.
            abiFilters += (project.findProperty("abi") as String? ?: "arm64-v8a")
        }
    }

    signingConfigs {
        if (signingKeyFile != null) {
            create("upload") {
                storeFile = signingKeyFile
                storePassword = System.getenv("RAWI_STORE_PASSWORD")
                keyAlias = System.getenv("RAWI_KEY_ALIAS")
                keyPassword = System.getenv("RAWI_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Signed with the upload key when the environment carries one; otherwise the APK is unsigned.
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            // The upload key when one is in the environment, so a test build and a release build of the same
            // commit carry the same certificate; otherwise the machine's own debug keystore signs it.
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // Belt and braces: if any Tesseract4Android coordinate ever resolves to two modules
            // again, the shared libjpeg must not fail the merge.
            pickFirsts += "**/libjpeg.so"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-service:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Local persistence: library + exact resume position
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Article extraction (paste a link -> clean text)
    implementation("org.jsoup:jsoup:1.18.1")

    // PDF text extraction (Android port of Apache PDFBox)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    // On-device OCR for scanned Arabic PDFs. Chosen over ML Kit because it runs with no Play
    // Services and reports a confidence per word, which is what lets an unreadable page be refused
    // instead of read aloud. The Arabic model ships in assets/tessdata.
    // JitPack's root coordinate pulls both the plain and the OpenMP module, and the two ship the
    // same libjpeg.so, which fails the native-lib merge. The submodule coordinate names exactly one.
    implementation("com.github.adaptech-cz.Tesseract4Android:tesseract4android:4.7.0")

    // MediaSession / lock-screen + Bluetooth controls (no ExoPlayer needed:
    // audio comes from TTS engines, not a media player)
    implementation("androidx.media:media:1.7.0")

    // tar.bz2 extraction for Piper voice model downloads
    implementation("org.apache.commons:commons-compress:1.26.1")

    // Offline neural TTS (Piper voices) via sherpa-onnx, bundled as a local AAR
    // in app/libs (not on Maven Central). If the AAR is removed, PiperEngine
    // reports NOT_INSTALLED and the app falls back to system TTS.
    // Kotlin DSL has no map form: a local AAR is a file dependency, and the flatDir repository above
    // does not take part in it. Same artifact, same name, and it is the published v2.0.3 AAR.
    implementation(files("libs/sherpa-onnx-2.0.3.aar"))

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // WebSocket client for the Shakir (Edge neural) engine. Apache-2.0.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
