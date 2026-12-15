import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Gemeinsamer Teil von BandPlan: läuft auf Android (JVM) und auf dem iPhone.
// Hier liegt alles ohne Gerätebezug: Datenmodell, Setlists, Demos, Proben, Rollen …
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    // iPhone (echtes Gerät) und iPhone-Simulator auf Mac mit Apple-Chip
    iosArm64()
    iosSimulatorArm64()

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
            implementation("org.jetbrains.kotlinx:atomicfu:0.27.0")
        }
        jvmMain.dependencies {
            // Android: Internet über OkHttp (wie bisher)
            implementation("com.squareup.okhttp3:okhttp:4.12.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
