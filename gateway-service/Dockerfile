FROM eclipse-temurin:21-jdk-jammy AS build

WORKDIR /app

# Copy Gradle wrapper and build files first to cache dependency resolution
COPY gradlew ./
COPY gradle ./gradle
COPY build.gradle.kts settings.gradle.kts ./
RUN ./gradlew dependencies --no-daemon || true

# Copy source and build the fat JAR
COPY src ./src
RUN ./gradlew shadowJar --no-daemon

# ---- Runtime image ----
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

COPY --from=build /app/build/libs/*-all.jar app.jar

# Copy embedding model files (model.onnx must be downloaded first via download-model.sh)
COPY src/main/resources/models/ /app/models/

ENV EMBEDDING_MODEL_PATH=/app/models/all-MiniLM-L6-v2

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
