import java.io.File
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Where the upload key comes from, resolved once at configuration time. Nothing key-shaped is committed:
// CI decodes RAWI_KEYSTORE_B64 (an Actions secret) into a temp file, a local signed build can set
// RAWI_KEYSTORE_PATH to the same .jks, and the store password, key password and alias arrive as
// RAWI_STORE_PASSWORD, RAWI_KEY_PASSWORD and RAWI_KEY_ALIAS. With no key in the environment there is no
// upload signing config at all: debug builds fall back to the machine's own debug keystore and release
// builds stay unsigned. A build that cannot sign says so instead of inventing a key.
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
        // See signingKeyFile above: the upload key lives in the environment, never in the repository.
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
        debug {
            // The upload key when one is in the environment, so a test build and a release build of the same
            // commit carry the same certificate; otherwise the machine's own debug keystore signs it. A debug
            // APK signed by the machine key will not install over an older build signed by the upload key:
            // uninstall once, then the upload key keeps every later build installable.
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
            // Shrunk even in test builds so the APK fits private sharing limits and the build tests what ships.
            // -Pnominify skips R8 for a local smoke build: on the 2 GB box R8 alone runs longer than one command
            // slice, so the local loop needs a way past it. An APK meant for a phone is built without the flag.
            isMinifyEnabled = !project.hasProperty("nominify")
            isShrinkResources = !project.hasProperty("nominify")
            buildConfigField("boolean", "DEVICE_TTS", "false")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            testProguardFiles("proguard-rules.pro")
            // Native libraries stay packed compressed, which is how every test build so far was made:
            // the file fits inside what a private share can carry, and the platform unpacks them at
            // install. This used to arrive from the removed test-only variant, whose packaging block
            // applied to every variant; with the variant gone it is stated here, so the shape of a
            // build is explicit rather than a side effect. Removing it costs 15 MB of download and
            // buys nothing at install time.
            packaging { jniLibs { useLegacyPackaging = true } }
        }
        release {
            // Signed with the upload key when the environment carries one; otherwise the APK is unsigned.
            signingConfig = signingConfigs.findByName("upload")
            // Shrinking stays off by default so a plain release build is reproducible and fast; pass
            // -Pminify to produce the small build that goes to a phone by message (size matters there).
            isMinifyEnabled = project.hasProperty("minify")
            isShrinkResources = project.hasProperty("minify")
            buildConfigField("boolean", "DEVICE_TTS", "false")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // The voice that ships is the tiny-voca model, and it lives in the repository, so a release build has it.
// The check stays anyway: a build that would ship without a voice must fail here rather than reach a
// phone with nothing to read with. The piper voice this check used to require is gone: 63 MB of a voice
// that was rejected on the ear, kept only as a fallback, and a fallback that reads in a rejected voice is
// worse than a build that says it has none.
val voiceDir = layout.projectDirectory.dir("src/main/assets/voice/tinyvoca")
gradle.taskGraph.whenReady {
    val ships = allTasks.any { it.name.contains("Release") || it.name.contains("Bundle") }
    if (ships) {
        val missing = listOf("model.onnx", "model.json").filter { !File(voiceDir.asFile, it).isFile }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "The bundled voice is missing (" + missing.joinToString(", ") + ") in " + voiceDir.asFile +
                    ". A release build cannot ship a reader with no voice."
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
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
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
