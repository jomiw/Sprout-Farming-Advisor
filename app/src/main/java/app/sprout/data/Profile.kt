package app.sprout.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.sprout.core.Lang
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/**
 * What the app knows about this farmer.
 *
 * Deliberately small. Everything here earns its place by changing an answer or
 * a reminder; nothing is collected because it might be useful later. It never
 * leaves the handset — there is no server to send it to.
 */
data class Profile(
    val name: String = "",
    val district: String = "",
    val primaryCrop: String = "",
    val landSizeAcres: Float = 0f,
    /** Epoch millis, 0 when unknown. Drives the whole crop calendar. */
    val sowingDateMillis: Long = 0L,
    val lang: Lang = Lang.ENGLISH,
    /** Reading comfort, 1.0 normal. Stored per farmer, not per device. */
    val textScale: Float = 1f,
    /** After speaking an answer, listen again without another button press. */
    val conversationMode: Boolean = true,
    /**
     * Optional Gemini API key for photo questions and no-model fallback.
     * Lives in this phone's DataStore only; the app never bundles one and
     * never sends it anywhere except Google's own API endpoint.
     */
    val apiKey: String = "",
    val onboarded: Boolean = false,
) {
    val isUsable: Boolean get() = primaryCrop.isNotBlank() || district.isNotBlank()

    fun daysSinceSowing(now: Long = System.currentTimeMillis()): Int? {
        if (sowingDateMillis <= 0L) return null
        val days = TimeUnit.MILLISECONDS.toDays(now - sowingDateMillis)
        return days.toInt().takeIf { it >= 0 }
    }
}

private val Context.dataStore by preferencesDataStore(name = "sprout_profile")

class ProfileStore(private val context: Context) {

    val profile: Flow<Profile> = context.dataStore.data.map { p ->
        Profile(
            name = p[Keys.NAME].orEmpty(),
            district = p[Keys.DISTRICT].orEmpty(),
            primaryCrop = p[Keys.CROP].orEmpty(),
            landSizeAcres = p[Keys.LAND] ?: 0f,
            sowingDateMillis = p[Keys.SOWING] ?: 0L,
            lang = Lang.fromCode(p[Keys.LANG]),
            textScale = p[Keys.TEXT_SCALE] ?: 1f,
            conversationMode = p[Keys.CONVO] ?: true,
            apiKey = p[Keys.API_KEY].orEmpty(),
            onboarded = p[Keys.ONBOARDED] == "true",
        )
    }

    suspend fun save(profile: Profile) {
        context.dataStore.edit { p ->
            p[Keys.NAME] = profile.name
            p[Keys.DISTRICT] = profile.district
            p[Keys.CROP] = profile.primaryCrop
            p[Keys.LAND] = profile.landSizeAcres
            p[Keys.SOWING] = profile.sowingDateMillis
            p[Keys.LANG] = profile.lang.code
            p[Keys.TEXT_SCALE] = profile.textScale
            p[Keys.CONVO] = profile.conversationMode
            p[Keys.API_KEY] = profile.apiKey
            p[Keys.ONBOARDED] = profile.onboarded.toString()
        }
    }

    suspend fun setLanguage(lang: Lang) {
        context.dataStore.edit { it[Keys.LANG] = lang.code }
    }

    suspend fun setTextScale(scale: Float) {
        context.dataStore.edit { it[Keys.TEXT_SCALE] = scale }
    }

    suspend fun setConversationMode(on: Boolean) {
        context.dataStore.edit { it[Keys.CONVO] = on }
    }

    suspend fun setApiKey(key: String) {
        context.dataStore.edit { it[Keys.API_KEY] = key.trim() }
    }

    suspend fun markOnboarded() {
        context.dataStore.edit { it[Keys.ONBOARDED] = "true" }
    }

    private object Keys {
        val NAME: Preferences.Key<String> = stringPreferencesKey("name")
        val DISTRICT = stringPreferencesKey("district")
        val CROP = stringPreferencesKey("crop")
        val LAND = floatPreferencesKey("land_acres")
        val SOWING = longPreferencesKey("sowing_millis")
        val LANG = stringPreferencesKey("lang")
        val TEXT_SCALE = floatPreferencesKey("text_scale")
        val CONVO = booleanPreferencesKey("conversation_mode")
        val API_KEY = stringPreferencesKey("api_key")
        val ONBOARDED = stringPreferencesKey("onboarded")
    }
}
