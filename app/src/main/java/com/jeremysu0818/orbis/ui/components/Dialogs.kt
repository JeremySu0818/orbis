package com.jeremysu0818.orbis.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jeremysu0818.orbis.R

private const val MILLIS_PER_DAY = 86_400_000L

/** Epoch day <-> UTC millis (DatePicker uses midnight-UTC millis). */
fun epochDayToUtcMillis(epochDay: Long): Long = epochDay * MILLIS_PER_DAY

fun utcMillisToEpochDay(millis: Long): Long = Math.floorDiv(millis, MILLIS_PER_DAY)

/**
 * Standard confirm/cancel dialog used across the app. [content] is the last
 * parameter so call sites can use trailing-lambda syntax.
 */
@Composable
fun AppAlertDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String? = null,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { content() },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = if (dismissLabel != null) {
            { TextButton(onClick = onDismiss) { Text(dismissLabel) } }
        } else {
            null
        },
        modifier = modifier,
    )
}

/** Read-only field that opens a picker on click. */
@Composable
fun DateFieldRow(
    label: String,
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value.orEmpty(),
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        modifier = modifier
            .clickable(onClick = onClick)
            .fillMaxWidth(),
    )
}

/**
 * Material 3 Expressive date picker dialog bound to epoch days.
 * [onPicked] receives the selected epoch day.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpochDayPickerDialog(
    initialEpochDay: Long?,
    onDismiss: () -> Unit,
    onPicked: (Long) -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialEpochDay?.let { epochDayToUtcMillis(it) },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        onPicked(utcMillisToEpochDay(millis))
                    } else {
                        onDismiss()
                    }
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    ) {
        Column {
            Spacer(Modifier.size(4.dp))
            DatePicker(
                state = state,
                modifier = Modifier.heightIn(max = 480.dp),
            )
        }
    }
}