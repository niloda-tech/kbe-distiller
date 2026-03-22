package com.kbedistiller.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.main
import com.github.ajalt.clikt.parameters.options.option
import com.kbedistiller.FuzzyInferenceService
import com.kbedistiller.models.FuzzyRuleSet
import com.kbedistiller.models.InferenceResult
import kotlinx.serialization.json.Json
import java.io.File

class FuzzyInferenceCli : CliktCommand(name = "fuzzy-cli") {
    private val file by option("--file", help = "Path to a JSON rule set file (reads stdin if omitted)")

    override fun run() {
        val jsonText = if (file != null) {
            File(file!!).readText()
        } else {
            generateSequence(::readLine).joinToString("\n")
        }

        val json = Json { ignoreUnknownKeys = true }
        val ruleSet = json.decodeFromString<FuzzyRuleSet>(jsonText)

        val service = FuzzyInferenceService()
        val outputs = service.infer(ruleSet)

        echo(json.encodeToString(InferenceResult(outputs = outputs)))
    }
}

fun main(args: Array<String>) = FuzzyInferenceCli().main(args)
