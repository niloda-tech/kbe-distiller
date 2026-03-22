plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

group = "com.kbedistiller"
version = "0.1.0"

dependencies {
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.jfuzzylogic)
    implementation(libs.onnxruntime)
    implementation(libs.djl.tokenizers)

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(21)
}

tasks.withType<Test> {
    useJUnitPlatform()
}
