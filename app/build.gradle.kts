import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

val local: Properties = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText.map { Properties().apply { load(it.reader()) } }.getOrElse(Properties())
val tmdbKey: String = local.getProperty("tmdb.key", "")
val releaseStore: String? = local.getProperty("release.store")

android {
    namespace = "com.melihgurlek.ticket"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.melihgurlek.stub"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "0.2.0"
        // Ships inside the APK. Fine for personal use, not for a public release.
        buildConfigField("String", "TMDB_KEY", "\"$tmdbKey\"")
    }

    // The key and its password stay outside git. Losing them means a new install, so they are backed up elsewhere.
    signingConfigs {
        if (releaseStore != null) create("release") {
            storeFile = file(releaseStore)
            storePassword = local.getProperty("release.password")
            keyAlias = "stub"
            keyPassword = local.getProperty("release.password")
        }
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        // Own package and data, so checks can wipe state without touching a real install.
        create("verify") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".verify"
            matchingFallbacks += listOf("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions.unitTests.isIncludeAndroidResources = true
}

// Kept in git: a later database change needs the old shape to migrate from.
room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
