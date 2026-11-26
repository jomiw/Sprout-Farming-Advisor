package app.sprout.ui.screens

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
// Not covered by runtime.*: rememberSaveable lives in its own subpackage.
// It survives rotation and process death, which `remember` does not, so a
// half-typed question is not lost when the keyboard flips the screen.
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sprout.R
import app.sprout.advisor.AdvisorViewModel
import app.sprout.advisor.Phase
import app.sprout.ui.components.*

/**
 * The home screen, and deliberately the only one a farmer has to understand.
 *
 * Layout order is the usage order: pick your language, press the big button,
 * read or hear the answer. The photo and keyboard routes sit below the mic
 * because they are the secondary paths — someone who cannot read needs the
 * primary path to be the one their thumb lands on first.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AskScreen(vm: AdvisorViewModel) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val scroll = rememberScrollState()

    var typed by rememberSaveable { mutableStateOf("") }
    var showKeyboard by rememberSaveable { mutableStateOf(false) }

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) vm.startListening() }

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.openInputStream(it)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()?.let { bmp -> vm.attachImage(bmp.downscaled()) }
        }
    }

    val takePhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp -> bmp?.let { vm.attachImage(it.downscaled()) } }

    // New answer text keeps arriving while the model generates; follow it down
    // so the farmer is always looking at the newest sentence.
    LaunchedEffect(ui.answer) { scroll.animateScrollTo(scroll.maxValue) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            LanguageRow(current = ui.lang, onPick = vm::setLanguage)
            Spacer(Modifier.height(24.dp))

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                BigMicButton(
                    phase = ui.phase,
                    micLevel = ui.micLevel,
                    onStart = { micPermission.launch(Manifest.permission.RECORD_AUDIO) },
                    onStop = {
                        // During speech, a tap means "I want to say something":
                        // cut the voice off and open the microphone, the way a
                        // person stops talking when interrupted.
                        if (ui.phase == Phase.LISTENING) vm.stopListening() else vm.interruptAndListen()
                    },
                    labelIdle = stringResource(R.string.mic_idle),
                    labelListening = stringResource(R.string.mic_listening),
                    labelSpeaking = stringResource(R.string.mic_speaking),
                )
            }

            if (ui.question.isBlank() && ui.answer.isBlank() && ui.quickQuestions.isNotEmpty()) {
                Spacer(Modifier.height(26.dp))
                SectionLabel(stringResource(R.string.try_asking))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ui.quickQuestions.forEach { q ->
                        SuggestionChip(
                            onClick = { vm.ask(q) },
                            label = { Text(q, style = MaterialTheme.typography.bodyMedium) },
                        )
                    }
                }
            }

            if (ui.heard.isNotBlank() && ui.phase == Phase.LISTENING) {
                Spacer(Modifier.height(20.dp))
                MutedBox(ui.heard)
            }

            ui.attachedImage?.let { bmp ->
                Spacer(Modifier.height(20.dp))
                SproutCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.attached_photo),
                            modifier = Modifier
                                .size(84.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            stringResource(R.string.photo_attached_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { vm.attachImage(null) }) {
                            Icon(Icons.Filled.Close, stringResource(R.string.remove_photo))
                        }
                    }
                }
            }

            if (ui.question.isNotBlank()) {
                Spacer(Modifier.height(20.dp))
                SectionLabel(stringResource(R.string.you_asked))
                MutedBox(ui.question)
            }

            if (ui.answer.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                SproutCard {
                    Text(ui.answer, style = MaterialTheme.typography.bodyLarge)

                    if (ui.sources.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        SectionLabel(stringResource(R.string.answer_source))
                        FlowRow {
                            ui.sources.forEach { chunk ->
                                SourceChip(chunk.title(ui.lang))
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row {
                        TextButton(onClick = vm::repeatLast) {
                            Icon(Icons.Filled.Replay, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.say_again))
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { context.shareText("${ui.question}\n\n${ui.answer}") }) {
                            Icon(Icons.Filled.Share, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.share))
                        }
                    }
                }
            }

            if (ui.ttsVoiceMissing) {
                Spacer(Modifier.height(16.dp))
                MutedBox(stringResource(R.string.tts_missing))
            }

            ui.error?.let { message ->
                Spacer(Modifier.height(16.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = vm::clearError) { Text(stringResource(R.string.dismiss)) }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { takePhoto.launch(null) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 60.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.PhotoCamera, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.photo))
                }
                OutlinedButton(
                    onClick = { pickImage.launch("image/*") },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 60.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(stringResource(R.string.gallery))
                }
            }

            Spacer(Modifier.height(12.dp))
            TextButton(
                onClick = { showKeyboard = !showKeyboard },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(if (showKeyboard) R.string.hide_typing else R.string.type_instead))
            }

            if (showKeyboard) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    label = { Text(stringResource(R.string.type_question)) },
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                vm.ask(typed)
                                typed = ""
                            },
                            enabled = typed.isNotBlank(),
                        ) {
                            Icon(Icons.Filled.Send, stringResource(R.string.send))
                        }
                    },
                )
            }

            Spacer(Modifier.height(40.dp))
        }
    }
}

/**
 * Multimodal models want a modest input. A 12MP camera bitmap is tens of
 * megabytes in memory and will push an already tight heap over the edge on a
 * phone that is simultaneously holding a 2.5GB model.
 */
private fun Bitmap.downscaled(maxEdge: Int = 768): Bitmap {
    val longest = maxOf(width, height)
    if (longest <= maxEdge) return this
    val ratio = maxEdge.toFloat() / longest
    return Bitmap.createScaledBitmap(this, (width * ratio).toInt(), (height * ratio).toInt(), true)
}
