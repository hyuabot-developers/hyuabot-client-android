package app.kobuggi.hyuabot.ui.contact

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.util.AnalyticsContentType
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager

@Composable
fun ContactDestination(
    onBack: () -> Unit,
    viewModel: ContactViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val latestOnBack by rememberUpdatedState(onBack)
    // 검색어를 칠 때마다 행 전체가 다시 구성되지 않도록 동작 묶음은 한 번만 만든다.
    val actions = remember(viewModel, context) {
        ContactActions(
            onBack = { latestOnBack() },
            onQuery = viewModel::setQuery,
            onDepartment = viewModel::selectDepartment,
            onReset = viewModel::resetFilters,
            onSelect = { entry ->
                AnalyticsManager.logSelect(AnalyticsItem.CONTACT_SELECT_ROW, type = AnalyticsContentType.LIST_ITEM, name = entry.name)
            },
            onDial = { entry -> dial(context, entry) },
            onCopy = { entry -> copyPhone(context, entry) },
            onShare = { entry -> share(context, entry) },
            onRetry = viewModel::refresh,
        )
    }
    ContactScreen(state = state, actions = actions)
}

private fun dial(context: Context, entry: ContactEntry) {
    context.startActivity(Intent(Intent.ACTION_DIAL, "tel:${ContactDirectory.dialNumber(entry.phone)}".toUri()))
}

private fun copyPhone(context: Context, entry: ContactEntry) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(entry.name, entry.phone))
}

private fun share(context: Context, entry: ContactEntry) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.contact_share_format, entry.name, entry.phone))
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.contact_action_share)))
}
