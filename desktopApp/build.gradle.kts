import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Windows-App von BandPlan (nur Demos, abgesprochen 17.12.2026).
// Bauen: ./gradlew :desktopApp:packageMsi (nur auf Windows, siehe .github/workflows/release-windows.yml)
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

// FFmpeg (Versionen wie in shared/build.gradle.kts): nur die Windows-Teile kommen in die App
val javacppVersion = "1.5.11"
val ffmpegVersion = "7.1-$javacppVersion"

kotlin {
    jvm()
    sourceSets {
        jvmMain.dependencies {
            implementation(project(":shared"))
            implementation(compose.desktop.currentOs)
            implementation("org.bytedeco:javacpp:$javacppVersion:windows-x86_64")
            implementation("org.bytedeco:ffmpeg:$ffmpegVersion:windows-x86_64")
        }
    }
}

/** Versionsnummer wie die Android-App (app/build.gradle.kts). */
val appVersion: String = Regex("versionName = \"([^\"]+)\"")
    .find(rootProject.file("app/build.gradle.kts").readText())?.groupValues?.get(1) ?: "0.0.0"

compose.desktop {
    application {
        mainClass = "io.github.fabiannxt.bandplan.desktopapp.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "BandPlan"
            packageVersion = appVersion
            description = "BandPlan – Demos deiner Band"
            vendor = "BandPlan"
            copyright = "GNU GPL v3"
            licenseFile.set(rootProject.file("LICENSE"))
            // Alle Java-Teile mitnehmen (sicher, auch wenn etwas größer)
            includeAllModules = true
            windows {
                iconFile.set(project.file("icon.ico"))
                menuGroup = "BandPlan"
                shortcut = true
                // Ohne Administrator-Rechte installieren (nur für diesen Benutzer)
                perUserInstall = true
                dirChooser = false
                // Feste Kennung: neue Versionen ersetzen die alte beim Installieren
                upgradeUuid = "6f0e2c1a-6a43-4d2b-9a54-2b7f3c0d8e51"
            }
        }
    }
}
