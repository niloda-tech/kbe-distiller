package com.kbedistiller.routes

import com.kbedistiller.MiniLM_EmbeddingService
import com.kbedistiller.FuzzyInferenceService
import com.kbedistiller.models.CatIdentifyRequest
import com.kbedistiller.models.CatIdentifyResponse
import com.kbedistiller.services.*
import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.application.*
import io.ktor.server.routing.*

fun Route.catIdentifyRoutes(fuzzyService: FuzzyInferenceService, miniLMEmbeddingService: MiniLM_EmbeddingService?) {
    post("/identify-cat") {
        val request = call.receive<CatIdentifyRequest>()
        call.application.log.info("Received /identify-cat request")

        val scores = scoreDescription(request.description).toMutableMap()

        // Add embedding score if the model is available
        if (miniLMEmbeddingService != null) {
            val textEmbedding = miniLMEmbeddingService.embed(request.description)
            val embeddingScore = miniLMEmbeddingService.scoreAgainstReferences(textEmbedding)
            scores["embedding_score"] = embeddingScore
        }

        val ruleSet = buildCatRuleSet(scores)

        val outputs = fuzzyService.infer(ruleSet)
        val catLikelihood = outputs["cat_likelihood"] ?: 0.0

        val response = CatIdentifyResponse(
            cat_likelihood = catLikelihood,
            is_cat = catLikelihood >= 40.0,
            breed = extractBreed(request.description),
            color = extractColor(request.description),
            age = extractAge(request.description),
            scores = scores
        )

        call.respond(HttpStatusCode.OK, response)
    }
}
