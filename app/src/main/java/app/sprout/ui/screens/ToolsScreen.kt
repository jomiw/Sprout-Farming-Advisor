package app.sprout.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.sprout.R
import app.sprout.advisor.AdvisorViewModel
import app.sprout.ui.components.*
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Arithmetic farmers actually do, done without a signal.
 *
 * These are not filler. Seed rate and fertiliser splits get worked out on the
 * back of a fertiliser bag with a borrowed pen, and area units are a genuine
 * trap: land is bought in acres, recommendations are published per hectare, and
 * in much of Tamil Nadu and Andhra it is still spoken of in cents and guntas.
 * Getting that conversion wrong is a real and common way to over-apply.
 */
@Composable
fun ToolsScreen(vm: AdvisorViewModel) {
    val ui by vm.ui.collectAsState()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text(stringResource(R.string.tab_tools), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(20.dp))

        AreaConverter()
        Spacer(Modifier.height(16.dp))
        SeedRateCalculator()
        Spacer(Modifier.height(16.dp))
        PerAreaCalculator()
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun AreaConverter() {
    var acres by rememberSaveableString()
    val a = acres.toDoubleOrNull() ?: 0.0

    SproutCard {
        SectionLabel(stringResource(R.string.tool_area))
        NumberField(acres, { acres = it }, stringResource(R.string.land_acres))
        if (a > 0) {
            Spacer(Modifier.height(10.dp))
            // 1 acre = 0.404686 ha = 100 cents = 40 guntas = 4046.86 m2
            ResultRow(stringResource(R.string.unit_hectares), fmt(a * 0.404686, 3))
            ResultRow(stringResource(R.string.unit_cents), fmt(a * 100, 0))
            ResultRow(stringResource(R.string.unit_guntas), fmt(a * 40, 1))
            ResultRow(stringResource(R.string.unit_sqm), fmt(a * 4046.86, 0))
        }
    }
}

@Composable
private fun SeedRateCalculator() {
    var rate by rememberSaveableString()
    var area by rememberSaveableString()
    val r = rate.toDoubleOrNull() ?: 0.0
    val ar = area.toDoubleOrNull() ?: 0.0

    SproutCard {
        SectionLabel(stringResource(R.string.tool_seed))
        NumberField(rate, { rate = it }, stringResource(R.string.seed_rate_per_acre))
        Spacer(Modifier.height(8.dp))
        NumberField(area, { area = it }, stringResource(R.string.land_acres))
        if (r > 0 && ar > 0) {
            Spacer(Modifier.height(10.dp))
            ResultRow(stringResource(R.string.total_seed), "${fmt(r * ar, 2)} kg")
            // Quintals, because that is the unit the shop sells and weighs in.
            ResultRow(stringResource(R.string.in_quintals), fmt(r * ar / 100.0, 2))
        }
    }
}

@Composable
private fun PerAreaCalculator() {
    var perAcre by rememberSaveableString()
    var area by rememberSaveableString()
    var bagSize by rememberSaveableString()
    val p = perAcre.toDoubleOrNull() ?: 0.0
    val ar = area.toDoubleOrNull() ?: 0.0
    val bag = bagSize.toDoubleOrNull() ?: 0.0

    SproutCard {
        SectionLabel(stringResource(R.string.tool_input))
        Text(
            stringResource(R.string.tool_input_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        NumberField(perAcre, { perAcre = it }, stringResource(R.string.amount_per_acre))
        Spacer(Modifier.height(8.dp))
        NumberField(area, { area = it }, stringResource(R.string.land_acres))
        Spacer(Modifier.height(8.dp))
        NumberField(bagSize, { bagSize = it }, stringResource(R.string.bag_size_kg))
        if (p > 0 && ar > 0) {
            Spacer(Modifier.height(10.dp))
            val total = p * ar
            ResultRow(stringResource(R.string.total_needed), "${fmt(total, 2)} kg")
            if (bag > 0) {
                ResultRow(stringResource(R.string.bags_needed), fmt(total / bag, 2))
                // Rounding up, because a part bag is still a bag at the shop.
                ResultRow(stringResource(R.string.bags_to_buy), kotlin.math.ceil(total / bag).roundToInt().toString())
            }
        }
    }
}

/* ---------- small shared pieces ---------- */

@Composable
private fun rememberSaveableString(): MutableState<String> =
    androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { ch -> ch.isDigit() || ch == '.' }.take(10)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ResultRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

private fun fmt(v: Double, decimals: Int): String =
    String.format(Locale.US, "%,.${decimals}f", v)
