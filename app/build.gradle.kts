import java.io.File
import java.util.Base64
import java.security.MessageDigest
import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Where the upload key comes from, resolved once at configuration time. Nothing key-shaped is committed:
// CI decodes RAWI_KEYSTORE_B64 (an Actions secret) into a temp file, a local signed build can set
// RAWI_KEYSTORE_PATH to the same .jks, and the store password, key password and alias arrive as
// RAWI_STORE_PASSWORD, RAWI_KEY_PASSWORD and RAWI_KEY_ALIAS. With no key in the environment there is no
// upload signing config at all: debug builds fall back to the machine's own debug keystore and release
// builds stay unsigned. A build that cannot sign says so instead of inventing a key.
// Explicit private test opt-in: never read or decode the production upload key for the isolated lab.
val isolatedLab = project.hasProperty("isolatedLab")
val paddleOcrLab = isolatedLab && project.hasProperty("paddleOcrLab")
require(!project.hasProperty("paddleOcrLab") || isolatedLab) { "Paddle OCR weights may only enter the isolated debug lab" }
val signingKeyFile: File? = if (isolatedLab) null else run {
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
    compileSdk = 36
    defaultConfig {
        applicationId = "com.iamahmedgamal.reader"
        manifestPlaceholders["displayLabel"] = "@string/app_name"
        minSdk = 24
        targetSdk = 36
        versionCode = (project.findProperty("vcode") as String?)?.toInt() ?: 1
        versionName = "0.1." + ((project.findProperty("vcode") as String?) ?: "0")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Phone builds ship arm64 only (much smaller). The emulator test build keeps x86_64.
        ndk { abiFilters += if (project.hasProperty("arm64")) setOf("arm64-v8a") else setOf("arm64-v8a", "x86_64") }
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
            if (isolatedLab) {
                applicationIdSuffix = ".lab"
                manifestPlaceholders["displayLabel"] = "@string/app_name_lab"
            }
            signingConfig = if (isolatedLab) signingConfigs.getByName("debug")
                else signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
            buildConfigField("boolean", "ISOLATED_LAB", isolatedLab.toString())
            buildConfigField("boolean", "PADDLE_OCR_LAB", paddleOcrLab.toString())
            // Shrunk even in test builds so the APK fits private sharing limits and the build tests what ships.
            // -Pnominify skips R8 for a local smoke build: on the 2 GB box R8 alone runs longer than one command
            // slice, so the local loop needs a way past it. An APK meant for a phone is built without the flag.
            isMinifyEnabled = !project.hasProperty("nominify")
            isShrinkResources = !project.hasProperty("nominify")
            buildConfigField("boolean", "DEVICE_TTS", "false")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            testProguardFiles("proguard-rules.pro")
            // Keep ordinary private debug APKs compact. The validation flag exercises uncompressed
            // 16K-aligned native entries as Play's generated release APK does. It does not bypass ELF checks.
            packaging { jniLibs { useLegacyPackaging = !project.hasProperty("verify16kPackaging") } }
        }
        release {
            // Signed with the upload key when the environment carries one; otherwise the APK is unsigned.
            signingConfig = signingConfigs.findByName("upload")
            buildConfigField("boolean", "ISOLATED_LAB", "false")
            buildConfigField("boolean", "PADDLE_OCR_LAB", "false")
            // Shrinking stays off by default so a plain release build is reproducible and fast; pass
            // -Pminify to produce the small build that goes to a phone by message (size matters there).
            isMinifyEnabled = project.hasProperty("minify")
            isShrinkResources = project.hasProperty("minify")
            packaging { jniLibs { useLegacyPackaging = false } }
            buildConfigField("boolean", "DEVICE_TTS", "false")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // The previously bundled TinyVoca model is NOT cleared by its author for client use.
    // The debug artifact and release resources must not silently distribute those weights.
    sourceSets.getByName("main").assets.setSrcDirs(emptyList<String>())
// The voice model must be read as a file descriptor (onnxruntime wants a path), and an aapt2-compressed
    // asset has none. Stored rather than deflated: it barely compresses anyway, and it keeps assets.openFd()
    // working, which is what OrtRunner copies from.
    androidResources { noCompress += listOf("onnx") }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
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
                t.systemProperty("rawi.voicePackTestArchive", (project.findProperty("voicePackTestArchive") ?: "").toString())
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
        // Static AAR is static on 64-bit ABIs; its 32-bit x86 variant brings a second shared ORT.
        // Never pick an arbitrary ORT binary. Explicitly exclude untested 32-bit lab architectures.
        jniLibs.excludes += setOf("**/x86/**", "**/armeabi-v7a/**")
        if (project.hasProperty("arm64")) jniLibs.excludes += "**/x86_64/**"
        resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST", "org/bouncycastle/pqc/**")
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    // the bundled voice: onnxruntime for Android, MIT-licensed, no account and no network at runtime
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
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
    implementation("com.github.adaptech-cz.Tesseract4Android:tesseract4android:4.8.0")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    implementation("net.dankito.readability4j:readability4j:1.0.8")
    // Keep the established JVM screenshot harness (Roborazzi under Robolectric).
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.26.0")
}

// English OCR is part of the offline APK, fetched from the upstream Apache-2.0 repository at build time
// rather than committing a multi-megabyte model to every work checkpoint. No runtime network is needed.
val englishOcrAssets = layout.buildDirectory.dir("generated/rawi-ocr-assets")
val prepareEnglishOcr by tasks.registering {
    val target = englishOcrAssets.map { it.file("tessdata/eng.traineddata") }
    outputs.file(target)
    val expected = "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2"
    inputs.property("modelSha256", expected)
    doLast {
        val output = target.get().asFile
        fun digest(f: File) = MessageDigest.getInstance("SHA-256").let { md ->
            f.inputStream().use { input -> val buf = ByteArray(65536); while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
            md.digest().joinToString("") { "%02x".format(it) }
        }
        if (!output.isFile || digest(output) != expected) {
            output.parentFile.mkdirs()
            val temp = File.createTempFile("eng-", ".part", output.parentFile)
            try {
                val connection = URI("https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/87416418657359cb625c412a48b6e1d6d41c29bd/eng.traineddata").toURL().openConnection()
                connection.connectTimeout = 15000
                connection.readTimeout = 45000
                connection.getInputStream().use { input -> temp.outputStream().use { out -> input.copyTo(out) } }
                check(digest(temp) == expected && temp.renameTo(output)) { "English OCR asset did not match the pinned SHA-256" }
            } finally { temp.delete() }
        }
    }
}
android.sourceSets.getByName("main").assets.srcDir(englishOcrAssets)
tasks.named("preBuild").configure { dependsOn(prepareEnglishOcr) }

// Stage only shareable assets. Keeping the previous research source in git preserves the existing
// collaboration history; no APK includes it unless a developer explicitly opts into private lab work.
val safeAssets = layout.buildDirectory.dir("generated/rawi-safe-assets")
val prepareSafeAssets by tasks.registering(Sync::class) {
    into(safeAssets)
    from("src/main/assets") { exclude("voice/**") }
}
android.sourceSets.getByName("main").assets.srcDir(safeAssets)
tasks.named("preBuild").configure { dependsOn(prepareSafeAssets) }
if (project.hasProperty("experimentalTinyVoca")) {
    val labAssets = layout.buildDirectory.dir("generated/rawi-lab-assets")
    val prepareLabAssets by tasks.registering(Sync::class) {
        into(labAssets)
        from("src/main/assets") { include("voice/**") }
    }
    android.sourceSets.getByName("debug").assets.srcDir(labAssets)
    tasks.named("preDebugBuild").configure { dependsOn(prepareLabAssets) }
}
// Do not create a public artifact before a commercially cleared narrator and device acceptance are
// established. Compiling release Kotlin remains available for engineering validation.
gradle.taskGraph.whenReady {
    val releaseArtifact = allTasks.any { it.name in setOf("assembleRelease", "bundleRelease", "packageRelease", "packageReleaseBundle") }
    if (releaseArtifact) throw GradleException("Rawi release blocked: the natural narrator requires verified model rights and Android listening/device acceptance. Debug tests remain available.")
}

// The pinned static Sherpa Android AAR is a reproducible build input, not downloaded on app launch.
val sherpaAar = layout.buildDirectory.file("generated/rawi-voice-runtime/sherpa-onnx-2.0.4.aar")
val prepareSherpa by tasks.registering {
    outputs.file(sherpaAar)
    val expected = "0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087"
    inputs.property("runtimeSha256", expected)
    doLast {
        val output = sherpaAar.get().asFile
        fun digest(file: File): String = MessageDigest.getInstance("SHA-256").let { md ->
            file.inputStream().buffered().use { input ->
                val buf = ByteArray(65536)
                while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }
        if (!output.isFile || output.length() != 42076452L || digest(output) != expected) {
            output.parentFile.mkdirs()
            val part = File.createTempFile("sherpa", ".part", output.parentFile)
            try {
                val con = URI("https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar").toURL().openConnection()
                con.connectTimeout = 20000; con.readTimeout = 60000
                con.getInputStream().use { input -> part.outputStream().use { output -> input.copyTo(output) } }
                check(part.length() == 42076452L && digest(part) == expected && part.renameTo(output)) { "Sherpa runtime integrity mismatch" }
            } finally { part.delete() }
        }
    }
}
dependencies {
    implementation(files(sherpaAar).builtBy(prepareSherpa))
    implementation("org.apache.commons:commons-compress:1.27.1")
}
tasks.named("preBuild").configure { dependsOn(prepareSherpa) }

if (paddleOcrLab) {
    val root = file(project.findProperty("paddleOcrAssets")?.toString() ?: error("Pass the verified Paddle OCR lab asset root"))
    val expected = mapOf(
        "det.onnx" to "a431985659dc921974177a95adcfbb90fd9e51989a5e04d70d0b75f597b6e61d",
        "rec.onnx" to "799113ebf267fbe742deb99eb36e8d42c9ddc5291ceacf92add41b4d52a59110",
        "chars.json" to "14cd61f82060316d6a30cd51e5a2d430eb4e667b0fbf288157225250e9ed8c7a"
    )
    expected.forEach { (name, digest) ->
        val model = root.resolve("paddle-ocr-lab/$name")
        val actual = MessageDigest.getInstance("SHA-256").digest(model.readBytes()).joinToString("") { "%02x".format(it) }
        check(actual == digest) { "Paddle OCR lab asset hash mismatch: $name" }
    }
    android.sourceSets.getByName("debug").assets.srcDir(root)
}
