# syntax=docker/dockerfile:1

# ---------------------------------------------------------------------------
# Etapa 1: compilar el fat jar del servidor (sin Android SDK)
# El contexto es la raíz del repo porque :server depende de :shared y de los
# archivos Gradle de la raíz. -PserverOnly=true excluye composeApp/androidApp.
# ---------------------------------------------------------------------------
FROM eclipse-temurin:21-jdk-jammy AS build

WORKDIR /workspace

COPY gradlew gradlew.bat settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
COPY server ./server
COPY shared ./shared

RUN chmod +x gradlew \
    && ./gradlew :server:buildFatJar -PserverOnly=true --no-daemon --console=plain

# ---------------------------------------------------------------------------
# Etapa 2: imagen ligera de ejecución con JRE 21
# ---------------------------------------------------------------------------
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

RUN useradd --system --create-home --uid 10001 appuser

COPY --from=build /workspace/server/build/libs/server-all.jar /app/server.jar

ENV PORT=8080
EXPOSE 8080

USER appuser

# Escucha en 0.0.0.0 y lee PORT del entorno (Railway la inyecta).
ENTRYPOINT ["java", "-jar", "/app/server.jar"]
