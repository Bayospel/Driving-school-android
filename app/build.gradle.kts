import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

fun props(name: String) = Properties().apply {
    val file = rootProject.file(name)
    if (file.exists()) file.inputStream().use { load(it) }
}

val local = props("local.properties")
val keystore = props("keystore.properties")

/** local.properties first, then environment variables (used by CI). */
fun secret(name: String): String =
    local.getProperty(name)?.takeIf { it.isNotBlank() } ?: System.getenv(name).orEmpty()

fun quoted(value: String) = "\"" + value.trim().replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.eu.drivingschool"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.eu.drivingschool"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "2.0.0"
        // Phones only: the game engine is large, so leave out the emulator builds.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        buildConfigField("String", "SUPABASE_URL", quoted(secret("SUPABASE_URL")))
        buildConfigField("String", "SUPABASE_ANON_KEY", quoted(secret("SUPABASE_ANON_KEY")))
    }

    signingConfigs {
        if (keystore.getProperty("storeFile") != null) {
            create("release") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Google's test ads.
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
        }
        release {
            manifestPlaceholders["admobAppId"] = "ca-app-pub-4318946226709527~9994569076"
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-4318946226709527/2311520176\"")
            // Turn on only after testing a minified build on a real phone.
            isMinifyEnabled = false
            // Without keystore.properties the release APK is built unsigned.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        // supabase-kt needs API 26; desugaring covers Android 7.x (API 24 and 25).
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        jniLibs.useLegacyPackaging = true // compressed, so the download is much smaller
    }
    // Godot keeps its imported files in assets/.godot, which Android would skip by default.
    androidResources {
        ignoreAssetsPattern = "!.svn:!.git:!.gitignore:!.ds_store:!*.scc:!CVS:!thumbs.db:!picasa.ini:!*~"
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore)
    implementation("androidx.work:work-runtime-ktx:2.10.0") // background check for new class comments

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation("androidx.compose.animation:animation") // version from the Compose BOM
    implementation(libs.compose.icons)

    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.storage)
    implementation(libs.play.ads)
    implementation(libs.ump)
    implementation(libs.godot)
    implementation(libs.androidx.fragment) // GameActivity's parent class
    implementation(libs.ktor.client.android)

    testImplementation(libs.junit)
}
