package app.sprout.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sprout.advisor.Phase
import app.sprout.core.Lang

/**
 * The single most important control in the app.
 *
 * It is 140dp — more than three times the 48dp minimum — because it has to be
 * findable without reading a label, hittable with a calloused thumb, and
 * obvious to someone who has never used an assistant before. Everything else on
 * the home screen is arranged around leaving room for it.
 */
@Composable
fun BigMicButton(
    phase: Phase,
    micLevel: Float,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    labelListening: String,
    labelIdle: String,
    labelSpeaking: String,
) {
    val listening = phase == Phase.LISTENING
    val speaking = phase == Phase.SPEAKING
    val busy = phase == Phase.THINKING

    // Breathing ring while listening. This is the only animation in the app
    // that runs continuously, and it earns it: it is the feedback that tells a
    // first-time user the phone is actually hearing them.
    val pulse = rememberInfiniteTransition(label = "mic")
    val breathe by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "breathe",
    )

    // Rides the actual microphone level so the ring responds to the voice.
    val level = (micLevel.coerceIn(0f, 10f) / 10f)
    val scale = when {
        listening -> breathe + level * 0.10f
        else -> 1f
    }

    val container = when {
        listening -> MaterialTheme.colorScheme.error
        speaking -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    val description = when {
        listening -> labelListening
        speaking -> labelSpeaking
        else -> labelIdle
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = { if (listening || speaking) onStop() else onStart() },
            modifier = Modifier
                .size(140.dp)
                .scale(scale)
                .semantics { contentDescription = description },
            shape = CircleShape,
            color = container,
            enabled = !busy,
            shadowElevation = 6.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    busy -> CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 4.dp,
                        modifier = Modifier.size(52.dp),
                    )
                    speaking -> Icon(
                        Icons.Filled.VolumeUp, null,
                        tint = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.size(64.dp),
                    )
                    listening -> Icon(
                        Icons.Filled.Stop, null,
                        tint = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.size(60.dp),
                    )
                    else -> Icon(
                        Icons.Filled.Mic, null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(64.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            description,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Language picker showing each language in its own script.
 *
 * "Tamil" is useless to someone who cannot read English. "தமிழ்" is
 * self-identifying, which is the whole point.
 */
@Composable
fun LanguageRow(
    current: Lang,
    onPick: (Lang) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Lang.entries.forEach { lang ->
            val selected = lang == current
            Surface(
                onClick = { onPick(lang) },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    // 56dp tall: comfortably past the 48dp floor, because this
                    // is the first thing a new user taps.
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = lang.endonym },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        lang.endonym,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
fun SproutCard(
    modifier: Modifier = Modifier,
    tone: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = tone ?: MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(18.dp), content = content)
    }
}

/**
 * Shows which document an answer came from. Not decoration — it is the thing
 * that lets a farmer, or an extension officer standing next to them, check
 * whether the app is repeating a source or inventing something.
 */
@Composable
fun SourceChip(title: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.padding(end = 6.dp, top = 6.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(bottom = 8.dp),
    )
}

@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tonal: Boolean = false,
) {
    val colors = if (tonal) {
        ButtonDefaults.filledTonalButtonColors()
    } else {
        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun MutedBox(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(16.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
