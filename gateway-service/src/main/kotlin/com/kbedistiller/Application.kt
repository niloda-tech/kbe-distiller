package com.kbedistiller

import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.calllogging.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// ---------------------------------------------------------------------------
// Shared data models (mirror of shared/fuzzy_rule_set.json)
// ---------------------------------------------------------------------------

@Serializable
data class MembershipFunction(
    val name: String,
    val type: String,
    val params: List<Double>
)

@Serializable
data class LinguisticVariable(
    val name: String,
    val min_val: Double,
    val max_val: Double,
    val terms: List<MembershipFunction>
)

@Serializable
data class FuzzyRuleSet(
    val linguistic_variables: List<LinguisticVariable>,
    val rules: List<String>,
    val inputs: Map<String, Double>
)

@Serializable
data class InferenceResult(
    val outputs: Map<String, Double>
)

@Serializable
data class ErrorResponse(val error: String)

// ---------------------------------------------------------------------------
// Application entry point
// ---------------------------------------------------------------------------

fun main() {
    embeddedServer(Netty, port = 8080, host = "0.0.0.0", module = Application::module).start(wait = true)
}

fun Application.module() {
    val logicEngineUrl = System.getenv("LOGIC_ENGINE_URL") ?: "http://localhost:8000"

    val httpClient = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
        install(Logging) {
            level = LogLevel.INFO
        }
    }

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
        get("/health") {
            call.respond(mapOf("status" to "ok"))
        }

        /**
         * POST /distill
         *
         * Accepts a FuzzyRuleSet JSON body and forwards it to the Python logic-engine
         * at POST /infer, returning the defuzzified InferenceResult.
         */
        post("/distill") {
            val ruleSet = call.receive<FuzzyRuleSet>()
            call.application.log.info("Received /distill request, forwarding to logic-engine")

            val result: InferenceResult = httpClient.post("$logicEngineUrl/infer") {
                contentType(ContentType.Application.Json)
                setBody(ruleSet)
            }.body()

            call.respond(HttpStatusCode.OK, result)
        }
    }
}
