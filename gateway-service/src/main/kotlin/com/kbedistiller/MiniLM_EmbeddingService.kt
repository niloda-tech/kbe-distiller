@file:Suppress("ClassName")

package com.kbedistiller

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxValue
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.LongBuffer
import java.nio.file.Path
import kotlin.math.sqrt

/**
 * Singleton service that embeds text using the all-MiniLM-L6-v2 ONNX model.
 * Thread-safe: both OrtSession and HuggingFaceTokenizer support concurrent reads.
 */
class MiniLM_EmbeddingService(modelDir: Path) {

    private val tokenizer: HuggingFaceTokenizer =
        HuggingFaceTokenizer.newInstance(modelDir.resolve("tokenizer.json"))
    private val ortEnv: OrtEnvironment =
        OrtEnvironment.getEnvironment()
    private val ortSession: OrtSession =
        ortEnv.createSession(modelDir.resolve("model.onnx").toString())

    /** Pre-computed reference embeddings for cat-related phrases. */
    val referenceEmbeddings: List<FloatArray> = CAT_REFERENCE_PHRASES.map { embed(it) }

    /**
     * Tokenize and run inference to produce a 384-dim L2-normalized embedding.
     */
    fun embed(text: String): FloatArray {
        val encoding = tokenizer.encode(text)

        val inputIds = encoding.ids
        val attentionMask = encoding.attentionMask
        val tokenTypeIds = encoding.typeIds
        val seqLen = inputIds.size.toLong()
        val shape = longArrayOf(1, seqLen)

        val inputIdsTensor = OnnxTensor.createTensor(
            ortEnv, LongBuffer.wrap(inputIds), shape
        )
        val attentionMaskTensor = OnnxTensor.createTensor(
            ortEnv, LongBuffer.wrap(attentionMask), shape
        )
        val tokenTypeIdsTensor = OnnxTensor.createTensor(
            ortEnv, LongBuffer.wrap(tokenTypeIds), shape
        )

        val inputs = mapOf(
            "input_ids" to inputIdsTensor,
            "attention_mask" to attentionMaskTensor,
            "token_type_ids" to tokenTypeIdsTensor
        )

        val results = ortSession.run(inputs)

        // last_hidden_state shape: [1, seqLen, 384]

        val lastHiddenState = results[0].as3dFloatArray()

        // Mean-pool using attention mask
        val embeddingDim = lastHiddenState[0].size
        val pooled = FloatArray(embeddingDim)
        var maskSum = 0f

        for (i in lastHiddenState.indices) {
            val mask = attentionMask[i].toFloat()
            maskSum += mask
            for (j in 0 until embeddingDim) {
                pooled[j] += lastHiddenState[i][j] * mask
            }
        }

        if (maskSum > 0f) {
            for (j in pooled.indices) {
                pooled[j] /= maskSum
            }
        }

        // L2-normalize
        var norm = 0f
        for (v in pooled) norm += v * v
        norm = sqrt(norm)
        if (norm > 0f) {
            for (j in pooled.indices) {
                pooled[j] /= norm
            }
        }

        // Clean up native tensors
        inputIdsTensor.close()
        attentionMaskTensor.close()
        tokenTypeIdsTensor.close()
        results.close()

        return pooled
    }

    @Suppress("UNCHECKED_CAST")
    private fun OnnxValue.as3dFloatArray(): Array<FloatArray> =
        (this.value as Array<Array<FloatArray>>)[0]

    /**
     * Cosine similarity between two L2-normalized vectors (= dot product).
     */
    fun cosineSimilarity(a: FloatArray, b: FloatArray): Double {
        var dot = 0.0
        for (i in a.indices) {
            dot += a[i].toDouble() * b[i].toDouble()
        }
        return dot
    }

    /**
     * Compute max cosine similarity against reference cat embeddings, scaled to 0–10.
     */
    fun scoreAgainstReferences(textEmbedding: FloatArray): Double {
        val maxSim = referenceEmbeddings.maxOf { cosineSimilarity(textEmbedding, it) }
        // Similarity typically ranges 0.0–1.0 for normalized vectors; scale to 0–10
        return minOf(10.0, maxOf(0.0, maxSim * 10.0))
    }

    companion object {
        val CAT_REFERENCE_PHRASES = listOf(
            "a cat sitting on a windowsill",
            "kitten playing with a ball of yarn",
            "my cat purrs when I pet her",
            "the cat knocked something off the table",
            "a fluffy cat curled up sleeping",
            "she likes to chase laser pointers",
            "he kneads the blanket before lying down",
            "the cat is grooming herself",
            "a stray cat appeared on my porch",
            "the kitten is climbing the curtains",
            "my cat loves to sit in cardboard boxes",
            "she brings me dead mice as gifts",
            "the cat hisses when startled",
            "a tabby cat with green eyes",
            "the cat is rubbing against my legs",
            "my cat sleeps 16 hours a day",
            "the kitten has tiny toe beans",
            "she does zoomies at 3am every night",
            "the cat stares out the window at birds",
            "a calico cat with a fluffy tail"
        )
    }
}
