package com.sedsoftware.tackle.compose.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.crash_report_choice
import tackle.shared.compose.generated.resources.crash_report_data
import tackle.shared.compose.generated.resources.crash_report_delete
import tackle.shared.compose.generated.resources.crash_report_purpose
import tackle.shared.compose.generated.resources.crash_report_send
import tackle.shared.compose.generated.resources.crash_report_title

@Composable
fun CrashReportDialog(onDelete: () -> Unit, onSend: () -> Unit) {
    Dialog(
        onDismissRequest = onDelete,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CrashReportPrompt(onDelete, onSend)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CrashReportPrompt(onDelete: () -> Unit, onSend: () -> Unit) = MulberryTheme {
    val focus = remember { FocusRequester() }
    Surface(Modifier.widthIn(max = 432.dp).padding(16.dp).featureBack(onDelete), shape = TackleShapes.media) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(Res.string.crash_report_title), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(Res.string.crash_report_purpose), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(Res.string.crash_report_data), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(Res.string.crash_report_choice), style = MaterialTheme.typography.bodyMedium)
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                MulberryButton(
                    stringResource(Res.string.crash_report_delete), onDelete,
                    Modifier.focusRequester(focus).testTag("crash.delete"), priority = ButtonPriority.Text,
                )
                MulberryButton(
                    stringResource(Res.string.crash_report_send), onSend,
                    Modifier.testTag("crash.send"), priority = ButtonPriority.Text,
                )
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
