plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("kapt")
}

// Optional public Worker origin, not a secret.
val westGateway = System.getenv("WEST_GATEWAY_URL").orEmpty().trim().trimEnd('/')
require(westGateway.isEmpty() || Regex("https://[a-z0-9-]+\\.[a-z0-9-]+\\.workers\\.dev").matches(westGateway)) {
    "WEST_GATEWAY_URL must be an HTTPS workers.dev origin"
}

// Production rooms use this exact origin. Existing legacy invitations use Render.
val togetherV2Origin = "https://west-together-production.adarshsingh9025.workers.dev"

// Production Cloud is opt-in at build time; previews retain their isolated service.
val cloudClient = System.getenv("WEST_CLOUD_GOOGLE_CLIENT_ID").orEmpty().trim()
val cloudOrigin = System.getenv("WEST_CLOUD_PRODUCTION_URL").orEmpty().trim().trimEnd('/')
require(cloudClient.isEmpty() == cloudOrigin.isEmpty()) { "Configure both WEST Cloud production values or neither." }
require(cloudClient.isEmpty() || Regex("[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com").matches(cloudClient)) { "Invalid WEST Cloud OAuth audience" }
require(cloudOrigin.isEmpty() || (Regex("https://[a-z0-9-]+\\.[a-z0-9-]+\\.workers\\.dev").matches(cloudOrigin) && !cloudOrigin.contains("staging") && !cloudOrigin.contains("together"))) { "Use a separate production WEST Cloud Worker origin." }
val spotifyClient = System.getenv("WEST_SPOTIFY_CLIENT_ID").orEmpty().trim()
require(spotifyClient.isEmpty() || spotifyClient.matches(Regex("[A-Za-z0-9]{32}")))
val winterOffline = project.hasProperty("westPreview") && project.hasProperty("westOffline")
android {
    compileSdk = 34

    defaultConfig {
        applicationId = "it.vfsfitvnm.vimusic"
        minSdk = 21
        targetSdk = 34
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 48
        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"$spotifyClient\"")
        versionName = "0.5.32"
        manifestPlaceholders["launcherName"] = "WEST"
        buildConfigField("String", "WEST_CLOUD_CLIENT", "\"$cloudClient\"")
        buildConfigField("String", "WEST_CLOUD_ORIGIN", "\"$cloudOrigin\"")
        buildConfigField("String", "WEST_TOGETHER_V2_URL", "\"$togetherV2Origin\"")
        buildConfigField("String", "WEST_GATEWAY_URL", "\"$westGateway\"")
    }

    splits {
        abi {
            reset()
            isUniversalApk = true
        }
    }

    namespace = "it.vfsfitvnm.vimusic"

    val keystoreFile = file("${rootDir}/release.keystore")
    val signingReady = keystoreFile.exists() && listOf("KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
        .all { !System.getenv(it).isNullOrBlank() }
    signingConfigs {
        create("release") {
            if (signingReady) {
                storeFile = keystoreFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        debug {
            val preview = project.hasProperty("westPreview")
            manifestPlaceholders["launcherName"] = if (preview) "WEST TEST" else "WEST Debug"
            if (preview && project.hasProperty("westCompact")) {
                isDebuggable = false
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            }
            applicationIdSuffix = if (preview) ".winter2026" else ".debug"
            manifestPlaceholders["appName"] = "WEST"
        }

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            manifestPlaceholders["appName"] = "WEST"
            if (signingReady) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    sourceSets.getByName("main").java.srcDir(if (winterOffline) "src/winterOffline/kotlin" else "src/standard/kotlin")
    if (winterOffline) sourceSets.getByName("debug").manifest.srcFile("src/winterOffline/AndroidManifest.xml")
    sourceSets.all {
        kotlin.srcDir("src/$name/kotlin")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Store DEX entries uncompressed inside the APK (the same packaging the
    // reference WEST debug builds use). This is the documented Play/bundletool
    // layout: identical bytes and classes, no compression on dex entries.
    packagingOptions {
        dex {
            useLegacyPackaging = false
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    composeOptions {
        kotlinCompilerExtensionVersion = libs.versions.compose.compiler.get()
    }

    kotlinOptions {
        freeCompilerArgs += "-Xcontext-receivers"
        jvmTarget = "1.8"
    }
}

tasks.matching { it.name in setOf("packageRelease", "bundleRelease", "assembleRelease") }.configureEach {
    doFirst {
        require(rootProject.file("release.keystore").exists() &&
            listOf("KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD").all { !System.getenv(it).isNullOrBlank() }) {
            "Release signing requires the existing keystore and all three signing environment variables."
        }
    }
}

kapt {
    arguments {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-auth:20.7.0")
    if (!winterOffline) implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("com.squareup.okhttp3:okhttp:4.10.0")
    implementation(projects.composePersist)
    implementation(projects.composeRouting)
    implementation(projects.composeReordering)

    implementation(libs.compose.activity)
    implementation("androidx.compose.animation:animation:${libs.versions.compose.asProvider().get()}")
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.util)
    implementation(libs.compose.ripple)
    implementation(libs.compose.shimmer)
    implementation(libs.compose.coil)

    implementation(libs.palette)

    implementation(libs.exoplayer)

    implementation(libs.room)
    kapt(libs.room.compiler)

    implementation(projects.innertube)
    implementation(projects.kugou)

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)

    // Spotify import unit tests: JUnit for the runner and a real org.json on
    // the JVM, because the android.jar org.json is a throwing stub and the
    // importer's parsing is exactly what the tests exercise. Test scope only.
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:${libs.versions.compose.asProvider().get()}")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    testImplementation(testLibs.junit)
    testImplementation("org.json:json:20220320")
    // Listening statistics unit tests run the Room migration against a real
    // SQLite engine on the JVM. Test scope only: not packaged in the APK.
    testImplementation("org.xerial:sqlite-jdbc:3.42.0.0")

    coreLibraryDesugaring(libs.desugaring)
}
