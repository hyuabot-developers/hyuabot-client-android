package app.kobuggi.hyuabot.ui.setting

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** 목록 → 상세는 같은 호스트 안에서 바꾼다. 상세에서 뒤로 가면 목록(검색어 유지)으로 돌아온다. */
@Composable
fun LicensesDestination(onBack: () -> Unit) {
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val selected = LicenseCatalog.libraries.firstOrNull { it.name == selectedName }
    BackHandler(enabled = selected != null) { selectedName = null }
    if (selected == null) {
        LicensesScreen(LicenseCatalog.libraries, query, { query = it }, listState, onBack) { selectedName = it.name }
    } else {
        LicenseDetailScreen(selected) { selectedName = null }
    }
}
