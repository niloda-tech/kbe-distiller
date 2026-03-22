package com.kbedistiller

import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertTrue

class MiniLMEmbeddingServiceTest {

    private val service: MiniLM_EmbeddingService by lazy {
        val modelDir = System.getenv("EMBEDDING_MODEL_PATH")?.let { Paths.get(it) }
            ?: Paths.get("../gateway-service/src/main/resources/models/all-MiniLM-L6-v2")
        MiniLM_EmbeddingService(modelDir)
    }

    @Test
    fun `embed returns 384-dim normalized vector`() {
        val vec = service.embed("a cat sitting on a windowsill")
        assert(vec.size == 384) { "Expected 384 dims, got ${vec.size}" }

        // Check L2 norm ≈ 1.0
        val norm = Math.sqrt(vec.sumOf { it.toDouble() * it.toDouble() })
        assertTrue(norm in 0.99..1.01, "Expected unit norm, got $norm")
    }

    @Test
    fun `cat description scores higher than non-cat description`() {
        val catVec = service.embed("a fluffy kitten purring on my lap")
        val dogVec = service.embed("a golden retriever fetching a ball in the park")
        val carVec = service.embed("the new sedan has a turbocharged engine")

        val catScore = service.scoreAgainstReferences(catVec)
        val dogScore = service.scoreAgainstReferences(dogVec)
        val carScore = service.scoreAgainstReferences(carVec)

        println("Cat score: $catScore")
        println("Dog score: $dogScore")
        println("Car score: $carScore")

        assertTrue(catScore > dogScore, "Cat ($catScore) should score higher than dog ($dogScore)")
        assertTrue(catScore > carScore, "Cat ($catScore) should score higher than car ($carScore)")
        assertTrue(dogScore > carScore, "Dog ($dogScore) should score higher than car ($carScore) (animals share some similarity)")
    }

    @Test
    fun `zero-keyword cat description still gets meaningful score`() {
        // This is the key case: descriptions with no cat keywords
        val subtleVec = service.embed("She is white with one blue eye and one green eye")
        val subtleScore = service.scoreAgainstReferences(subtleVec)

        val explicitVec = service.embed("my tabby cat loves to purr")
        val explicitScore = service.scoreAgainstReferences(explicitVec)

        val nonAnimalVec = service.embed("the quarterly earnings report exceeded expectations")
        val nonAnimalScore = service.scoreAgainstReferences(nonAnimalVec)

        println("Subtle cat score: $subtleScore")
        println("Explicit cat score: $explicitScore")
        println("Non-animal score: $nonAnimalScore")

        assertTrue(subtleScore > nonAnimalScore, "Subtle cat ($subtleScore) should beat non-animal ($nonAnimalScore)")
        assertTrue(explicitScore > subtleScore, "Explicit cat ($explicitScore) should beat subtle ($subtleScore)")
    }

    @Test
    fun `cosine similarity is symmetric and bounded`() {
        val a = service.embed("hello world")
        val b = service.embed("goodbye world")

        val simAB = service.cosineSimilarity(a, b)
        val simBA = service.cosineSimilarity(b, a)

        assertTrue(Math.abs(simAB - simBA) < 1e-6, "Similarity should be symmetric")
        assertTrue(simAB in -1.0..1.0, "Similarity should be in [-1, 1], got $simAB")
    }

    @Test
    fun `reference embeddings are precomputed at startup`() {
        assertTrue(service.referenceEmbeddings.size == MiniLM_EmbeddingService.CAT_REFERENCE_PHRASES.size,
            "Should have ${MiniLM_EmbeddingService.CAT_REFERENCE_PHRASES.size} reference embeddings")
    }
}
