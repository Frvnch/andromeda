plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val andromedaVersionName = providers.gradleProperty("andromeda.versionName").orElse("1.0.0").get()
val andromedaVersionCode = providers.gradleProperty("andromeda.versionCode").orElse("3").get().toInt()
val requireReleaseSigning = providers.gradleProperty("andromeda.requireReleaseSigning")
    .orElse(providers.environmentVariable("ANDROMEDA_REQUIRE_RELEASE_SIGNING"))
    .orElse(providers.environmentVariable("CI"))
    .map { it.equals("true", ignoreCase = true) }
    .getOrElse(false)
val releaseKeystorePath = System.getenv("ANDROMEDA_KEYSTORE_PATH")
    ?: System.getenv("COUCHPLAY_KEYSTORE")
    ?: "${projectDir}/keystore/couchplay-release.jks"
val releaseStorePassword = System.getenv("ANDROMEDA_STORE_PASS")
    ?: System.getenv("COUCHPLAY_STORE_PASS")
    ?: if (requireReleaseSigning) "" else "couchplay123"
val releaseKeyAlias = System.getenv("ANDROMEDA_KEY_ALIAS")
    ?: System.getenv("COUCHPLAY_KEY_ALIAS")
    ?: if (requireReleaseSigning) "" else "couchplay"
val releaseKeyPassword = System.getenv("ANDROMEDA_KEY_PASS")
    ?: System.getenv("COUCHPLAY_KEY_PASS")
    ?: if (requireReleaseSigning) "" else "couchplay123"

android {
    namespace = "dev.andromeda.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.andromeda.tv"
        minSdk = 26
        targetSdk = 34
        versionCode = andromedaVersionCode
        versionName = andromedaVersionName

        val twitchClientId = providers.gradleProperty("andromeda.twitchClientId")
            .orElse(providers.environmentVariable("ANDROMEDA_TWITCH_CLIENT_ID"))
            .getOrElse("")
            .replace("\"", "")
        val googleTvClientId = providers.gradleProperty("andromeda.googleTvClientId")
            .orElse(providers.environmentVariable("ANDROMEDA_GOOGLE_TV_CLIENT_ID"))
            .getOrElse("")
            .replace("\"", "")
        val googleTvClientSecret = providers.gradleProperty("andromeda.googleTvClientSecret")
            .orElse(providers.environmentVariable("ANDROMEDA_GOOGLE_TV_CLIENT_SECRET"))
            .getOrElse("")
            .replace("\"", "")

        buildConfigField("String", "TWITCH_CLIENT_ID", "\"$twitchClientId\"")
        buildConfigField("String", "GOOGLE_TV_CLIENT_ID", "\"$googleTvClientId\"")
        buildConfigField("String", "GOOGLE_TV_CLIENT_SECRET", "\"$googleTvClientSecret\"")
    }

    signingConfigs {
        create("release") {
            val ksFile = file(releaseKeystorePath)
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            val ksFile = file(releaseKeystorePath)
            val hasReleaseKeystore = ksFile.exists() &&
                releaseStorePassword.isNotBlank() &&
                releaseKeyAlias.isNotBlank() &&
                releaseKeyPassword.isNotBlank()
            signingConfig = when {
                hasReleaseKeystore -> signingConfigs.getByName("release")
                requireReleaseSigning -> null
                else -> signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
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

    lint {
        disable += "NullSafeMutableLiveData"
        checkReleaseBuilds = false
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.2")
    implementation(project(":shared"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.foundation:foundation:1.7.0")
    implementation("androidx.compose.material3:material3:1.3.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.0")
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")

    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.3.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.3.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")
    implementation("androidx.media3:media3-common:1.3.1")
    // Software FFmpeg audio decoder (AC3, E-AC-3, DTS, DTS-HD, TrueHD, MLP, FLAC, Opus, Vorbis, AAC)
    // Required on Chromecast HD (boreal) which outputs Stereo PCM and has no AC3/EAC3/DTS hardware decoders
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.3.1+2")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.webkit:webkit:1.12.1")

    // Debug-only memory leak detection — strictly excluded from release builds
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.14")
}

tasks.matching {
    it.name.contains("Release") &&
        (it.name.startsWith("assemble") || it.name.startsWith("package") || it.name.startsWith("bundle"))
}.configureEach {
    doFirst {
        if (requireReleaseSigning) {
            val ksFile = file(releaseKeystorePath)
            if (!ksFile.isFile || releaseStorePassword.isBlank() || releaseKeyAlias.isBlank() || releaseKeyPassword.isBlank()) {
                throw GradleException(
                    "Release signing is required (CI / andromeda.requireReleaseSigning=true), " +
                        "but keystore ('$releaseKeystorePath') or signing credentials " +
                        "(ANDROMEDA_STORE_PASS, ANDROMEDA_KEY_ALIAS, ANDROMEDA_KEY_PASS) are missing. " +
                        "Refusing to fall back to debug signing.",
                )
            }
        }
    }
}
