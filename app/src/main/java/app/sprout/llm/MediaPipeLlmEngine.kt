package app.sprout.llm

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.tasks.genai.llminference.GraphOptions
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File

/**
 * Runs a Gemma `.task` model on the handset through MediaPipe's LLM Inference
 * API. No network, no API key, no per-token cost.
 *
 * The model is loaded once and kept; creating it takes several seconds and a
 * couple of gigabytes, so this is deliberately a single long-lived instance
 * owned by the app container rather than per screen.
 *
 * Vision is decided here, not assumed upstream. Most of the models people will
 * actually install (Gemma 3 1B, the smallest and most downloadable) are
 * text-only; only the Gemma 3n family takes images. An engine that cannot see
 * must say so, because the alternative — a prompt claiming there is a photo
 * that the model never receives — produces confident descriptions of things
 * that are not there.
 */
class MediaPipeLlmEngine(
    context: Context,
    private val modelFile: File,
    /** The model's original filename, used to judge its capabilities. */
    modelName: String,
    private val maxTokens: Int = 1024,
) : LlmEngine {

    override val label = "Gemma on-device"
    override val isGenerative = true

    /** True when the image classes exist in this APK at all. */
    val imageRuntimePresent: Boolean get() = MpImageBridge.isAvailable

    /**
     * Capability by name first — Gemma 3n ("3n", "e2b", "e4b") and the
     * PaliGemma family take images — and by size as a backstop: every
     * vision-capable model in this family is over 2GB even at int4, while
     * the text-only 1B builds stay near half a gigabyte. The backstop means
     * a renamed file ("model (1).task") still gets its photo support.
     */
    override val supportsVision: Boolean =
        MpImageBridge.isAvailable && (
            VISION_HINTS.any { modelName.lowercase().contains(it) } ||
                modelFile.length() >= 2L * 1024 * 1024 * 1024
        )

    private val inference: LlmInference = LlmInference.createFromOptions(
        context,
        LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelFile.absolutePath)
            .setMaxTokens(maxTokens)
            .setMaxTopK(TOP_K)
            .apply {
                // Only declared for vision models. Asking a text-only model to
                // reserve image slots can fail the load outright.
                if (supportsVision) setMaxNumImages(1)
            }
            .build()
    )

    override fun generate(prompt: String, image: Bitmap?): Flow<String> = callbackFlow {
        val wantsVision = image != null && supportsVision

        val session = LlmInferenceSession.createFromOptions(
            inference,
            LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTopK(TOP_K)
                // Low temperature on purpose. This is advisory content; we want
                // the model to stay close to the retrieved passage, not to be
                // interesting about it.
                .setTemperature(0.3f)
                .setGraphOptions(
                    GraphOptions.builder()
                        .setEnableVisionModality(wantsVision)
                        .build()
                )
                .build()
        )

        try {
            session.addQueryChunk(prompt)
            if (wantsVision) MpImageBridge.addImage(session, image!!)

            session.generateResponseAsync { partial, done ->
                if (partial != null) trySend(partial)
                if (done) close()
            }
        } catch (t: Throwable) {
            close(t)
        }

        awaitClose { runCatching { session.close() } }
    }

    override fun close() {
        runCatching { inference.close() }
    }

    private companion object {
        const val TOP_K = 40
        val VISION_HINTS = listOf("3n", "e2b", "e4b", "vision", "vlm", "pali")
    }
}

/**
 * Attaches a Bitmap to an inference session without compiling against
 * MediaPipe's image classes.
 *
 * `BitmapImageBuilder` and `MPImage` live in `com.google.mediapipe.framework.image`.
 * That package ships inside the `tasks-genai` artifact at runtime, but is not
 * published as part of its API, so importing it directly fails to compile with
 * "Cannot access class" unless you add a second MediaPipe artifact whose exact
 * version has to match. Rather than make the build depend on guessing that
 * version, we bind to the classes reflectively at runtime.
 *
 * The trade is real and deliberate: we give up compile-time type safety on this
 * one call in exchange for a build that cannot break on a version mismatch. If
 * the classes turn out to be absent, [isAvailable] is false, vision is simply
 * not enabled, and text answers carry on working.
 */
internal object MpImageBridge {

    private const val TAG = "MpImageBridge"
    private const val BUILDER = "com.google.mediapipe.framework.image.BitmapImageBuilder"
    private const val IMAGE = "com.google.mediapipe.framework.image.MPImage"

    val isAvailable: Boolean by lazy {
        runCatching {
            Class.forName(BUILDER)
            Class.forName(IMAGE)
            true
        }.getOrElse {
            Log.i(TAG, "MediaPipe image classes not present; vision disabled")
            false
        }
    }

    /** @return true if the image was attached. */
    fun addImage(session: LlmInferenceSession, bitmap: Bitmap): Boolean = runCatching {
        val builderClass = Class.forName(BUILDER)
        val imageClass = Class.forName(IMAGE)

        val builder = builderClass.getConstructor(Bitmap::class.java).newInstance(bitmap)
        val mpImage = builderClass.getMethod("build").invoke(builder)

        session.javaClass.getMethod("addImage", imageClass).invoke(session, mpImage)
        true
    }.getOrElse { t ->
        Log.w(TAG, "Could not attach image to session: ${t.message}")
        false
    }
}
