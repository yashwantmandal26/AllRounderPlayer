import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

val signingProperties = Properties().apply {
    val propertiesFile = rootProject.file("keystore.properties")
    check(propertiesFile.exists()) {
        "Missing keystore.properties. Copy keystore.properties.example and provide production signing credentials."
    }
    propertiesFile.inputStream().use { load(it) }
}

android {
    testBuildType = providers.gradleProperty("qaTestBuildType").getOrElse("debug")
    namespace = "com.example.ymediaplayer"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.example.ymediaplayer"
        minSdk = 24
        targetSdk = 37
        versionCode = 49
        versionName = "3.4.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
        buildConfigField("String", "TMDB_API_KEY", "\"78bde186e39ce0078e38194bb8172f7d\"")
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file(signingProperties.getProperty("storeFile"))
            storePassword = signingProperties.getProperty("storePassword")
            keyAlias = signingProperties.getProperty("keyAlias")
            keyPassword = signingProperties.getProperty("keyPassword")
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = null
            signingConfig = signingConfigs.getByName("release")
        }
        // Device QA can update the regular app without installing a second player.
        create("qa") {
            initWith(getByName("debug"))
            applicationIdSuffix = null
            signingConfig = signingConfigs.getByName("release")
            matchingFallbacks += listOf("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
      compose = true
      aidl = false
      buildConfig = true
      shaders = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
      resources {
        excludes += "/META-INF/{AL2.0,LGPL2.1}"
      }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.browser)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.kyant.backdrop)
  
  // Media3 (ExoPlayer) & Media Notifications
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.effect)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.session)
  implementation(libs.androidx.media3.datasource.okhttp)
  implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1")
  // Native compatibility backend for uncommon codecs and recoverable damaged media.
  implementation(libs.libvlc.all)
  // LibVLC still declares legacy-support-v4; pin Fragment to a safe Activity Result version.
  implementation(libs.androidx.fragment.ktx)
  implementation("androidx.media:media:1.7.0")
  
  // Network & Serialization
  implementation(libs.okhttp)
  implementation(libs.okhttp.dnsoverhttps)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.ktor.client.core)
  implementation(libs.ktor.client.okhttp)
  implementation(libs.ktor.client.content.negotiation)
  implementation(libs.ktor.serialization.kotlinx.json)

  // Official Online Music Extraction (YouTube Music InnertubeX + NewPipeExtractor)
  implementation(libs.innertubex.android)
  implementation(libs.newpipe.extractor)

  // Torrent Engine (libtorrent4j)
  implementation(libs.libtorrent4j.core)
  implementation(libs.libtorrent4j.android.arm64)

  // Coil for seek preview images
  implementation(libs.coil.compose)
  implementation(libs.coil.network.okhttp)
  implementation(libs.coil.video)

  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  add("qaImplementation", libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.mockito.core)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
