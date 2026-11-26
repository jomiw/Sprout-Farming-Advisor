package app.sprout.data

import android.content.Context
import app.sprout.core.Lang
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One retrievable passage.
 *
 * Every field that the farmer will read is stored per language, so the app can
 * answer in Tamil even when the language model is not installed yet. The
 * [keywords] map is what makes cross-language retrieval possible without an
 * embedding model: a Tamil query matches the Tamil keywords of the chunk, and
 * we then serve the Tamil text of that same chunk.
 */
@Serializable
data class Chunk(
    val id: String,
    val crop: String,
    val topic: String,
    val stage: String = "any",
    /** "general" or "restricted". Restricted chunks refuse to produce numbers. */
    val safety: String = "general",
    val keywords: Map<String, List<String>> = emptyMap(),
    val title: Map<String, String> = emptyMap(),
    val text: Map<String, String> = emptyMap(),
) {
    fun title(lang: Lang): String = title[lang.code] ?: title["en"] ?: id
    fun text(lang: Lang): String = text[lang.code] ?: text["en"].orEmpty()
    fun keywords(lang: Lang): List<String> = keywords[lang.code].orEmpty()
    val isRestricted: Boolean get() = safety == "restricted"
}

@Serializable
data class KnowledgeBaseFile(
    val version: Int = 1,
    val provenance: String = "",
    val languages: List<String> = emptyList(),
    val chunks: List<Chunk> = emptyList(),
)

/**
 * Loads the bundled corpus once and keeps it in memory. Sixteen chunks is
 * nothing; if this grows past a few thousand, move it to SQLite FTS rather than
 * scaling this class.
 */
class KnowledgeBase private constructor(val file: KnowledgeBaseFile) {

    val chunks: List<Chunk> get() = file.chunks

    /** Shown in the UI so nobody mistakes demo content for real agronomy. */
    val provenance: String get() = file.provenance

    fun byId(id: String): Chunk? = chunks.firstOrNull { it.id == id }

    fun forCrop(crop: String): List<Chunk> =
        chunks.filter { it.crop.equals(crop, ignoreCase = true) || it.crop == "general" }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        @Volatile private var instance: KnowledgeBase? = null

        fun load(context: Context): KnowledgeBase = instance ?: synchronized(this) {
            instance ?: run {
                val raw = context.assets.open("kb/kb.json").bufferedReader().use { it.readText() }
                KnowledgeBase(json.decodeFromString(KnowledgeBaseFile.serializer(), raw)).also { instance = it }
            }
        }
    }
}
