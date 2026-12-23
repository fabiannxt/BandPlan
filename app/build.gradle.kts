import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "io.github.fabiannxt.bandplan"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.fabiannxt.bandplan"
        minSdk = 26
        targetSdk = 35
        versionCode = 36
        versionName = "0.18.0"

        // Adresse und öffentlicher Schlüssel der bandeigenen Supabase-Datenbank.
        // Beides ist nicht geheim: Die Daten sind Ende-zu-Ende-verschlüsselt.
        buildConfigField("String", "SUPABASE_URL", "\"https://gyalqpcdlpnljnyfgyoq.supabase.co\"")
        val supabaseKey = providers.gradleProperty("bandplan.supabaseKey").getOrElse("")
        buildConfigField("String", "SUPABASE_KEY", "\"$supabaseKey\"")

        // Öffentliche Client-IDs für Spotify/Tidal (nicht geheim; Anmeldung mit PKCE, ohne Secret)
        val spotifyId = providers.gradleProperty("bandplan.spotifyClientId").getOrElse("")
        val tidalId = providers.gradleProperty("bandplan.tidalClientId").getOrElse("")
        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"$spotifyId\"")
        buildConfigField("String", "TIDAL_CLIENT_ID", "\"$tidalId\"")
    }

    // Release-Signatur nur im Release-Ablauf auf GitHub (Schlüssel kommt aus den Secrets,
    // nie aus dem Repository). Lokal wird ohne Release-Signatur gebaut.
    val keystore = System.getenv("BANDPLAN_KEYSTORE_FILE")
    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("BANDPLAN_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("BANDPLAN_KEY_ALIAS")
                keyPassword = System.getenv("BANDPLAN_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
            resValue("string", "app_name", "BandPlan")
            manifestPlaceholders["scheme"] = "bandplan"
            buildConfigField("String", "SCHEME", "\"bandplan\"")
        }
        // Test-App aus Android Studio: eigene App neben der echten („BandPlan Test“),
        // mit eigenen Daten und eigenen Links, damit beide sich nicht in die Quere kommen.
        debug {
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            resValue("string", "app_name", "BandPlan Test")
            manifestPlaceholders["scheme"] = "bandplantest"
            buildConfigField("String", "SCHEME", "\"bandplantest\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Die automatische Lint-Prüfung beim Release-Build stürzt mit dieser Werkzeug-Version ab;
    // geprüft wird stattdessen mit Unit-Tests und dem Emulator-Durchlauf.
    lint {
        checkReleaseBuilds = false
    }

    // Keine von Google verschlüsselten Abhängigkeits-Infos ins APK
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.00"))
    implementation("androidx.compose.ui:ui")
    // Nur für die Vorschauen in Android Studio (keine Datenübertragung)
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.1")
    // Benachrichtigungen: Abfrage im Hintergrund (AndroidX, ohne Google-Dienste, ohne Netzwerk-Bibliothek)
    implementation("androidx.work:work-runtime:2.10.1")
    // Abspiel-Benachrichtigung und Sperrbildschirm-Steuerung (AndroidX, ohne Google-Dienste, kein Internet)
    implementation("androidx.media:media:1.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation(project(":shared"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
}
