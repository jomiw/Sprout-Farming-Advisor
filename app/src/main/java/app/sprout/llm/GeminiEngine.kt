package app.sprout.llm

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cloud fallback through the Gemini API's free tier.
 *
 * This exists for one reason: photos. Running a 3GB vision model next to an
 * image encoder is more memory than a budget handset has, and Android answers
 * that by killing the process — the "app crashes when I upload an image"
 * report, verified on a real device. A photo sent to the cloud costs a little
 * privacy and needs a connection, but it comes back with a real answer instead
 * of a dead app. Text and voice stay on the phone; this engine is only
 * preferred when a photo is attached, or when no local model is installed.
 *
 * The key is the farmer's own, pasted in Settings, stored only on the phone,
 * and sent only to Google's API endpoint. Nothing here ships with a key.
 */
class GeminiEngine(private val apiKey: String) : LlmEngine {

    override val label = "Gemini (cloud)"
    override val isGenerative = true
    override val supportsVision = true

    override fun generate(prompt: String, image: Bitmap?): Flow<String> = flow {
        emit(request(prompt, image))
    }.flowOn(Dispatchers.IO)

    private fun request(prompt: String, image: Bitmap?): String {
        var lastError: IOException? = null
        // Newest first; if an account's tier does not serve it yet, the older
        // flash model answers instead. Both sit inside the free tier.
        for ((index, model) in MODELS.withIndex()) {
            try {
                return call(model, prompt, image)
            } catch (e: HttpFailure) {
                // 404 = this account/tier doesn't have the model; try the next.
                if (e.code == 404 && index < MODELS.lastIndex) continue
                throw IOException(friendly(e))
            } catch (e: IOException) {
                lastError = e
            }
        }
        throw lastError ?: IOException("No connection. Photo questions need internet.")
    }

    private fun call(model: String, prompt: String, image: Bitmap?): String {
        val body = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", prompt) })
                        if (image != null) add(buildJsonObject {
                            putJsonObject("inline_data") {
                                put("mime_type", "image/jpeg")
                                put("data", jpegBase64(image))
                            }
                        })
                    })
                })
            })
            putJsonObject("generationConfig") {
                put("temperature", 0.4)
                put("maxOutputTokens", 512)
            }
        }.toString()

        val url = URL("$BASE/models/$model:generateContent?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(body.toByteArray()) }

        val status = conn.responseCode
        val text = (if (status in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (status !in 200..299) throw HttpFailure(status, text)

        val root = Json.parseToJsonElement(text).jsonObject
        val answer = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
            ?.joinToString("")
            ?.trim()
        if (answer.isNullOrEmpty()) {
            val blocked = root["promptFeedback"]?.jsonObject
                ?.get("blockReason")?.jsonPrimitive?.content
            throw IOException(
                if (blocked != null) "The cloud service declined this request ($blocked)."
                else "The cloud service sent back an empty answer. Try again."
            )
        }
        return answer
    }

    /**
     * 80% JPEG at the already-downscaled resolution: detail survives for leaf
     * symptoms, and the upload stays around 100-200KB — a few seconds on
     * rural 4G rather than a minute.
     */
    private fun jpegBase64(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private class HttpFailure(val code: Int, val body: String) : IOException("HTTP $code")

    private fun friendly(e: HttpFailure): String = when (e.code) {
        400, 401, 403 -> "The API key was not accepted. Check it in Settings."
        429 -> "Free limit reached for now. Wait a minute and try again."
        else -> "Cloud error ${e.code}. Try again."
    }

    private companion object {
        const val BASE = "https://generativelanguage.googleapis.com/v1beta"
        val MODELS = listOf("gemini-2.5-flash", "gemini-2.0-flash")
    }
}
