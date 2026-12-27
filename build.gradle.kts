plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

group = "com.xicilus.questmate"
version = "2.0.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

compose.desktop {
    application {
        mainClass = "com.xicilus.questmate.MainKt"
        nativeDistributions {
            targetFormats = setOf(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi
            )
            packageName = "QuestPilot"
            packageVersion = "2.0.0"
            linux {
                packageName = "questpilot"
                iconFile.set(project.file("src/main/resources/icon.png"))
            }
            windows {
                iconFile.set(project.file("src/main/resources/icon.ico"))
                menuGroup = "QuestPilot"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "7c2e9b4a-1d3f-4a8e-b6c5-9f0e2d7a4b31"
            }
            macOS {
                iconFile.set(project.file("src/main/resources/icon.png"))
            }
        }
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.compose.material:material-icons-core:1.7.3")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.github.luben:zstd-jni:1.5.7-4")
    implementation("org.brotli:dec:0.1.2")
    implementation("org.json:json:20240303")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")

    // Embedded Chromium (JCEF) for the Discord sign-in page — real Chrome engine, fast loads.
    implementation("me.friwi:jcefmaven:152.0.6")
    implementation("me.friwi:jcef-natives-windows-amd64:jcef-17e805a+cef-152.0.6+g708dc14+chromium-152.0.7977.83")
}
