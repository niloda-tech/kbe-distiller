package com.kbedistiller.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.main
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.kbedistiller.MiniLM_EmbeddingService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.nio.file.Paths

class EmbeddingCli : CliktCommand(name = "embedding-cli") {
    override fun run() = Unit
}

private fun resolveModelPath(modelPath: String?): java.nio.file.Path {
    val path = modelPath
        ?: System.getenv("EMBEDDING_MODEL_PATH")
        ?: error("Provide --model-path or set EMBEDDING_MODEL_PATH env var")
    return Paths.get(path)
}

private fun resolveText(text: String?, file: String?): String {
    return when {
        text != null -> text
        file != null -> File(file).readText().trim()
        else -> generateSequence(::readLine).joinToString("\n")
    }
}

class EmbedCommand : CliktCommand(name = "embed") {
    override fun help(context: com.github.ajalt.clikt.core.Context) = "Embed text into a 384-dim vector"
    private val text by option("--text", help = "Text to embed")
    private val file by option("--file", help = "File containing text to embed")
    private val modelPath by option("--model-path", help = "Path to the MiniLM model directory")

    override fun run() {
        val service = MiniLM_EmbeddingService(resolveModelPath(modelPath))
        val input = resolveText(text, file)
        val embedding = service.embed(input)

        val jsonArray = JsonArray(embedding.map { JsonPrimitive(it) })
        val json = Json { prettyPrint = false }
        echo("""{"embedding": $jsonArray}""")
    }
}

class ScoreCommand : CliktCommand(name = "score") {
    override fun help(context: com.github.ajalt.clikt.core.Context) = "Score text against cat reference embeddings"
    private val text by option("--text", help = "Text to score")
    private val file by option("--file", help = "File containing text to score")
    private val modelPath by option("--model-path", help = "Path to the MiniLM model directory")

    override fun run() {
        val service = MiniLM_EmbeddingService(resolveModelPath(modelPath))
        val input = resolveText(text, file)
        val embedding = service.embed(input)
        val score = service.scoreAgainstReferences(embedding)
        echo("""{"score": $score}""")
    }
}

fun main(args: Array<String>) = EmbeddingCli()
    .subcommands(EmbedCommand(), ScoreCommand())
    .main(args)
