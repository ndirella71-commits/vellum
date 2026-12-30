// Vellum — app module. Single-module Phase 0; feature modules can split out later.
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Optional Supabase configuration. Empty by default so the APK builds with no account.
val supabaseUrl: String = providers.gradleProperty("VELLUM_SUPABASE_URL").orElse("").get()
val supabaseAnonKey: String = providers.gradleProperty("VELLUM_SUPABASE_ANON_KEY").orElse("").get()

// Vellum version scheme: <version number>.<commit>.<attempt>, e.g. 1.0.38.1.
// Variables live in gradle.properties so every build uses the same numbering.
val vellumVersionNumber: String = providers.gradleProperty("vellum.version.number").orElse("1.0").get()
val vellumVersionCommit: String = providers.gradleProperty("vellum.version.commit").orElse("38").get()
val vellumVersionAttempt: String = providers.gradleProperty("vellum.version.attempt").orElse("1").get()
val vellumVersionName = "$vellumVersionNumber.$vellumVersionCommit.$vellumVersionAttempt"
val vellumVersionParts = vellumVersionNumber.split(".")
val vellumVersionCode: Int = run {
    val major = vellumVersionParts.getOrNull(0)?.toIntOrNull() ?: 1
    val minor = vellumVersionParts.getOrNull(1)?.toIntOrNull() ?: 0
    val commit = vellumVersionCommit.toIntOrNull() ?: 0
    val attempt = vellumVersionAttempt.toIntOrNull() ?: 0
    major * 1_000_000 + minor * 10_000 + commit * 100 + attempt
}

// Release signing key. The Vellum project key lives in app/vellum-release.p12; values can be
// overridden in keystore.properties or via VELLUM_KEYSTORE_* environment variables.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
fun signingValue(key: String, default: String): String =
    System.getenv("VELLUM_KEYSTORE_${key.uppercase()}") ?: keystoreProperties.getProperty(key) ?: default
val releaseStoreFile = rootProject.file(signingValue("storeFile", "app/vellum-release.p12"))

android {
    namespace = "com.vellum.reader"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vellum.reader"
        minSdk = 29
        targetSdk = 35
        versionCode = vellumVersionCode
        versionName = vellumVersionName

        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$supabaseAnonKey\"")
        buildConfigField("String", "VELLUM_VERSION_NUMBER", "\"$vellumVersionNumber\"")
        buildConfigField("String", "VELLUM_VERSION_COMMIT", "\"$vellumVersionCommit\"")
        buildConfigField("String", "VELLUM_VERSION_ATTEMPT", "\"$vellumVersionAttempt\"")
    }

    signingConfigs {
        create("release") {
            if (releaseStoreFile.exists()) {
                storeFile = releaseStoreFile
                storePassword = signingValue("storePassword", "vellum-release-2026")
                keyAlias = signingValue("keyAlias", "vellum")
                keyPassword = signingValue("keyPassword", "vellum-release-2026")
                storeType = signingValue("storeType", "PKCS12")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

// Room Gradle plugin tracks the schema directory as a task output, so cached KSP runs
// still restore the exported schema JSON.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.jsoup)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.json)
}
