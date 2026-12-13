plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.ktor)
    application
}

group = "comedorapp"
version = "0.1.0"

application {
    mainClass.set("comedorapp.server.ApplicationKt")
    // Permite ejecutar con: ./gradlew :server:run
    applicationDefaultJvmArgs = listOf("-Dio.ktor.development=true")
}

// Fat jar ejecutable para Docker/Railway: ./gradlew :server:buildFatJar -PserverOnly=true
ktor {
    fatJar {
        archiveFileName.set("server-all.jar")
    }
}

dependencies {
    implementation(projects.shared)

    // Ktor server
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.ktor.server.cors)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.config.yaml)
    implementation(libs.ktor.serialization.kotlinx.json)

    // Ktor client (asistente LLM: Gemini REST)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)

    // DB
    implementation(libs.exposed.core)
    implementation(libs.exposed.dao)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.kotlin.datetime)
    implementation(libs.hikari)
    implementation(libs.mysql.connector)

    // Utilidades
    implementation(libs.logback)
    implementation(libs.jbcrypt)
    implementation(libs.kotlinx.datetime)
    implementation(libs.kotlinx.coroutines.core)

    // Koin (servidor)
    implementation(libs.koin.ktor)

    // Tests
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.kotlin.test.junit)
    // H2 para pruebas básicas de esquema sin MySQL real
    testImplementation("com.h2database:h2:2.3.232")
}

tasks.test {
    useJUnit()
}
