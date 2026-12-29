import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File

plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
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
        val desktopMain by getting
        val desktopTest by getting

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
        }
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.10.1")
        }
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        desktopTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

android {
    namespace = "com.hellomind.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hellomind.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.1.1"
    }

    sourceSets["main"].apply {
        manifest.srcFile("src/androidMain/AndroidManifest.xml")
        res.srcDirs("src/androidMain/res")
        kotlin.srcDirs("src/androidMain/kotlin")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    val releaseKeystore = (System.getenv("HELLOMIND_KEYSTORE_PATH") ?: System.getProperty("HELLOMIND_KEYSTORE_PATH"))
        ?.takeIf { it.isNotBlank() && file(it).exists() }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("HELLOMIND_KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("HELLOMIND_KEY_ALIAS") ?: ""
                keyPassword = System.getenv("HELLOMIND_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            // Official release keystore comes from CI secrets; without it the release build
            // falls back to the debug key so the APK stays installable for local testing.
            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

compose.desktop {
    application {
        mainClass = "com.hellomind.app.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "HelloMind"
            packageVersion = "0.1.1"
            description = "HelloMind - open-source offline mind mapping"
            vendor = "HelloMind"
            windows {
                iconFile.set(project.file("src/desktopMain/resources/icon.ico"))
                menuGroup = "HelloMind"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "6f0a9c1e-1f0e-4d2a-9d3c-0e5f2a7b8c11"
            }
        }
    }
}

if (System.getProperty("os.name").lowercase().contains("windows")) {
    val installerResources = layout.buildDirectory.dir("installer/resources")
    val installerMsiDir = layout.buildDirectory.dir("compose/binaries/main/msi")
    val installerMsiFile = layout.buildDirectory.file("compose/binaries/main/msi/HelloMind-0.1.1.msi")
    val appImageDir = layout.buildDirectory.dir("compose/binaries/main/app/HelloMind")
    val installerIcon = file("src/desktopMain/resources/icon.ico")

    val generateInstallerArtwork by tasks.registering(Exec::class) {
        group = "distribution"
        description = "Generates branded WiX bitmaps for the Windows installer."
        inputs.dir(rootProject.file("installer/wix"))
        inputs.file(rootProject.file("scripts/gen_installer_assets.py"))
        outputs.dir(installerResources)

        doFirst {
            val resourcesDir = installerResources.get().asFile
            delete(resourcesDir)
            copy {
                from(rootProject.file("installer/wix"))
                into(resourcesDir)
            }

            // jpackage only copies known WiX resources into its config directory,
            // so the generated bitmaps are referenced by absolute build-time paths.
            val mainWxs = resourcesDir.resolve("main.wxs")
            val dialogPath = resourcesDir.resolve("dialog.bmp").invariantSeparatorsPath
            val bannerPath = resourcesDir.resolve("banner.bmp").invariantSeparatorsPath
            mainWxs.writeText(
                mainWxs.readText()
                    .replace("@DIALOG_BMP@", dialogPath)
                    .replace("@BANNER_BMP@", bannerPath)
            )
        }

        commandLine(
            "python",
            rootProject.file("scripts/gen_installer_assets.py").absolutePath,
            installerResources.get().asFile.absolutePath
        )
    }

    val packageBrandedMsi by tasks.registering(Exec::class) {
        group = "distribution"
        description = "Builds the Chinese branded HelloMind MSI with custom WiX artwork."
        dependsOn("createDistributable", ":unzipWix", generateInstallerArtwork)

        inputs.dir(appImageDir)
        inputs.dir(installerResources)
        inputs.file(rootProject.file("scripts/polish_msi.ps1"))
        outputs.file(installerMsiFile)

        val wixDir = rootProject.layout.buildDirectory.dir("wix311").get().asFile
        environment(
            "PATH",
            wixDir.absolutePath + File.pathSeparator + System.getenv("PATH")
        )
        // Keep jpackage's JVM locale deterministic on foreign CI runners.
        val chineseLocaleOptions = "-Duser.language=zh -Duser.country=CN"
        environment("JDK_JAVA_OPTIONS", chineseLocaleOptions)
        environment("JAVA_TOOL_OPTIONS", chineseLocaleOptions)

        val jpackage = File(System.getProperty("java.home"), "bin/jpackage.exe")
        commandLine(
            jpackage.absolutePath,
            "--type", "msi",
            "--verbose",
            "--app-image", appImageDir.get().asFile.absolutePath,
            "--resource-dir", installerResources.get().asFile.absolutePath,
            "--dest", installerMsiDir.get().asFile.absolutePath,
            "--name", "HelloMind",
            "--app-version", "0.1.1",
            "--vendor", "looomix",
            "--description", "HelloMind - open-source offline mind mapping",
            "--icon", installerIcon.absolutePath,
            "--about-url", "https://github.com/looomix/HelloMind",
            "--win-help-url", "https://github.com/looomix/HelloMind/issues",
            "--win-update-url", "https://github.com/looomix/HelloMind/releases",
            "--win-dir-chooser",
            "--win-per-user-install",
            "--win-shortcut",
            "--win-menu",
            "--win-menu-group", "HelloMind",
            "--win-upgrade-uuid", "6f0a9c1e-1f0e-4d2a-9d3c-0e5f2a7b8c11"
        )

        doLast {
            val msi = installerMsiFile.get().asFile
            if (!msi.isFile) {
                throw GradleException("jpackage did not produce the expected MSI: $msi")
            }
            exec {
                commandLine(
                    "powershell.exe",
                    "-NoProfile",
                    "-ExecutionPolicy", "Bypass",
                    "-File", rootProject.file("scripts/polish_msi.ps1").absolutePath,
                    "-MsiPath", msi.absolutePath
                )
            }
        }
    }

    // Keep the familiar packageMsi entry point, but route it through the branded build.
    tasks.matching { it.name == "packageMsi" }.configureEach {
        enabled = false
        dependsOn(packageBrandedMsi)
    }
}
