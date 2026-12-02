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

// Private test APK only; no credential is included in the build.
val togetherStagingTest = System.getenv("WEST_TOGETHER_TEST") == "true"
// Exact, public origin only. Unset means legacy backend remains default.
val togetherV2Origin = System.getenv("WEST_TOGETHER_V2_URL").orEmpty().trim().trimEnd('/')
require(togetherV2Origin.isEmpty() || togetherV2Origin == "https://west-together-production.adarshsingh9025.workers.dev")
require(!togetherStagingTest || togetherV2Origin.isEmpty())

android {
    compileSdk = 34

    defaultConfig {
        applicationId = "it.vfsfitvnm.vimusic"
        minSdk = 21
        targetSdk = 34
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = if (togetherV2Origin.isNotEmpty()) 45 else if (togetherStagingTest) 44 else 43
        versionName = if (togetherStagingTest || togetherV2Origin.isNotEmpty()) "0.5.29" else "0.5.28"
        buildConfigField("String", "WEST_TOGETHER_V2_URL", "\"$togetherV2Origin\"")
        buildConfigField("boolean", "WEST_TOGETHER_TEST", togetherStagingTest.toString())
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
            applicationIdSuffix = if (preview) ".preview" else ".debug"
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
    implementation("com.squareup.okhttp3:okhttp:4.10.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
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
