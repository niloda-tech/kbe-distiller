FROM gradle:8.7-jdk21 AS build

WORKDIR /app

# Copy Gradle wrapper and build files first to cache dependency resolution
COPY build.gradle.kts settings.gradle.kts ./
RUN gradle dependencies --no-daemon || true

# Copy source and build the fat JAR
COPY src ./src
RUN gradle shadowJar --no-daemon

# ---- Runtime image ----
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

COPY --from=build /app/build/libs/*-all.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
