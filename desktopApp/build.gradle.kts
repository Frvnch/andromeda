import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose.hot-reload")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("net.java.dev.jna:jna:5.14.0")
    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

val andromedaVersionName = providers.gradleProperty("andromeda.versionName").orElse("1.0.0").get().trim()
val andromedaVersionCode = providers.gradleProperty("andromeda.versionCode").orElse("3").get().trim().toInt()
val andromedaUpdatePublicKey = providers.gradleProperty("andromeda.updatePublicKey")
    .orElse(providers.environmentVariable("ANDROMEDA_UPDATE_PUBLIC_KEY"))
    .orElse("")
    .get()
    .trim()

val generatedBuildConfigDir = layout.buildDirectory.dir("generated/source/buildConfig/main/kotlin")
val generateDesktopBuildConfig by tasks.registering {
    val outDir = generatedBuildConfigDir
    val vName = andromedaVersionName
    val vCode = andromedaVersionCode
    val pubKey = andromedaUpdatePublicKey
    inputs.property("versionName", vName)
    inputs.property("versionCode", vCode)
    inputs.property("updatePublicKey", pubKey)
    outputs.dir(outDir)
    doLast {
        val pkgDir = outDir.get().asFile.resolve("dev/couchplay/desktop")
        pkgDir.mkdirs()
        val escapedName = vName.replace("\\", "\\\\").replace("\"", "\\\"")
        val escapedPubKey = pubKey.replace("\\", "\\\\").replace("\"", "\\\"")
        pkgDir.resolve("DesktopBuildConfig.kt").writeText(
            """
            package dev.couchplay.desktop

            /**
             * Compile-time version & free Ed25519 updater public key baked from gradle.properties.
             * Ensures macOS & Windows binaries always report their real compiled version & build number.
             */
            object DesktopBuildConfig {
                const val VERSION_NAME: String = "$escapedName"
                const val VERSION_CODE: Int = $vCode
                const val UPDATE_PUBLIC_KEY: String = "$escapedPubKey"
            }
            """.trimIndent() + "\n",
        )
    }
}

sourceSets {
    main {
        kotlin.srcDir(generateDesktopBuildConfig)
    }
}

// Tabler Icons ships Java 21 bytecode. Compose uses the Gradle JVM for
// packaging by default, even when the app requires a newer runtime.
val desktopLauncher = javaToolchains.launcherFor {
    languageVersion.set(JavaLanguageVersion.of(21))
}

tasks.withType<Test>().configureEach {
    javaLauncher.set(desktopLauncher)
}

compose.desktop {
    application {
        javaHome = desktopLauncher.get().metadata.installationPath.asFile.absolutePath
        mainClass = "dev.couchplay.desktop.MainKt"
        val appJvmArgs = mutableListOf(
            "-Dandromeda.mode=desktop",
            "-Dandromeda.version.name=$andromedaVersionName",
            "-Dandromeda.version.code=$andromedaVersionCode",
            "-Dapple.awt.application.appearance=NSAppearanceNameDarkAqua",
            "-Dapple.awt.application.name=Andromeda",
            "-XX:+UseG1GC",
            "-Xmx768m",
            "-XX:MaxHeapFreeRatio=35",
            "-XX:MinHeapFreeRatio=15",
            "-XX:G1PeriodicGCInterval=60000",
            "-XX:+G1PeriodicGCInvokesConcurrent",
        )
        if (andromedaUpdatePublicKey.isNotEmpty()) {
            appJvmArgs += "-Dandromeda.update.public.key=$andromedaUpdatePublicKey"
        }
        jvmArgs(*appJvmArgs.toTypedArray())

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Exe)
            packageName = "Andromeda"
            packageVersion = andromedaVersionName
            description = "Andromeda Personal Media Client"
            vendor = "Andromeda"
            modules(
                "java.desktop",
                "java.instrument",
                "java.logging",
                "java.management",
                "java.naming",
                "java.net.http",
                "java.prefs",
                "java.security.jgss",
                "java.sql",
                "jdk.crypto.ec",
                "jdk.crypto.cryptoki",
                "jdk.unsupported",
            )
            macOS {
                bundleID = "dev.andromeda.desktop"
                dockName = "Andromeda"
                iconFile.set(project.file("icons/Andromeda.icns"))
                infoPlist {
                    extraKeysRawXml = """
                        <key>CFBundleVersion</key>
                        <string>$andromedaVersionCode</string>
                        <key>LSMinimumSystemVersion</key>
                        <string>13.0</string>
                        <key>NSHighResolutionCapable</key>
                        <true/>
                        <key>NSAppTransportSecurity</key>
                        <dict>
                            <key>NSAllowsArbitraryLoads</key>
                            <true/>
                            <key>NSAllowsLocalNetworking</key>
                            <true/>
                        </dict>
                    """.trimIndent()
                }
            }
            windows {
                menu = true
                shortcut = true
                perUserInstall = true
                menuGroup = "Andromeda"
                upgradeUuid = "9d4c2c6e-8b3d-4e7f-9f64-2a1d6f8b3c10"
                iconFile.set(project.file("icons/Andromeda.ico"))
            }
        }
    }
}
