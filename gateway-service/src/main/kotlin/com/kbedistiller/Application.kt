package com.kbedistiller

import com.kbedistiller.models.ErrorResponse
import com.kbedistiller.routes.catIdentifyRoutes
import com.kbedistiller.routes.distillRoutes
import com.kbedistiller.routes.healthRoutes
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.calllogging.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.json.Json
import java.nio.file.Paths

fun main() {
    embeddedServer(Netty, port = 8080, host = "0.0.0.0", module = Application::module).start(wait = true)
}

fun Application.module() {
    // Initialize embedding service (model loaded once at startup)
    val embeddingModelPath = System.getenv("EMBEDDING_MODEL_PATH")?.let { Paths.get(it) }
        ?: Thread.currentThread().contextClassLoader.getResource("models/all-MiniLM-L6-v2")?.let { Paths.get(it.toURI()) }

    val miniLMEmbeddingService: MiniLM_EmbeddingService? = if (embeddingModelPath != null) {
        try {
            MiniLM_EmbeddingService(embeddingModelPath).also {
                log.info("EmbeddingService loaded from $embeddingModelPath")
            }
        } catch (e: Exception) {
            log.warn("Failed to load EmbeddingService, embedding scoring disabled: ${e.message}")
            null
        }
    } else {
        log.warn("No embedding model found, embedding scoring disabled")
        null
    }

    val fuzzyService = FuzzyInferenceService()

    install(ContentNegotiation) {
        json(Json { prettyPrint = true })
    }

    install(CallLogging)

    install(StatusPages) {
        exception<Throwable> { call, cause ->
            call.application.log.error("Unhandled exception", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse(error = cause.message ?: "Internal server error")
            )
        }
    }

    routing {
        healthRoutes()
        distillRoutes(fuzzyService)
        catIdentifyRoutes(fuzzyService, miniLMEmbeddingService)
    }
}
