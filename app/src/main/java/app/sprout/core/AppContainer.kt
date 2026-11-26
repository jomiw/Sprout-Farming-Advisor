package app.sprout.core

import android.content.Context
import app.sprout.data.ChatStore
import app.sprout.data.KnowledgeBase
import app.sprout.data.ProfileStore
import app.sprout.llm.LlmEngine
import app.sprout.llm.MediaPipeLlmEngine
import app.sprout.llm.ModelManager
import app.sprout.llm.ModelState
import app.sprout.rag.Bm25Retriever
import app.sprout.voice.SpeechListener
import app.sprout.voice.Speaker

/**
 * Hand-rolled dependency graph. One file, no annotation processor, no build
 * time cost. The app is small enough that Hilt would be ceremony.
 */
class AppContainer(context: Context) {

    private val app = context.applicationContext

    val knowledgeBase: KnowledgeBase = KnowledgeBase.load(app)
    val retriever = Bm25Retriever(knowledgeBase)
    val profiles = ProfileStore(app)
    val chats = ChatStore(app)
    val models = ModelManager(app)
    val speech = SpeechListener(app)
    val speaker = Speaker(app)

    /**
     * Loading a model costs seconds and gigabytes, so it happens once and is
     * held for the process lifetime. Null until [tryLoadModel] succeeds, which
     * is the normal state before anyone has downloaded one.
     */
    @Volatile
    var generativeEngine: LlmEngine? = null
        private set

    fun modelState(): ModelState = models.currentState()

    /**
     * @return true if a real model is now loaded. Safe to call repeatedly; it
     * does nothing when an engine already exists.
     */
    fun tryLoadModel(): Boolean {
        generativeEngine?.let { return true }
        val state = models.currentState()
        if (state !is ModelState.Ready) return false
        return runCatching {
            generativeEngine = MediaPipeLlmEngine(app, state.file, models.originalName())
            true
        }.getOrElse {
            // A corrupt or half-written file throws inside native code. Better
            // to drop back to reference mode than to take the app down.
            generativeEngine = null
            false
        }
    }

    /** Copies a .task the user picked with the file manager into app storage. */
    fun importModel(stream: java.io.InputStream, originalName: String): Boolean = runCatching {
        unloadModel()
        models.modelFile.outputStream().use { out -> stream.copyTo(out) }
        models.rememberOriginalName(originalName)
        tryLoadModel()
    }.getOrDefault(false)

    fun unloadModel() {
        generativeEngine?.close()
        generativeEngine = null
    }
}
