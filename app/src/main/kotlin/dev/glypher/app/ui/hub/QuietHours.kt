package dev.glypher.app.ui.hub

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.data.ClockFormat
import dev.glypher.data.GlypherSettings

/** A switch for turning the matrix down at night, and when and how far. */
@Composable
internal fun QuietHoursRows(s: GlypherSettings, update: ((GlypherSettings) -> GlypherSettings) -> Unit) {
    val context = LocalContext.current
    val hour24 = when (s.clockFormat) {
        ClockFormat.H12 -> false
        ClockFormat.H24 -> true
        ClockFormat.SYSTEM -> DateFormat.is24HourFormat(context)
    }
    /** Which end of the night is being set: true = the start. */
    var setting by remember { mutableStateOf<Boolean?>(null) }
    fun time(minute: Int): String = if (hour24) "%02d:%02d".format(minute / 60, minute % 60)
    else "%d:%02d %s".format((minute / 60 % 12).let { if (it == 0) 12 else it }, minute % 60, if (minute < 12 * 60) "am" else "pm")

    val levels = listOf(0.2f to "Dim", 0.08f to "Very dim", 0f to "Dark")
    val level = levels.minBy { kotlin.math.abs(it.first - s.quietLevel) }
    Group(
        buildList<@Composable (Shape) -> Unit> {
            add { shape -> ToggleRow(shape, "Quiet hours", if (s.quiet) "${time(s.quietFrom)} to ${time(s.quietTo)}" else "Turn the matrix down at night", s.quiet) { on -> update { it.copy(quiet = on) } } }
            if (s.quiet) {
                add { shape -> NavRow(shape, "Starts", trailing = time(s.quietFrom)) { setting = true } }
                add { shape -> NavRow(shape, "Ends", trailing = time(s.quietTo)) { setting = false } }
                add { shape ->
                    NavRow(shape, "Meanwhile", "Calls and alarms still show", trailing = level.second) {
                        update { it.copy(quietLevel = levels[(levels.indexOf(level) + 1) % levels.size].first) }
                    }
                }
            }
        },
    )
    setting?.let { start ->
        TimeDialog(if (start) "Quiet from" else "Quiet until", if (start) s.quietFrom else s.quietTo, hour24, { setting = null }) { minute ->
            update { if (start) it.copy(quietFrom = minute) else it.copy(quietTo = minute) }
            setting = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, minute: Int, hour24: Boolean, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(minute / 60, minute % 60, hour24)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier) {
                TimePicker(
                    state,
                    colors = TimePickerDefaults.colors(clockDialColor = GlypherColors.Outline, selectorColor = GlypherColors.White, containerColor = GlypherColors.Card),
                )
            }
        },
        confirmButton = { Pill("Set", primary = true) { onPick(state.hour * 60 + state.minute) } },
        dismissButton = { Pill("Cancel", onClick = onClose) },
    )
}
