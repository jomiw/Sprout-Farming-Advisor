package app.sprout.llm

import android.content.Context
import app.sprout.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed interface ModelState {
    data object Absent : ModelState
    data class Downloading(val percent: Int) : ModelState
    data class Ready(val file: File, val sizeBytes: Long) : ModelState
    data class Failed(val reason: String) : ModelState
}

/**
 * Finds the model file, or fetches it once.
 *
 * The model is not bundled in the APK because Play caps a base APK at 200MB and
 * a 4B model quantised to int4 is roughly 2.5GB. Shipping it as an asset pack
 * is possible but makes the build far more awkward than it needs to be for a
 * demo, and the download-once path is what production apps in this space use
 * anyway.
 *
 * Two ways to get the file onto the phone:
 *
 *  1. Download in-app over wifi, which needs [REMOTE_URL] to point at a model
 *     you are allowed to redistribute.
 *  2. Push it over adb, which is what you want when demonstrating on a laptop:
 *
 *     adb push gemma-3n-E2B-it-int4.task /data/local/tmp/
 *     adb shell run-as app.sprout cp /data/local/tmp/gemma-3n-E2B-it-int4.task files/
 *
 * The app works without either; it just answers from the corpus instead.
 */
class ModelManager(private val context: Context) {

    val modelFile: File get() = File(context.filesDir, BuildConfig.MODEL_FILE_NAME)

    /**
     * Imported models are copied to a fixed path, which destroys the one piece
     * of metadata a .task file carries: its name. The name is how we tell a
     * text-only Gemma 3 1B from a vision-capable Gemma 3n, so it is kept in a
     * sidecar. A model pushed over adb has no sidecar and keeps the configured
     * filename, which names a 3n model and is therefore still truthful.
     */
    private val metaFile: File get() = File(context.filesDir, "model.meta")

    fun rememberOriginalName(name: String) {
        runCatching { metaFile.writeText(name.trim()) }
    }

    fun originalName(): String =
        runCatching { metaFile.readText().trim().ifEmpty { null } }.getOrNull()
            ?: modelFile.name

    fun currentState(): ModelState {
        val f = modelFile
        // A partial download left behind by a dropped connection is worse than
        // no file at all, because MediaPipe fails deep inside native code.
        return if (f.exists() && f.length() > MIN_PLAUSIBLE_BYTES) {
            ModelState.Ready(f, f.length())
        } else {
            ModelState.Absent
        }
    }

    fun download(url: String = REMOTE_URL): Flow<ModelState> = flow {
        if (url.isBlank()) {
            emit(ModelState.Failed("No model URL is configured in ModelManager.REMOTE_URL"))
            return@flow
        }

        emit(ModelState.Downloading(0))
        val target = modelFile
        val partial = File(target.absolutePath + ".part")

        try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
            }
            conn.inputStream.use { input ->
                val total = conn.contentLengthLong
                partial.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var read: Int
                    var written = 0L
                    var lastPercent = -1
                    while (input.read(buf).also { read = it } > 0) {
                        out.write(buf, 0, read)
                        written += read
                        if (total > 0) {
                            val pct = ((written * 100) / total).toInt()
                            if (pct != lastPercent) {
                                lastPercent = pct
                                emit(ModelState.Downloading(pct))
                            }
                        }
                    }
                }
            }
            // Rename only once the whole file is down, so a crash mid-download
            // never leaves something that looks loadable.
            if (partial.renameTo(target)) {
                emit(ModelState.Ready(target, target.length()))
            } else {
                emit(ModelState.Failed("Could not move the downloaded file into place"))
            }
        } catch (t: Throwable) {
            partial.delete()
            emit(ModelState.Failed(t.message ?: "Download failed"))
        }
    }.flowOn(Dispatchers.IO)

    fun delete(): Boolean {
        metaFile.delete()
        return modelFile.delete()
    }

    companion object {
        /**
         * Left empty on purpose. Point it at a model you have the rights to
         * redistribute, and read the licence first — Gemma ships under terms
         * that govern how you may pass the weights on.
         */
        const val REMOTE_URL = ""

        private const val MIN_PLAUSIBLE_BYTES = 100L * 1024 * 1024
    }
}
