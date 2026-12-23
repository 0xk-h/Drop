package com.drop.expenses.sort

import com.drop.expenses.data.Category
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.LongBuffer
import kotlin.math.sqrt

/** Turns text into a vector where similar meanings point the same way. */
fun interface Embedder {
    fun embed(text: String): FloatArray
}

/** all-MiniLM-L6-v2, running on the phone. */
class MiniLm(model: ByteArray, vocabulary: List<String>) : Embedder {
    private val env = OrtEnvironment.getEnvironment()
    private val session = env.createSession(model, OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) })
    private val tokenizer = WordPiece(vocabulary)

    override fun embed(text: String): FloatArray {
        val ids = tokenizer.encode(text)
        val shape = longArrayOf(1, ids.size.toLong())
        fun tensor(values: LongArray) = OnnxTensor.createTensor(env, LongBuffer.wrap(values), shape)

        val inputs = mapOf(
            "input_ids" to tensor(ids),
            "attention_mask" to tensor(LongArray(ids.size) { 1 }),
            "token_type_ids" to tensor(LongArray(ids.size)),
        )
        try {
            session.run(inputs).use { result ->
                @Suppress("UNCHECKED_CAST")
                val tokens = (result[0].value as Array<Array<FloatArray>>)[0]
                val mean = FloatArray(tokens[0].size) { i -> tokens.sumOf { it[i].toDouble() }.toFloat() / tokens.size }
                val length = sqrt(mean.sumOf { (it * it).toDouble() }).toFloat()
                return FloatArray(mean.size) { mean[it] / length }
            }
        } finally {
            inputs.values.forEach { it.close() }
        }
    }
}

/** Finds the group whose known examples are closest in meaning. */
class MeaningMatcher(
    private val embedder: Embedder,
    starter: List<Pair<String, Category>>,
) {
    private val cache = HashMap<String, FloatArray>()
    private val starter = starter.map { (text, category) -> embedder.embed(text) to category }

    fun guess(text: String, corrections: List<Pair<String, Category>>): Guess? {
        if (words(text).isEmpty()) return null
        val target = embedder.embed(text)
        val learned = corrections.map { (example, category) ->
            cache.getOrPut(example) { embedder.embed(example) } to category
        }
        // Averaging the closest few examples keeps one odd match from deciding it.
        return (starter + learned)
            .groupBy({ it.second }, { dot(target, it.first) })
            .map { (category, scores) -> Guess(category, scores.sortedDescending().take(NEAREST).average().toFloat()) }
            .maxByOrNull { it.confidence }
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }

    private companion object { const val NEAREST = 2 }
}
