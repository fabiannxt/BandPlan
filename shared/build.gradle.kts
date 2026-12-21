import java.util.Base64 as B64
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Gemeinsamer Teil von BandPlan: läuft auf Android und Windows (iPhone eingestellt 18.12.2026).
// Daten, Abgleich, Spotify/Tidal und (nach und nach) die Oberfläche mit Compose Multiplatform.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

// FFmpeg für die Windows-App (Versionen auch in desktopApp/build.gradle.kts)
val javacppVersion = "1.5.11"
val ffmpegVersion = "7.1-$javacppVersion"

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    // Windows-App (vollwertig seit 18.12.2026): läuft auf Java, Modul desktopApp/
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    compilerOptions {
        // expect/actual-Klassen (z. B. Sign) ohne Beta-Warnung
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
            api("org.jetbrains.kotlinx:kotlinx-datetime:0.6.2")
            api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            // Sperren (synchronized) auch auf dem iPhone
            api("org.jetbrains.kotlinx:atomicfu:0.27.0")
            // Oberfläche (ohne Netzwerk, ohne Google-Dienste)
            api(compose.runtime)
            api(compose.foundation)
            api(compose.ui)
            api(compose.material3)
            api("org.jetbrains.compose.material:material-icons-core:1.7.3")
            implementation(compose.components.resources)
        }
        androidMain.dependencies {
            // Android: Internet über OkHttp (wie bisher)
            implementation("com.squareup.okhttp3:okhttp:4.12.0")
            // Zurück-Taste, Dateiauswahl, Berechtigungen (AndroidX, ohne Netzwerk)
            implementation("androidx.activity:activity-compose:1.10.1")
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.common)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
                implementation("com.squareup.okhttp3:okhttp:4.12.0")
                // Ton umwandeln und abspielen: FFmpeg (freie Software, läuft nur auf dem PC,
                // keine Verbindung ins Internet). Die Windows-Teile liegen in desktopApp/.
                implementation("org.bytedeco:javacpp:$javacppVersion")
                implementation("org.bytedeco:ffmpeg:$ffmpegVersion")
            }
        }
        val desktopTest by getting {
            dependencies {
                // Bildschirme ohne Fenster zeichnen (ScreensTest)
                implementation(compose.desktop.linux_x64)
                // Tests laufen auf Linux (GitHub): dafür die Linux-Teile von FFmpeg
                implementation("org.bytedeco:javacpp:$javacppVersion:linux-x86_64")
                implementation("org.bytedeco:ffmpeg:$ffmpegVersion:linux-x86_64")
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

android {
    namespace = "io.github.fabiannxt.bandplan.shared"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { checkReleaseBuilds = false }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "io.github.fabiannxt.bandplan.res"
}


// Feste Einstellungen für die Windows-App (nur, was sie braucht: Supabase und Version)
val desktopConfigDir = layout.buildDirectory.dir("generated/desktopConfig")
val generateDesktopConfig by tasks.registering {
    val props = mapOf(
        "SUPABASE_URL" to "https://gyalqpcdlpnljnyfgyoq.supabase.co",
        "SUPABASE_KEY" to providers.gradleProperty("bandplan.supabaseKey").getOrElse(""),
        "SPOTIFY_CLIENT_ID" to providers.gradleProperty("bandplan.spotifyClientId").getOrElse(""),
        "TIDAL_CLIENT_ID" to providers.gradleProperty("bandplan.tidalClientId").getOrElse(""),
        "VERSION" to (Regex("versionName = \"([^\"]+)\"")
            .find(rootProject.file("app/build.gradle.kts").readText())?.groupValues?.get(1) ?: "0"),
    )
    inputs.properties(props)
    val out = desktopConfigDir
    outputs.dir(out)
    doLast {
        val f = out.get().file("io/github/fabiannxt/bandplan/desktop/DesktopConfig.kt").asFile
        f.parentFile.mkdirs()
        f.writeText(
            "package io.github.fabiannxt.bandplan.desktop\n\n// Automatisch erzeugt (shared/build.gradle.kts)\n" +
                "internal object DesktopConfig {\n" +
                props.entries.joinToString("") { "    const val ${it.key} = \"${it.value}\"\n" } + "}\n",
        )
    }
}
kotlin.sourceSets.named("desktopMain") { kotlin.srcDir(generateDesktopConfig) }

// NUR ZWEIG: Bilder und Fehler ins Protokoll
tasks.withType<Test>().configureEach {
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; events("failed") }
}
tasks.matching { it.name == "desktopTest" }.configureEach {
    doLast {
        file("build/bilder").listFiles()?.sorted()?.forEach { f ->
            println("BILD ${f.name}")
            B64.getEncoder().encodeToString(f.readBytes()).chunked(4000).forEach { println("B64 $it") }
        }
    }
}
