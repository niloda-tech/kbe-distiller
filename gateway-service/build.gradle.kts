plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktor)
    application
}

group = "com.kbedistiller"
version = "0.1.0"

application {
    mainClass.set("com.kbedistiller.ApplicationKt")
}

repositories {
    mavenCentral()
    maven { url = uri("https://repository.ow2.org/nexus/content/repositories/public/") }
}

dependencies {
    // Ktor server
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.status.pages)

    // Kotlinx serialization
    implementation(libs.kotlinx.serialization.json)

    // jFuzzyLogic – in-process Mamdani inference (replaces Python logic-engine)
    implementation("net.sourceforge.jFuzzyLogic:jFuzzyLogic:1.2.1")

    // ONNX Runtime
    implementation("com.microsoft.onnxruntime:onnxruntime:1.22.0")

    // HuggingFace tokenizer (Rust bindings via DJL)
    implementation("ai.djl.huggingface:tokenizers:0.36.0")

    // Logging
    implementation(libs.logback.classic)

    // Testing
    testImplementation(libs.ktor.server.test.host)
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(21)
}

tasks.withType<Test> {
    useJUnitPlatform()
}
