plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "mx.fame.app"
    compileSdk = 36
    buildToolsVersion = "35.0.1"
    defaultConfig {
        applicationId = "mx.fame.prueba" // el mismo de la APK anterior: se instala encima y conserva los chats
        minSdk = 28
        targetSdk = 36
        versionCode = 17
        versionName = "3.4.1"
        buildConfigField("String", "CONEXION", "\"https://raw.githubusercontent.com/nfruti8-ops/fame-ai-engine/conexion/conexion.json\"")
    }
    signingConfigs {
        // La firma vive fuera del repositorio.
        System.getenv("KEYSTORE")?.let { ks ->
            create("fame") { storeFile = file(ks); storePassword = System.getenv("KEYSTORE_PASS"); keyAlias = System.getenv("KEY_ALIAS") ?: "prueba"; keyPassword = System.getenv("KEYSTORE_PASS") }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("fame")
        }
        // Igual que release, pero habla con un servidor en esta computadora. Solo para pruebas en emulador.
        create("local") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            buildConfigField("String", "CONEXION", "\"http://127.0.0.1:8085/conexion.json\"")
        }
        debug { signingConfig = signingConfigs.findByName("fame") ?: signingConfig }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlin { jvmToolchain(21); compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17); freeCompilerArgs.add("-opt-in=androidx.compose.animation.ExperimentalSharedTransitionApi,androidx.compose.foundation.ExperimentalFoundationApi,androidx.compose.ui.text.ExperimentalTextApi,androidx.compose.ui.ExperimentalComposeUiApi,androidx.compose.foundation.layout.ExperimentalLayoutApi") } }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { localeFilters += "es" }
    packaging { resources.excludes += listOf("META-INF/**", "org/bouncycastle/pqc/crypto/picnic/**", "org/bouncycastle/x509/**", "**/*.properties") }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "3g"; it.systemProperty("robolectric.pixelCopyRenderMode", "hardware"); it.systemProperty("roborazzi.test.record", "true"); it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2"); it.maxParallelForks = 2; it.systemProperty("fame.servidor", System.getenv("FAME_SERVIDOR") ?: "") } } }
    lint { checkReleaseBuilds = false }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.exifinterface:exifinterface:1.4.1")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.82")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.59.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.59.0")
    testImplementation("androidx.test.ext:junit:1.3.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
