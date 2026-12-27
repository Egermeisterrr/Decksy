package dev.egermeister.decksy.presentation.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.settings.AppTheme
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn

@Composable
internal fun SettingsScreen(
    state: SettingsState,
    onIntent: (SettingsIntent) -> Unit,
    back: () -> Unit,
    version: String?,
) {
    val settings = state.settings ?: return
    var goals by rememberSaveable { mutableStateOf(false) }
    ScreenColumn {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            IconButton(back, Modifier.align(Alignment.CenterStart)) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
            }
            Text(
                stringResource(R.string.settings),
                Modifier.padding(horizontal = 48.dp),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
        }
        SettingsSection(stringResource(R.string.study)) {
            StudyRows(settings, state.goalFrozen, onIntent) { goals = true }
        }
        SettingsSection(stringResource(R.string.appearance)) {
            ThemeChoices(settings.theme) { onIntent(SettingsIntent.Theme(it)) }
        }
        SettingsSection(stringResource(R.string.about)) { About(version) }
    }
    if (goals) {
        AlertDialog(
            onDismissRequest = { goals = false },
            title = { Text(stringResource(R.string.set_daily_goal)) },
            text = {
                GoalChoices(settings.dailyGoal) {
                    onIntent(SettingsIntent.Goal(it))
                    goals = false
                }
            },
            confirmButton = { TextButton(onClick = { goals = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)),
        ) { content() }
    }
}

@Composable
private fun ThemeChoices(selected: AppTheme, select: (AppTheme) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingLabel(R.drawable.ic_theme, stringResource(R.string.theme))
        Row(
            Modifier
                .fillMaxWidth()
                .selectableGroup()
                .background(colors.surfaceVariant, RoundedCornerShape(14.dp))
                .padding(3.dp),
        ) {
            AppTheme.entries.forEach { theme ->
                val active = theme == selected
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (active) colors.primary else colors.surfaceVariant)
                        .selectable(active, role = Role.RadioButton, onClick = { select(theme) })
                        .heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        themeLabel(theme),
                        color = if (active) colors.onPrimary else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun About(version: String?) {
    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.decksy_mark), null, Modifier.size(56.dp))
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.brand_name), fontWeight = FontWeight.Bold)
                if (version != null) {
                    Text(
                        stringResource(R.string.app_version, version),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Text(
                stringResource(R.string.app_description),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun themeLabel(theme: AppTheme): String = stringResource(
    when (theme) {
        AppTheme.SYSTEM -> R.string.theme_system
        AppTheme.LIGHT -> R.string.theme_light
        AppTheme.DARK -> R.string.theme_dark
    },
)
