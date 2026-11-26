package app.sprout.rag

import app.sprout.core.Lang
import app.sprout.data.Chunk
import app.sprout.data.KnowledgeBase
import kotlin.math.ln

data class Hit(val chunk: Chunk, val score: Double)

/**
 * Okapi BM25 over the bundled corpus.
 *
 * Embeddings would be better on a large corpus, but on sixteen chunks they
 * would cost a 120MB model, an ONNX runtime and a cold-start delay to beat
 * keyword search by very little. BM25 in plain Kotlin has no dependencies, no
 * download, and runs in under a millisecond.
 *
 * Every chunk is indexed in all four languages at once — its own text plus the
 * keyword lists for every language. That is what lets a Tamil question find a
 * chunk and then be answered from the Tamil copy of it.
 */
class Bm25Retriever(kb: KnowledgeBase) {

    private val k1 = 1.5
    private val b = 0.75

    private data class Doc(val chunk: Chunk, val terms: Map<String, Int>, val length: Int)

    private val docs: List<Doc> = kb.chunks.map { chunk ->
        val bag = mutableListOf<String>()
        for (lang in Lang.entries) {
            bag += Tokenizer.expand(chunk.title(lang))
            bag += Tokenizer.expand(chunk.text(lang))
            // Keywords carry triple weight: they are the hand-written hooks that
            // make a colloquial spoken question land on the right passage.
            repeat(3) { chunk.keywords(lang).forEach { kw -> bag += Tokenizer.expand(kw) } }
        }
        bag += Tokenizer.expand(chunk.crop)
        bag += Tokenizer.expand(chunk.topic)
        Doc(chunk, bag.groupingBy { it }.eachCount(), bag.size)
    }

    private val avgLen: Double = docs.map { it.length }.average().takeIf { !it.isNaN() } ?: 1.0

    private val idf: Map<String, Double> = buildMap {
        val n = docs.size.toDouble()
        docs.flatMap { it.terms.keys }.distinct().forEach { term ->
            val df = docs.count { it.terms.containsKey(term) }.toDouble()
            // +1 inside the log keeps the value positive for terms in every doc.
            put(term, ln(1.0 + (n - df + 0.5) / (df + 0.5)))
        }
    }

    /**
     * @param minScore guards against answering from a chunk that merely shares a
     * stopword with the question. Below it we would rather say we don't know.
     */
    fun search(query: String, topK: Int = 3, minScore: Double = 0.8): List<Hit> {
        val terms = Tokenizer.expand(query)
        if (terms.isEmpty()) return emptyList()

        // Naming a crop is the clearest signal of intent a farmer gives us, so
        // it reweights the whole ranking rather than just adding a few points.
        val askedCrops = CropLexicon.detect(query)

        return docs.map { doc ->
            var score = 0.0
            for (term in terms) {
                val tf = doc.terms[term] ?: continue
                val weight = idf[term] ?: continue
                val norm = tf * (k1 + 1) / (tf + k1 * (1 - b + b * doc.length / avgLen))
                score += weight * norm
            }
            Hit(doc.chunk, score * cropBoost(doc.chunk.crop, askedCrops))
        }
            .filter { it.score >= minScore }
            .sortedByDescending { it.score }
            .take(topK)
    }

    /**
     * No crop named: leave the ranking alone. Crop named: promote that crop,
     * leave cross-crop advice alone, and push other crops down hard, because a
     * cotton answer to a paddy question is worse than no answer.
     */
    private fun cropBoost(chunkCrop: String, askedCrops: Set<String>): Double = when {
        askedCrops.isEmpty() -> 1.0
        chunkCrop in askedCrops -> 2.0
        chunkCrop == "general" -> 1.0
        else -> 0.35
    }
}
