package app.kobuggi.hyuabot.ui.setting

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class LicensesFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { HyuabotTheme { LicensesContent(onExit = { findNavController().popBackStack() }) } }
        }
}

/** 목록 → 상세는 같은 호스트 안에서 바꾼다. 상세에서 뒤로 가면 목록(검색어 유지)으로 돌아온다. */
@Composable
private fun LicensesContent(onExit: () -> Unit) {
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val selected = LicenseCatalog.libraries.firstOrNull { it.name == selectedName }
    BackHandler(enabled = selected != null) { selectedName = null }
    if (selected == null) {
        LicensesScreen(LicenseCatalog.libraries, query, { query = it }, listState, onExit) { selectedName = it.name }
    } else {
        LicenseDetailScreen(selected) { selectedName = null }
    }
}
