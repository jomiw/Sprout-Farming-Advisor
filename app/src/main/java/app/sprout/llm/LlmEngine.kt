package app.sprout.llm

import android.graphics.Bitmap
import kotlinx.coroutines.flow.Flow

/**
 * Anything that can turn a prompt into words.
 *
 * Two implementations exist. [MediaPipeLlmEngine] runs a real model on the
 * handset. [RetrievalOnlyEngine] does not, and reads the retrieved passage out
 * instead. The second one is not a stub — it is what the app uses before the
 * 2.5GB model has been downloaded, which on a rural connection may be never.
 * The app has to be useful in that state.
 */
interface LlmEngine {

    /** Human-readable name for the Settings screen. */
    val label: String

    /** False when we are falling back to retrieval only, so the UI can say so. */
    val isGenerative: Boolean

    /**
     * Whether this engine can actually look at a photo. False by default,
     * because claiming vision you don't have is how a laptop gets diagnosed
     * as a crop field: the prompt said "describe the photo", the model never
     * received any photo, and it confabulated one.
     */
    val supportsVision: Boolean get() = false

    /**
     * Emits partial text as it is produced. Callers concatenate.
     *
     * Streaming is not a nicety here. On a mid-range phone a full answer takes
     * ten to twenty seconds, and the voice layer starts speaking the first
     * sentence while the rest is still being generated, which is the difference
     * between a usable voice assistant and one that feels broken.
     */
    fun generate(prompt: String, image: Bitmap? = null): Flow<String>

    fun close() {}
}
