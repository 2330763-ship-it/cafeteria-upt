import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// El plugin de Google Services solo se aplica si existe google-services.json.
// Así el build no falla en equipos/CI donde el archivo (git-ignored) no está presente,
// y el build del servidor con -PserverOnly=true no incluye este módulo.
val googleServicesJson = file("google-services.json")
if (googleServicesJson.exists()) {
    apply(plugin = "com.google.gms.google-services")
}

/**
 * Prioridad: propiedad Gradle (-PbaseUrlDebug=... o gradle.properties) y luego
 * local.properties (no versionado). Así se puede apuntar debug a un servidor
 * remoto sin tocar el código.
 */
fun localProperty(name: String): String? {
    val file = rootProject.file("local.properties")
    if (!file.exists()) return null
    return runCatching {
        Properties().apply { file.inputStream().use { load(it) } }.getProperty(name)
    }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
}

fun baseUrlProperty(name: String, default: String): String {
    val fromGradle = providers.gradleProperty(name).orNull?.trim()
    if (!fromGradle.isNullOrEmpty()) return fromGradle
    return localProperty(name) ?: default
}

val apiBaseUrlDebug = baseUrlProperty("baseUrlDebug", "http://10.0.2.2:8080")
val apiBaseUrlRelease = baseUrlProperty("baseUrlRelease", "https://cafeteria-upt-production.up.railway.app")
val apiBaseUrlDemo = baseUrlProperty("baseUrlDemo", "https://cafeteria-upt-production.up.railway.app")

android {
    namespace = "mx.edu.upt.comedorapp"
    compileSdk = 36
    compileSdkMinor = 1
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "mx.edu.upt.comedorapp"
        minSdk = 26
        targetSdk = 36
        versionCode = 100
        versionName = "1.0.0"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        debug {
            versionNameSuffix = "-debug"
            buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrlDebug\"")
        }
        release {
            isMinifyEnabled = false
            buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrlRelease\"")
        }
        // Build instalable para la demo/examen: HTTPS al servidor de Railway,
        // firmado con la llave de depuración (no se usa ni sube ningún keystore).
        create("demo") {
            initWith(getByName("debug"))
            signingConfig = signingConfigs.getByName("debug")
            versionNameSuffix = "-demo"
            isDebuggable = true
            matchingFallbacks += listOf("debug")
            buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrlDemo\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(projects.composeApp)
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.koin.core)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
}
