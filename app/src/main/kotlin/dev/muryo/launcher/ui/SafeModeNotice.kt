package dev.muryo.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R

@Composable
fun SafeModeNotice(onLeave: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().themedPanel().padding(16.dp)) {
        Text(
            stringResource(R.string.safe_mode), color = Color(LocalColors.current.text),
            style = MaterialTheme.typography.bodyLarge,
        )
        TextButton(onLeave) { Text(stringResource(R.string.safe_mode_leave)) }
        TextButton(onSettings) { Text(stringResource(R.string.safe_mode_settings)) }
    }
}
