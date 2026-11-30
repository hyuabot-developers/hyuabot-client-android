package app.kobuggi.hyuabot.ui.contact

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.fragment.findNavController
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import app.kobuggi.hyuabot.util.AnalyticsContentType
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class ContactFragment @Inject constructor() : Fragment() {
    private val viewModel by viewModels<ContactViewModel>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                HyuabotTheme {
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    // 검색어를 칠 때마다 행 전체가 다시 구성되지 않도록 동작 묶음은 한 번만 만든다.
                    val actions = remember(viewModel) {
                        ContactActions(
                            onBack = { findNavController().popBackStack() },
                            onQuery = viewModel::setQuery,
                            onDepartment = viewModel::selectDepartment,
                            onReset = viewModel::resetFilters,
                            onSelect = { entry ->
                                AnalyticsManager.logSelect(AnalyticsItem.CONTACT_SELECT_ROW, type = AnalyticsContentType.LIST_ITEM, name = entry.name)
                            },
                            onDial = ::dial,
                            onCopy = ::copyPhone,
                            onShare = ::share,
                            onRetry = viewModel::refresh,
                        )
                    }
                    ContactScreen(state = state, actions = actions)
                }
            }
        }

    private fun dial(entry: ContactEntry) {
        startActivity(Intent(Intent.ACTION_DIAL, "tel:${ContactDirectory.dialNumber(entry.phone)}".toUri()))
    }

    private fun copyPhone(entry: ContactEntry) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(entry.name, entry.phone))
    }

    private fun share(entry: ContactEntry) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, getString(R.string.contact_share_format, entry.name, entry.phone))
        }
        startActivity(Intent.createChooser(intent, getString(R.string.contact_action_share)))
    }
}
