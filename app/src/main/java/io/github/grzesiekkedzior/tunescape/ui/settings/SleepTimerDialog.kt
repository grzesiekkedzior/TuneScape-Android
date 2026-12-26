package io.github.grzesiekkedzior.tunescape.ui.settings

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.playback.SleepDeadline
import io.github.grzesiekkedzior.tunescape.playback.sleepMinutes
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType
import kotlinx.coroutines.delay

@Composable
internal fun remainingTime(deadline: SleepDeadline?): String {
    if (deadline == null) return stringResource(R.string.sleep_off)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var seconds by remember(deadline) { mutableLongStateOf(deadline.remainingSeconds(SystemClock.elapsedRealtime())) }
    LaunchedEffect(deadline, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                val now = SystemClock.elapsedRealtime()
                seconds = deadline.remainingSeconds(now)
                if (seconds > 0) delay((deadline.elapsedMillis - now - 1) % 1000 + 1)
            } while (seconds > 0)
        }
    }
    return stringResource(R.string.sleep_remaining, seconds / 60, seconds % 60)
}

@Composable
internal fun SleepIndicator(deadline: SleepDeadline, open: () -> Unit) {
    Text(
        stringResource(R.string.sleep_indicator, remainingTime(deadline)),
        Modifier.testTag("sleep-indicator").heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = open).padding(vertical = 10.dp),
        style = UiType.technical, color = UiColors.text,
    )
}

@Composable
internal fun SleepTimerDialog(deadline: SleepDeadline?, close: () -> Unit, apply: (Int?) -> Unit) {
    var selected by rememberSaveable { mutableIntStateOf(30) }
    AlertDialog(
        onDismissRequest = close,
        containerColor = UiColors.background,
        title = { Text(stringResource(R.string.sleep_timer), color = UiColors.text, style = UiType.body) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                Text(remainingTime(deadline), style = UiType.technical, color = UiColors.secondary)
                for (minutes in sleepMinutes) {
                    val checked = selected == minutes
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(checked, role = Role.RadioButton) { selected = minutes },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(checked, null, colors = RadioButtonDefaults.colors(
                            selectedColor = UiColors.selectedControlIndicator, unselectedColor = UiColors.secondary,
                        ))
                        Text(stringResource(R.string.sleep_duration, minutes), color = UiColors.text, style = UiType.body)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { apply(selected); close() }) {
                Text(stringResource(if (deadline == null) R.string.sleep_start else R.string.sleep_replace),
                    color = UiColors.text)
            }
        },
        dismissButton = {
            if (deadline != null) {
                TextButton(onClick = { apply(null); close() }) {
                    Text(stringResource(R.string.sleep_cancel), color = UiColors.text)
                }
            }
            TextButton(onClick = close) { Text(stringResource(R.string.sleep_dismiss), color = UiColors.text) }
        },
    )
}
