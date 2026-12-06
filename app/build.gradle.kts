import java.io.File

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
    // A test-only flag that can never be turned on for release: the build fails here, at configuration
    // time, before anything is produced. A comment would not stop it; this does.
    if (project.hasProperty("deviceTts") && gradle.startParameter.taskNames.any { it.contains("Release", true) }) {
        error("deviceTts is a test-only flag: the phone's own TTS must never be in a release build")
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("test")
            // Shrunk even in test builds so the APK fits private sharing limits and the build tests what ships.
            // -Pnominify skips R8 for a local smoke build: on the 2 GB box R8 alone runs longer than one command
            // slice, so the local loop needs a way past it. An APK meant for a phone is built without the flag.
            isMinifyEnabled = !project.hasProperty("nominify")
            isShrinkResources = !project.hasProperty("nominify")
            buildConfigField("boolean", "DEVICE_TTS", "false")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            testProguardFiles("proguard-rules.pro")
        }
        // A test-only variant that may use the phone's own TTS, which Ahmed ruled out for the product.
        // The artifact says "test" in its name and the release variant refuses to configure with the flag on,
        // so the device voice cannot reach a build that ships.
        create("devicetts") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"  // the artifact says what it is
            isMinifyEnabled = false
            isShrinkResources = false
            // the signing config comes from initWith(debug): the same throwaway key, so it installs over
            // the debug build without an uninstall
            matchingFallbacks += listOf("debug", "release")
            buildConfigField("boolean", "DEVICE_TTS", "true")
            // arm64 only: this is a test build for a real phone, and the x86 system images and
            // the 32-bit libs are dead weight that push the file past Drive's 25 MB upload cap
            ndk { abiFilters += listOf("arm64-v8a") }
            // the native libs are packed compressed so the whole file fits Drive's 25 MB upload cap;
            // the platform unpacks them at install, which is the normal behaviour for this packaging mode
            packaging {
                jniLibs { useLegacyPackaging = true }
                // the app only ever loads the Arabic OCR model (Ocr.kt, OcrTool.kt: "ara"), so the
                // English one is 2 MB of dead weight in this test build
                resources { excludes += "assets/tessdata/eng.traineddata" }
            }
            // Gradle already names this variant's file after its build type (app-devicetts.apk) and the
            // applicationIdSuffix puts ".test" on the package, so it says what it is without help. A
            // setProperty("archivesBaseName") here was project-wide, not per build type: it renamed the
            // ordinary debug build to rawi-test-devicetts-debug.apk, so a file that was the normal build
            // looked like the test build meant for a phone. Removed.
        }
        release {
            // Shrinking stays off by default so a plain release build is reproducible and fast; pass
            // -Pminify to produce the small build that goes to a phone by message (size matters there).
            isMinifyEnabled = project.hasProperty("minify")
            isShrinkResources = project.hasProperty("minify")
            buildConfigField("boolean", "DEVICE_TTS", "false")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // The bundled voice is not in the repository: 63 MB of weights are fetched by tools/fetch-model.sh and
// pinned by checksum there. A build that would ship therefore fails loudly when the voice is missing,
// the same way the native app fails without its config; a debug build proceeds without it and reads
// with no bundled voice, which is the old behaviour and never a silent release.
val piperDir = layout.projectDirectory.dir("src/main/assets/piper")
gradle.taskGraph.whenReady {
    val ships = allTasks.any { it.name.contains("Release") || it.name.contains("Bundle") }
    if (ships) {
        val missing = listOf("ar_JO-clartts-medium.onnx", "ar_JO-clartts-medium.onnx.json")
            .filter { !File(piperDir.asFile, it).isFile }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "The bundled voice is missing (" + missing.joinToString(", ") + ") in " + piperDir.asFile +
                    ": run tools/fetch-model.sh. A release build cannot ship a reader with no voice."
            )
        }
    }
}

// The voice model must be read as a file descriptor (onnxruntime wants a path), and an aapt2-compressed
    // asset has none. Stored rather than deflated: it barely compresses anyway, and it keeps assets.openFd()
    // working, which is what OrtRunner copies from.
    androidResources { noCompress += listOf("onnx") }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // one JVM per test class and no parallelism: the renderer is not safe to share, and a single
            // JVM keeps the memory picture simple on a runner
            all { t ->
                // The render tests hold a Compose tree, a Robolectric Android runtime and the screenshot
                // encoder in one JVM. On the 2 GB build box the default heap gets the process OOM-killed,
                // so the ceiling is stated rather than inherited. A bigger box can raise it with -PtestHeap.
                t.maxHeapSize = (project.findProperty("testHeap") as String?) ?: "640m"
                t.systemProperty("screens", (project.findProperty("screens") ?: "false").toString())
                t.systemProperty("roborazzi.test.record", "true")
                t.systemProperty("roborazzi.output.dir",
                    File(layout.buildDirectory.get().asFile, "screenshots").absolutePath)
                t.forkEvery = 1
                t.maxParallelForks = 1
            }
        }
    }
    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST", "org/bouncycastle/pqc/**")
    }
}

dependencies {
    // the bundled voice: onnxruntime for Android, MIT-licensed, no account and no network at runtime
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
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
    // Frames of the real screens on the JVM: there is no phone and no emulator on the build box, and
    // Paparazzi wants a Kotlin 2.0 build, which this is not. Roborazzi renders the real composables under
    // Robolectric. Only used by the screenshots workflow.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.26.0")
}
