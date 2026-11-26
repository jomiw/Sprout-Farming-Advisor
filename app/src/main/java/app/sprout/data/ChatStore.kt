package app.sprout.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * One saved exchange.
 *
 * [sourceTitles] rather than source ids, because the point of keeping them is
 * so the farmer can see later where an answer came from, and an id means
 * nothing to them.
 */
@Serializable
data class SavedTurn(
    val id: Long,
    val question: String,
    val answer: String,
    val langCode: String,
    val sourceTitles: List<String> = emptyList(),
    val starred: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
private data class ChatFile(val turns: List<SavedTurn> = emptyList())

/**
 * History of everything asked, on disk.
 *
 * A plain JSON file rather than a database: the volume is tens of rows, the
 * access pattern is "read all, append one", and a Room setup would add an
 * annotation processor to the build for no benefit at this size.
 *
 * Trimmed to [MAX] entries so a phone that gets used daily for a season does
 * not end up parsing a megabyte of JSON on every launch.
 */
class ChatStore(context: Context) {

    private val file = File(context.filesDir, "chat_history.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    private val _turns = MutableStateFlow<List<SavedTurn>>(emptyList())
    val turns: StateFlow<List<SavedTurn>> = _turns

    suspend fun load() = withContext(Dispatchers.IO) {
        _turns.value = runCatching {
            if (!file.exists()) emptyList()
            else json.decodeFromString(ChatFile.serializer(), file.readText()).turns
        }.getOrDefault(emptyList())
    }

    suspend fun add(turn: SavedTurn) = withContext(Dispatchers.IO) {
        val next = (listOf(turn) + _turns.value).take(MAX)
        _turns.value = next
        persist(next)
    }

    suspend fun toggleStar(id: Long) = withContext(Dispatchers.IO) {
        val next = _turns.value.map { if (it.id == id) it.copy(starred = !it.starred) else it }
        _turns.value = next
        persist(next)
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        val next = _turns.value.filterNot { it.id == id }
        _turns.value = next
        persist(next)
    }

    suspend fun clearUnstarred() = withContext(Dispatchers.IO) {
        // Starred answers survive a clear. Someone who deliberately kept an
        // answer should not lose it to a tidy-up button.
        val next = _turns.value.filter { it.starred }
        _turns.value = next
        persist(next)
    }

    private fun persist(list: List<SavedTurn>) {
        runCatching { file.writeText(json.encodeToString(ChatFile.serializer(), ChatFile(list))) }
    }

    private companion object { const val MAX = 200 }
}
