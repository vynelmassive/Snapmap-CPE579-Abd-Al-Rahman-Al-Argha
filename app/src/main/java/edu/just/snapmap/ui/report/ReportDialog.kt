package edu.just.snapmap.ui.report

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import edu.just.snapmap.R
import edu.just.snapmap.core.designsystem.component.SnapmapTextField
import edu.just.snapmap.core.designsystem.theme.Spacing

private val Reasons = listOf(
    R.string.report_reason_inappropriate,
    R.string.report_reason_spam,
    R.string.report_reason_wrong,
    R.string.report_reason_other,
)

@Composable
fun ReportDialog(
    @StringRes title: Int,
    isSending: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (reason: String) -> Unit,
) {
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var details by rememberSaveable { mutableStateOf("") }
    val isOther = selected == Reasons.lastIndex
    val labels = Reasons.map { stringResource(it) }
    val canSend = !isSending && selected >= 0 && (!isOther || details.trim().length >= 3)

    AlertDialog(
        onDismissRequest = { if (!isSending) onDismiss() },
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(stringResource(R.string.report_body), style = MaterialTheme.typography.bodyMedium)
                labels.forEachIndexed { index, label ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = selected == index, onClick = { selected = index }, role = Role.RadioButton),
                    ) {
                        RadioButton(selected = selected == index, onClick = null)
                        Text(label, modifier = Modifier.padding(start = Spacing.sm))
                    }
                }
                if (isOther || selected >= 0) {
                    SnapmapTextField(
                        value = details,
                        onValueChange = { details = it },
                        label = stringResource(if (isOther) R.string.report_details_required else R.string.report_details_optional),
                        singleLine = false,
                        maxLength = 400,
                        enabled = !isSending,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSend,
                onClick = {
                    val reason = listOf(labels[selected], details.trim()).filter { it.isNotEmpty() }.distinct().joinToString(": ")
                    onSubmit(reason.take(500))
                },
            ) { Text(stringResource(R.string.report_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isSending) { Text(stringResource(R.string.action_cancel)) } },
    )
}
