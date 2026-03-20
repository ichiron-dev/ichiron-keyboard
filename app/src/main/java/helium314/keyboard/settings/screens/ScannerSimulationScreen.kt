// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.PREF_SCANNER_RULES
import helium314.keyboard.latin.settings.ScannerOutputRule
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SearchSettingsScreen
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

@Composable
fun ScannerSimulationScreen(
    onClickBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = context.prefs()

    val initialRulesJson = prefs.getString(PREF_SCANNER_RULES, null)
    val initialRules = remember(initialRulesJson) {
        val fromPrefs = initialRulesJson?.let {
            runCatching { Json.decodeFromString<List<ScannerOutputRule>>(it) }.getOrNull()
        }
        if (fromPrefs.isNullOrEmpty()) {
            runCatching { Json.decodeFromString<List<ScannerOutputRule>>(Defaults.PREF_SCANNER_RULES_DEFAULT) }.getOrDefault(emptyList())
        } else {
            fromPrefs
        }
    }

    var rules by remember { mutableStateOf(initialRules) }

    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.scanner_rules),
        settings = emptyList()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            itemsIndexed(rules) { index, rule ->
                val hasEnter = rule.format.contains("\${ENTER}")

                SimulationRuleItem(
                    rule = rule,
                    hasEnter = hasEnter,
                    onToggleEnter = { isOn ->
                        val newFormat = if (isOn) {
                            if (!rule.format.contains("\${ENTER}")) rule.format + "\${ENTER}" else rule.format
                        } else {
                            rule.format.replace("\${ENTER}", "")
                        }

                        val updatedRules = rules.toMutableList().apply {
                            this[index] = rule.copy(format = newFormat)
                        }
                        rules = updatedRules
                        prefs.edit().putString(PREF_SCANNER_RULES, Json.encodeToString(updatedRules)).apply()
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
            }
        }
    }
}

@Composable
private fun SimulationRuleItem(
    rule: ScannerOutputRule,
    hasEnter: Boolean,
    onToggleEnter: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.rule_for_app, rule.name, rule.packageName),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(text = rule.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text(
                text = if (hasEnter) "Output: \${INPUT}\${ENTER}" else "Output: \${INPUT}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Switch ตามสไตล์ Ichiron
        Switch(
            checked = hasEnter,
            onCheckedChange = onToggleEnter
        )
    }
}
