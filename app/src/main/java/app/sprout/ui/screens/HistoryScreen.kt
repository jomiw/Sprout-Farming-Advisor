package app.sprout.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sprout.R
import app.sprout.advisor.AdvisorViewModel
import app.sprout.ui.components.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Everything that has been asked, kept on the phone.
 *
 * Worth having because advice is seasonal: the answer about nursery beds
 * matters again next season, and a farmer who got a useful answer in June
 * should not have to remember how they phrased it. Starred answers survive the
 * clear button.
 */
@Composable
fun HistoryScreen(vm: AdvisorViewModel) {
    val turns by vm.history.collectAsState()
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.tab_history),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f),
            )
            if (turns.any { !it.starred }) {
                TextButton(onClick = vm::clearHistory) { Text(stringResource(R.string.clear)) }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (turns.isEmpty()) {
            MutedBox(stringResource(R.string.history_empty))
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(turns, key = { it.id }) { turn ->
                SproutCard {
                    Text(turn.question, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        turn.answer,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        dateFormat.format(Date(turn.createdAt)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { vm.toggleStar(turn.id) }) {
                            Icon(
                                if (turn.starred) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = stringResource(R.string.save_answer),
                                tint = if (turn.starred) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { vm.speak(turn.answer) }) {
                            Icon(Icons.Filled.VolumeUp, stringResource(R.string.say_again))
                        }
                        IconButton(onClick = { context.shareText("${turn.question}\n\n${turn.answer}") }) {
                            Icon(Icons.Filled.Share, stringResource(R.string.share))
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { vm.deleteTurn(turn.id) }) {
                            Icon(
                                Icons.Filled.Delete,
                                stringResource(R.string.delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Sharing matters more here than it looks. One farmer in a village often has
 * the smartphone, and the way advice actually travels is a forwarded message.
 */
fun android.content.Context.shareText(text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    startActivity(Intent.createChooser(intent, null))
}
