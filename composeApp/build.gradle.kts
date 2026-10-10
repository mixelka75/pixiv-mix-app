import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(17)

    androidTarget()
    jvm("desktop")

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs("web") {
        moduleName = "composeApp"
        browser {
            commonWebpackConfig {
                outputFileName = "composeApp.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.shared)
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
        }

        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.lifecycle.runtime.ktx)
            implementation(libs.koin.android)
        }

        val desktopMain by getting
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }

        val webMain by getting {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.ui)
            }
        }
    }
}

android {
    namespace = "wtf.mxl.pixmix"
    compileSdk = 34

    defaultConfig {
        applicationId = "wtf.mxl.pixmix"
        minSdk = 26
        targetSdk = 34
        versionCode = 11
        versionName = "0.5.0"
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("ANDROID_KEYSTORE_FILE")
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
        getByName("release") {
            isMinifyEnabled = false
            if (System.getenv("ANDROID_KEYSTORE_FILE") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

compose.desktop {
    application {
        mainClass = "wtf.mxl.pixmix.MainKt"
        nativeDistributions {
            // jpackage rejects target formats foreign to the current host OS,
            // so we pick only the ones valid for whichever runner is building.
            val osName = System.getProperty("os.name").lowercase()
            val formats = when {
                osName.contains("mac") || osName.contains("darwin") ->
                    arrayOf(TargetFormat.Dmg)
                osName.contains("windows") ->
                    arrayOf(TargetFormat.Msi, TargetFormat.Exe)
                else ->
                    arrayOf(TargetFormat.Deb, TargetFormat.AppImage)
            }
            targetFormats(*formats)
            packageName = "PixMix"
            packageVersion = "0.5.0"
            linux {
                iconFile.set(project.file("src/desktopMain/resources/icon.png"))
            }
            macOS {
                iconFile.set(project.file("src/desktopMain/resources/icon.png"))
                // jpackage rejects MAJOR=0 for .dmg; override only for macOS.
                packageVersion = "1.5.0"
            }
            windows {
                iconFile.set(project.file("src/desktopMain/resources/icon.png"))
            }
        }
    }
}

// Keep task execution independent of the Gradle script for configuration-cache support.
abstract class ValidateReleaseSigning : DefaultTask() {
    @get:Input
    abstract val missingVariables: ListProperty<String>

    @get:Internal
    abstract val keystoreFile: RegularFileProperty

    @TaskAction
    fun validate() {
        val missing = missingVariables.get()
        check(missing.isEmpty()) { "Release signing is required. Missing: ${missing.joinToString()}. Use the existing PixMix release key." }
        check(keystoreFile.orNull?.asFile?.isFile == true) { "The configured release keystore does not exist." }
    }
}

// An unsigned APK or a debug-key fallback cannot update the installed release.
val validateReleaseSigning = tasks.register<ValidateReleaseSigning>("validateReleaseSigning") {
    val required = listOf("ANDROID_KEYSTORE_FILE", "ANDROID_KEYSTORE_PASSWORD", "ANDROID_KEY_ALIAS", "ANDROID_KEY_PASSWORD")
    missingVariables.set(required.filter { providers.environmentVariable(it).orNull.isNullOrBlank() })
    providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull?.takeIf { it.isNotBlank() }?.let {
        keystoreFile.set(file(it))
    }
}
tasks.matching { it.name in setOf("assembleRelease", "bundleRelease", "packageRelease", "packageReleaseBundle") }
    .configureEach { dependsOn(validateReleaseSigning) }
