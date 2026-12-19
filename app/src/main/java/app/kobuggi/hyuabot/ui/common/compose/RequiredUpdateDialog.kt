package app.kobuggi.hyuabot.ui.common.compose

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import app.kobuggi.hyuabot.R

/**
 * Shown when the backend reports this version below the minimum supported version. It cannot be
 * dismissed; the only action opens the store. The decision is made per launch and never stored.
 */
@Composable
fun RequiredUpdateDialog(onUpdate: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.app_update_required_title)) },
        text = { Text(stringResource(R.string.app_update_required_message)) },
        confirmButton = { TextButton(onClick = onUpdate) { Text(stringResource(R.string.app_update_required_action)) } },
    )
}
