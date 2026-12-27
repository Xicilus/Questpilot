plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

group = "com.xicilus.questmate"
version = "1.0.0"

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
            packageVersion = "1.0.0"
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

// JavaFX WebView (embedded Discord login) needs the platform classifier.
val javafxVersion = "21.0.5"
val osName = System.getProperty("os.name").lowercase()
val javafxPlatform = when {
    osName.contains("win") -> if (System.getProperty("os.arch").contains("aarch")) "win-aarch64" else "win"
    osName.contains("mac") -> if (System.getProperty("os.arch") == "aarch64") "mac-aarch64" else "mac"
    else -> "linux"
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

    listOf("javafx-base", "javafx-graphics", "javafx-controls", "javafx-media", "javafx-web", "javafx-swing").forEach {
        implementation("org.openjfx:$it:$javafxVersion:$javafxPlatform")
    }
}
