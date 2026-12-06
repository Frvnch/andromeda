import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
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
    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

val andromedaVersionName = providers.gradleProperty("andromeda.versionName").orElse("1.0.0").get()
val andromedaVersionCode = providers.gradleProperty("andromeda.versionCode").orElse("3").get().toInt()
val andromedaUpdatePublicKey = providers.gradleProperty("andromeda.updatePublicKey")
    .orElse(providers.environmentVariable("ANDROMEDA_UPDATE_PUBLIC_KEY"))
    .orElse("")
    .get()
    .trim()

compose.desktop {
    application {
        mainClass = "dev.couchplay.desktop.MainKt"
        val appJvmArgs = mutableListOf(
            "-Dandromeda.mode=desktop",
            "-Dandromeda.version.name=$andromedaVersionName",
            "-Dandromeda.version.code=$andromedaVersionCode",
            "-Dapple.awt.application.appearance=NSAppearanceNameDarkAqua",
            "-Dapple.awt.application.name=Andromeda",
        )
        if (andromedaUpdatePublicKey.isNotEmpty()) {
            appJvmArgs += "-Dandromeda.update.public.key=$andromedaUpdatePublicKey"
        }
        jvmArgs(*appJvmArgs.toTypedArray())

        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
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
        }
    }
}
