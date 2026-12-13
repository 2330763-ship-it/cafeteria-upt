import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.androidLibrary) apply false
}

val serverOnly = providers.gradleProperty("serverOnly").orNull?.toBoolean() == true
if (!serverOnly) {
    apply(plugin = "com.android.library")
}

kotlin {
    if (!serverOnly) {
        androidTarget {
            compilerOptions {
                jvmTarget.set(JvmTarget.JVM_11)
            }
        }
    }
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

if (!serverOnly) {
    extensions.configure<com.android.build.gradle.LibraryExtension>("android") {
        namespace = "mx.edu.upt.comedorapp.shared"
        compileSdk = 36
        compileSdkMinor = 1
        buildToolsVersion = "36.1.0"

        defaultConfig {
            minSdk = 26
        }

        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_11
            targetCompatibility = JavaVersion.VERSION_11
        }
    }
}
