
import java.io.File
import java.io.FileInputStream
import java.util.Properties
import java.util.concurrent.TimeUnit

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "cl.triskeledu.aprendogame"

    compileSdk = 36

    defaultConfig {
        applicationId = "cl.triskeledu.aprendogame"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val keystorePropertiesFile = rootProject.file("keystore.properties")
    val keystoreProperties = Properties()
    if (keystorePropertiesFile.exists()) {
        keystoreProperties.load(FileInputStream(keystorePropertiesFile))
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                storeFile = file(keystoreProperties.getProperty("storeFile") ?: "../release-keystore.jks")
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.material3)

    // Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room3.runtime)
    ksp(libs.androidx.room.compiler)

    // Red y Microservicios (Retrofit + OkHttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)
    implementation("androidx.compose.material:material-icons-extended")

    // Reproductor de videos educativos
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    implementation("androidx.media3:media3-ui:1.6.1")

    // CameraX y lector QR
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)

    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    // OpenStreetMap y GPS
    implementation(libs.osmdroid.android)
    implementation(libs.play.services.location)

    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")

    // Detección de rostros y QR en fotografías
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")

    // Generación de códigos QR
    implementation("com.google.zxing:core:3.5.3")
}

tasks.withType<Test>().configureEach {
    jvmArgs("-Dfile.encoding=UTF-8")
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
    }
    addTestListener(object : TestListener {
        override fun beforeSuite(suite: TestDescriptor) {}
        override fun beforeTest(testDescriptor: TestDescriptor) {}
        override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) {}
        override fun afterSuite(suite: TestDescriptor, result: TestResult) {
            if (suite.parent == null) {
                println("Resultados de pruebas (${suite.name}): ${result.testCount} ejecutadas, ${result.successfulTestCount} pasadas, ${result.failedTestCount} fallidas, ${result.skippedTestCount} omitidas")
            }
        }
    })
}

abstract class SetupAdbReverseTask : DefaultTask() {
    @get:Input
    @get:Optional
    abstract val adbExecutablePath: Property<String>

    @TaskAction
    fun setupReverse() {
        val adbPath = adbExecutablePath.orNull ?: return
        val adbFile = File(adbPath)
        if (!adbFile.isFile) return

        runCatching {
            val devicesProc = ProcessBuilder(adbFile.absolutePath, "devices")
                .redirectErrorStream(true)
                .start()
            if (!devicesProc.waitFor(5, TimeUnit.SECONDS)) {
                devicesProc.destroyForcibly()
                return
            }
            val output = devicesProc.inputStream.bufferedReader().readText()
            val serials = output.lineSequence()
                .drop(1)
                .map { it.trim().split(Regex("\\s+")) }
                .filter { it.size >= 2 && it[1] == "device" }
                .map { it[0] }
                .toList()

            for (serial in serials) {
                val revProc = ProcessBuilder(
                    adbFile.absolutePath, "-s", serial, "reverse", "tcp:8080", "tcp:8080"
                ).redirectErrorStream(true).start()
                if (!revProc.waitFor(5, TimeUnit.SECONDS)) {
                    revProc.destroyForcibly()
                }
            }
        }
    }
}

val setupAdbReverse = tasks.register<SetupAdbReverseTask>("setupAdbReverse") {
    group = "install"
    description = "Configura adb reverse tcp:8080 tcp:8080 automáticamente en dispositivos conectados."
    adbExecutablePath.set(androidComponents.sdkComponents.adb.map { it.asFile.absolutePath })
    outputs.upToDateWhen { false }
}

tasks.matching { it.name == "preBuild" || it.name.startsWith("install") }.configureEach {
    dependsOn(setupAdbReverse)
}
