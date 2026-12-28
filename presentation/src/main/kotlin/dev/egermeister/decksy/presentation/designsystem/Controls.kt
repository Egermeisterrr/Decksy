package dev.egermeister.decksy.presentation.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.Spacing

@Composable
internal fun BrandMark() {
    Image(painterResource(R.drawable.decksy_mark), stringResource(R.string.brand_name), Modifier.size(112.dp))
}

@Composable
internal fun ScreenColumn(
    paddingSize: Dp = Spacing.Screen,
    sectionGap: Dp = Spacing.Section,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(paddingSize)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(sectionGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
internal fun PrimaryButton(
    label: String,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    keepColorsWhenDisabled: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = ButtonDefaults.buttonColors(contentColor = contentColor)
    Button(
        onClick,
        Modifier.fillMaxWidth(),
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = if (keepColorsWhenDisabled) {
            colors.copy(disabledContainerColor = colors.containerColor, disabledContentColor = colors.contentColor)
        } else {
            colors
        },
    ) {
        Text(label, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
    }
}
