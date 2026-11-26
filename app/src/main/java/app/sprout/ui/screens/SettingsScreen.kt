package app.sprout.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import android.provider.OpenableColumns
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sprout.R
import app.sprout.advisor.AdvisorViewModel
import app.sprout.core.AppContainer
import app.sprout.llm.ModelState
import app.sprout.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Model management, language, and reading comfort.
 *
 * The model section leads with importing a file rather than downloading one,
 * because that is the path that actually works: Gemma weights sit behind a
 * licence acceptance, so there is no URL an app can just fetch. Downloading the
 * .task once on a laptop and picking it here is both faster and legal.
 */
@Composable
fun SettingsScreen(vm: AdvisorViewModel, container: AppContainer) {
    val ui by vm.ui.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var state by remember { mutableStateOf<ModelState>(container.modelState()) }
    var importing by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }

    val pickModel = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        importError = null
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    // The original filename is the only clue to what the model
                    // can do (a 3n sees photos, a 1B does not), so it is kept.
                    val name = context.contentResolver.query(uri, null, null, null, null)?.use { cur ->
                        val i = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (cur.moveToFirst() && i >= 0) cur.getString(i) else null
                    } ?: "model.task"
                    context.contentResolver.openInputStream(uri)?.use { container.importModel(it, name) } ?: false
                }.getOrDefault(false)
            }
            importing = false
            state = container.modelState()
            vm.refreshModelState()
            if (!ok) importError = context.getString(R.string.import_failed)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(20.dp))

        SectionLabel(stringResource(R.string.answer_engine))
        SproutCard {
            val ready = state is ModelState.Ready
            Text(
                stringResource(if (ready) R.string.model_ready else R.string.model_not_installed),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(if (ready) R.string.model_ready_explain else R.string.model_missing_explain),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            (state as? ModelState.Ready)?.let {
                Spacer(Modifier.height(6.dp))
                val engine = container.generativeEngine as? app.sprout.llm.MediaPipeLlmEngine
                // Three different truths, each needing a different action:
                // the model can see; the model cannot see; the model could
                // see but this APK build lacks the image runtime.
                val capability = when {
                    engine?.supportsVision == true -> R.string.photos_supported
                    engine != null && !engine.imageRuntimePresent -> R.string.photos_runtime_missing
                    else -> R.string.photos_not_supported
                }
                Text(
                    container.models.originalName() + "\n" +
                        stringResource(R.string.model_size_mb, it.sizeBytes / (1024 * 1024)) + " · " +
                        stringResource(capability),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(14.dp))
            if (importing) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                BigButton(
                    text = stringResource(if (ready) R.string.replace_model else R.string.choose_model_file),
                    // Any MIME type: .task is not a registered type, so most
                    // file pickers hand it back as application/octet-stream.
                    onClick = { pickModel.launch(arrayOf("*/*")) },
                    tonal = ready,
                )
            }
            importError?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.model_where),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.model_photo_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel(stringResource(R.string.conversation_mode))
        SproutCard {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.conversation_mode_explain),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Switch(checked = ui.conversationMode, onCheckedChange = vm::setConversationMode)
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel(stringResource(R.string.api_key_title))
        SproutCard {
            Text(
                stringResource(R.string.api_key_explain),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            var keyDraft by remember(ui.profile.apiKey) { mutableStateOf(ui.profile.apiKey) }
            var keySaved by remember { mutableStateOf(false) }
            OutlinedTextField(
                value = keyDraft,
                onValueChange = { keyDraft = it.trim(); keySaved = false },
                label = { Text(stringResource(R.string.api_key_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            BigButton(
                text = stringResource(if (keySaved) R.string.saved else R.string.save),
                onClick = { vm.setApiKey(keyDraft); keySaved = true },
                tonal = true,
            )
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel(stringResource(R.string.language))
        LanguageRow(current = ui.lang, onPick = vm::setLanguage)

        Spacer(Modifier.height(24.dp))
        SectionLabel(stringResource(R.string.text_size))
        SproutCard {
            Text(
                stringResource(R.string.text_size_sample),
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(8.dp))
            Slider(
                value = ui.textScale,
                onValueChange = { vm.setTextScale((it * 20).toInt() / 20f) },
                valueRange = 0.9f..1.5f,
                steps = 11,
            )
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel(stringResource(R.string.where_answers_come_from))
        SproutCard {
            Text(
                stringResource(R.string.corpus_count, container.knowledgeBase.chunks.size),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.content_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(40.dp))
    }
}
