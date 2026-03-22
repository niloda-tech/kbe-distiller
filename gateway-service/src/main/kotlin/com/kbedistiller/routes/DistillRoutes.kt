package com.kbedistiller.routes

import com.kbedistiller.FuzzyInferenceService
import com.kbedistiller.models.FuzzyRuleSet
import com.kbedistiller.models.InferenceResult
import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.application.*

fun Route.distillRoutes(fuzzyService: FuzzyInferenceService) {
    post("/distill") {
        val ruleSet = call.receive<FuzzyRuleSet>()
        call.application.log.info("Received /distill request")

        val outputs = fuzzyService.infer(ruleSet)
        call.respond(HttpStatusCode.OK, InferenceResult(outputs = outputs))
    }
}
