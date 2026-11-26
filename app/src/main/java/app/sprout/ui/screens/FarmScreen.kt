package app.sprout.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import app.sprout.R
import app.sprout.advisor.AdvisorViewModel
import app.sprout.calendar.CropCalendar
import app.sprout.calendar.ReminderWorker
import app.sprout.data.Profile
import app.sprout.ui.components.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * The farmer's plot, and what the calendar says about it today.
 *
 * Profile and calendar live on one screen rather than two because they are the
 * same idea: the app knows what you planted and when, so it can tell you what
 * stage you are in without being asked. Splitting them would mean filling in a
 * form on one screen to see a result on another.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FarmScreen(vm: AdvisorViewModel, store: app.sprout.data.ProfileStore) {
    val ui by vm.ui.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var name by remember(ui.profile) { mutableStateOf(ui.profile.name) }
    var district by remember(ui.profile) { mutableStateOf(ui.profile.district) }
    var crop by remember(ui.profile) { mutableStateOf(ui.profile.primaryCrop) }
    var acres by remember(ui.profile) { mutableStateOf(ui.profile.landSizeAcres.takeIf { it > 0 }?.toString().orEmpty()) }
    var sowing by remember(ui.profile) { mutableStateOf(ui.profile.sowingDateMillis) }
    var saved by remember { mutableStateOf(false) }

    val stage = remember(ui.profile) { CropCalendar.currentStage(ui.profile) }
    val dateFormat = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text(
            stringResource(R.string.my_farm),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(20.dp))

        // Today's stage sits above the form, because it is the answer and the
        // form is only the question.
        if (stage != null) {
            SproutCard(tone = MaterialTheme.colorScheme.primaryContainer) {
                SectionLabel(stringResource(R.string.right_now))
                Text(stage.label(ui.lang), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(stage.action(ui.lang), style = MaterialTheme.typography.bodyLarge)
                ui.profile.daysSinceSowing()?.let { days ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.days_since_sowing, days),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        } else {
            MutedBox(stringResource(R.string.set_sowing_date_hint))
            Spacer(Modifier.height(20.dp))
        }

        SectionLabel(stringResource(R.string.about_your_land))

        OutlinedTextField(
            value = name, onValueChange = { name = it; saved = false },
            label = { Text(stringResource(R.string.your_name)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = district, onValueChange = { district = it; saved = false },
            label = { Text(stringResource(R.string.district)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = crop, onValueChange = { crop = it; saved = false },
            label = { Text(stringResource(R.string.main_crop)) },
            supportingText = { Text(stringResource(R.string.crop_examples)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = acres, onValueChange = { acres = it.filter { ch -> ch.isDigit() || ch == '.' }; saved = false },
            label = { Text(stringResource(R.string.land_acres)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(16.dp))
        SectionLabel(stringResource(R.string.sowing_date))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(
                if (sowing > 0) dateFormat.format(sowing) else stringResource(R.string.not_set),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            // A full date picker is overkill here; sowing is remembered in
            // weeks-ago terms far more reliably than as a calendar date.
            TextButton(onClick = { sowing = weeksAgo(0); saved = false }) { Text(stringResource(R.string.today)) }
            TextButton(onClick = { sowing = weeksAgo(4); saved = false }) { Text(stringResource(R.string.weeks_4)) }
            TextButton(onClick = { sowing = weeksAgo(8); saved = false }) { Text(stringResource(R.string.weeks_8)) }
        }

        Spacer(Modifier.height(20.dp))
        BigButton(
            text = stringResource(if (saved) R.string.saved else R.string.save),
            onClick = {
                scope.launch {
                    store.save(
                        Profile(
                            name = name.trim(),
                            district = district.trim(),
                            primaryCrop = crop.trim(),
                            landSizeAcres = acres.toFloatOrNull() ?: 0f,
                            sowingDateMillis = sowing,
                            lang = ui.lang,
                            onboarded = true,
                        )
                    )
                    ReminderWorker.schedule(context)
                    saved = true
                }
            },
        )

        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.reminders_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (crop.isNotBlank()) {
            Spacer(Modifier.height(28.dp))
            SectionLabel(stringResource(R.string.whole_season))
            CropCalendar.allStages(crop).forEach { s ->
                val active = s == stage
                SproutCard(
                    tone = if (active) MaterialTheme.colorScheme.primaryContainer else null,
                    modifier = Modifier.padding(bottom = 10.dp),
                ) {
                    Text(
                        "${s.fromDay}–${s.toDay} ${stringResource(R.string.days)} · ${s.label(ui.lang)}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(s.action(ui.lang), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Spacer(Modifier.height(40.dp))
    }
}

private fun weeksAgo(weeks: Int): Long = Calendar.getInstance().apply {
    add(Calendar.WEEK_OF_YEAR, -weeks)
}.timeInMillis
