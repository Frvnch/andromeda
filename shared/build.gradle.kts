import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose.hot-reload")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        androidMain { kotlin.srcDir("src/jvmMain/kotlin") }
        named("desktopMain") { kotlin.srcDir("src/jvmMain/kotlin") }

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.materialIconsExtended)
            implementation(compose.components.resources)

            implementation("io.coil-kt.coil3:coil-compose:3.0.4")
            implementation("io.coil-kt.coil3:coil-network-ktor3:3.0.4")
            api("io.ktor:ktor-client-core:3.0.1")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            implementation("org.jetbrains.kotlinx:kotlinx-datetime") {
                version { strictly("0.7.1-0.6.x-compat") }
            }
        }

        androidMain.dependencies {
            implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
            implementation("io.coil-kt.coil3:coil-gif:3.0.4")
            implementation("com.squareup.okhttp3:okhttp:4.12.0")
            implementation("io.ktor:ktor-client-okhttp:3.0.1")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
            implementation("com.google.zxing:core:3.5.3")
        }

        val desktopMain by getting {
            dependencies {
                implementation("com.squareup.okhttp3:okhttp:4.12.0")
                implementation("io.ktor:ktor-client-okhttp:3.0.1")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
                implementation("com.google.zxing:core:3.5.3")
            }
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
        }

        val desktopTest by getting {
            dependencies {
                runtimeOnly(compose.desktop.currentOs)
            }
        }
    }
}

android {
    namespace = "dev.couchplay.shared"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        disable += "NullSafeMutableLiveData"
        checkReleaseBuilds = false
    }
}

// Bundle the repository release metadata alongside the existing shared assets.
val prepareSharedResources by tasks.registering(Sync::class) {
    from(layout.projectDirectory.dir("src/commonMain/composeResources"))
    from(rootProject.layout.projectDirectory.file("releases/latest.json")) {
        into("files")
        rename { "installed-release.json" }
    }
    into(layout.buildDirectory.dir("generated/andromeda-compose-resources"))
}

compose.resources {
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = prepareSharedResources.map { it.destinationDir }.map { layout.projectDirectory.dir(it.absolutePath) },
    )
    publicResClass = true
    packageOfResClass = "dev.couchplay.shared.resources"
}
