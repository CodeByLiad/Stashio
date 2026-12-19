// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.aevonex.stashio.reminders.Reminders
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

/** The date picker works in UTC days, so today's local date has to be turned into that day's UTC midnight. */
private fun todayAsUtcMidnight(): Long {
    val l = Calendar.getInstance()
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

/**
 * Sets or removes a reminder. The notification it later shows says only that a reminder is due, never what
 * the note contains, so a locked phone's screen reveals nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDialog(noteId: suspend () -> String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val reminders = remember { Reminders(ctx) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var id by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) { id = noteId() }
    val current = id?.let { reminders.get(it) }
    var step by remember { mutableStateOf(0) } // 0 overview, 1 date, 2 time
    var dateUtc by remember { mutableStateOf(0L) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    when (step) {
        1 -> {
            val st = rememberDatePickerState(initialSelectedDateMillis = todayAsUtcMidnight())
            DatePickerDialog(
                onDismissRequest = { step = 0 },
                confirmButton = { TextButton(enabled = st.selectedDateMillis != null, onClick = { dateUtc = st.selectedDateMillis ?: 0L; step = 2 }) { Text("Next") } },
                dismissButton = { TextButton(onClick = { step = 0 }) { Text("Cancel") } },
            ) { DatePicker(state = st) }
        }
        2 -> {
            val soon = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
            val st = rememberTimePickerState(soon.get(Calendar.HOUR_OF_DAY), 0, is24Hour = android.text.format.DateFormat.is24HourFormat(ctx))
            AlertDialog(
                onDismissRequest = { step = 0 },
                title = { Text("What time?") },
                text = { TimePicker(state = st) },
                confirmButton = {
                    TextButton(onClick = {
                        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = dateUtc }
                        val at = Calendar.getInstance().apply {
                            clear()
                            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), st.hour, st.minute, 0)
                        }.timeInMillis
                        id?.let { reminders.set(it, at) }
                        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        step = 0
                    }) { Text("Set reminder") }
                },
                dismissButton = { TextButton(onClick = { step = 0 }) { Text("Cancel") } },
            )
        }
        else -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Reminder") },
            text = {
                Column {
                    Text(
                        if (current == null) "Get a notification at a time you choose."
                        else if (current < System.currentTimeMillis()) "The reminder was due ${fmt.format(Date(current))}."
                        else "You will be reminded on ${fmt.format(Date(current))}.",
                    )
                    Text(
                        "The notification only says a reminder is due. It never shows the title or the text, so your lock screen reveals nothing. The reminder stays on this phone and is not part of a backup.",
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            },
            confirmButton = { TextButton(enabled = id != null, onClick = { step = 1 }) { Text(if (current == null) "Choose a time" else "Change") } },
            dismissButton = {
                Column {
                    if (current != null) TextButton(onClick = { id?.let { reminders.clear(it) }; onDismiss() }) { Text("Remove reminder") }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            },
        )
    }
}
