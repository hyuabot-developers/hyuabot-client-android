package app.kobuggi.hyuabot.ui.inquiry

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.InquiryPush
import app.kobuggi.hyuabot.ui.navigation.MapRoute
import app.kobuggi.hyuabot.ui.navigation.ShuttleTimetableRoute
import kotlinx.coroutines.flow.first

private const val PERMISSION_PREFERENCES_NAME = "inquiry_push"
private const val PERMISSION_ASKED_KEY = "notification_permission_asked"

/** 문의하기: Compose [InquiryScreen]에 알림 권한 안내, SSE · 폴링 수명, 알림 정리를 더한다. 딥 링크 `hyuabot://inquiry`는 NavHost가 맡는다. */
@Composable
fun InquiryDestination(
    onBack: () -> Unit,
    onOpenMap: (MapRoute) -> Unit,
    onOpenTimetable: (ShuttleTimetableRoute) -> Unit,
    entryScreen: String = "campus",
    entryScreenName: String = "캠퍼스",
    fixture: String = "",
    viewModel: InquiryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showPermissionDialog by remember { mutableStateOf(false) }
    val requestNotificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(viewModel) {
        viewModel.start(
            entryScreen = entryScreen,
            entryScreenName = entryScreenName,
            fixtureQuery = fixture.takeIf { BuildConfig.DEBUG && it.isNotEmpty() },
            isDebug = BuildConfig.DEBUG,
        )
    }

    // 화면이 보이는 동안만 SSE · 30초 폴링을 켠다. 화면을 떠나면(STARTED 종료) 둘 다 멈춘다.
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepFresh() }
    }

    // 처음 대화가 열리면 알림 권한을 한 번 안내한다 (Android 13+).
    LaunchedEffect(viewModel) {
        if (viewModel.isFixture) return@LaunchedEffect
        viewModel.state.first { it.threadId != null }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        if (ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return@LaunchedEffect
        val prefs = context.getSharedPreferences(PERMISSION_PREFERENCES_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(PERMISSION_ASKED_KEY, false)) return@LaunchedEffect
        prefs.edit { putBoolean(PERMISSION_ASKED_KEY, true) }
        showPermissionDialog = true
    }

    LifecycleResumeEffect(Unit) {
        InquiryPush.isChatVisible = true
        clearInquiryNotifications(context)
        onPauseOrDispose { InquiryPush.isChatVisible = false }
    }

    val actions = remember(viewModel, onBack, onOpenMap, onOpenTimetable, context) {
        InquiryActions(
            onBack = onBack,
            onSelectReply = viewModel::select,
            onDraftChange = viewModel::onDraftChange,
            onSend = viewModel::send,
            onResend = viewModel::resend,
            onRetryLoad = viewModel::retryLoad,
            onOpenMap = { onOpenMap(MapRoute(focusOffice = true)) },
            onOpenTimetable = { onOpenTimetable(ShuttleTimetableRoute(from = "dormitory_o", to = "STATION")) },
            onDial = { phone -> openDialer(context, phone) },
        )
    }
    InquiryScreen(state, actions)

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text(stringResource(R.string.notification_permission_disclosure_title)) },
            text = { Text(stringResource(R.string.inquiry_notification_permission_disclosure_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionDialog = false
                        requestNotificationPermission.launch(POST_NOTIFICATIONS)
                    },
                ) { Text(stringResource(R.string.notification_permission_disclosure_allow)) }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDialog = false }) {
                    Text(stringResource(R.string.notification_permission_disclosure_later))
                }
            },
        )
    }
}

private fun openDialer(context: Context, phone: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$phone".toUri()))
    true
} catch (_: ActivityNotFoundException) {
    false
}

private fun clearInquiryNotifications(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    runCatching {
        manager.activeNotifications.filter { it.notification.channelId == InquiryPush.CHANNEL_ID }.forEach {
            manager.cancel(it.tag, it.id)
        }
    }
}
