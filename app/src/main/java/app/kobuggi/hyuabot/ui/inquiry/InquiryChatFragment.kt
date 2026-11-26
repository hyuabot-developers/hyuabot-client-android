package app.kobuggi.hyuabot.ui.inquiry

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.InquiryPush
import app.kobuggi.hyuabot.ui.common.applyGodoTypography
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import app.kobuggi.hyuabot.ui.navigation.AppNavigator
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 문의하기: Compose [InquiryScreen]을 올리는 얇은 호스트.
 * nav 인자 `entryScreen` · `entryScreenName`(기본 campus · 캠퍼스)과 딥 링크 `hyuabot://inquiry`는 그대로 유지한다.
 */
@AndroidEntryPoint
class InquiryChatFragment @Inject constructor() : Fragment() {
    private val viewModel by viewModels<InquiryViewModel>()
    private val requestNotificationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { HyuabotTheme { InquiryContent() } }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val fixtureQuery = arguments?.getString("inquiryFixture")?.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }
        viewModel.start(
            entryScreen = arguments?.getString("entryScreen"),
            entryScreenName = arguments?.getString("entryScreenName"),
            fixtureQuery = fixtureQuery,
            isDebug = BuildConfig.DEBUG,
        )
        // 화면이 보이는 동안만 SSE · 30초 폴링을 켠다. 화면을 떠나면(STARTED 종료) 둘 다 멈춘다.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepFresh() }
        }
        if (!viewModel.isFixture) {
            // 처음 대화가 열리면 알림 권한을 한 번 안내한다 (Android 13+).
            viewLifecycleOwner.lifecycleScope.launch {
                viewModel.state.first { it.threadId != null }
                askNotificationPermissionIfNeeded()
            }
        }
    }

    @Composable
    private fun InquiryContent() {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val actions = remember(viewModel) {
            InquiryActions(
                onBack = { findNavController().popBackStack() },
                onSelectReply = viewModel::select,
                onDraftChange = viewModel::onDraftChange,
                onSend = viewModel::send,
                onResend = viewModel::resend,
                onRetryLoad = viewModel::retryLoad,
                onOpenMap = { AppNavigator.navigate(R.id.mapFragment, bundleOf("mapFocusOffice" to true)) },
                onOpenTimetable = {
                    AppNavigator.navigate(
                        R.id.shuttleTimetableFragment,
                        bundleOf(
                            "stopID" to R.string.shuttle_tab_dormitory_out,
                            "destinationID" to R.string.shuttle_header_bound_for_station,
                        ),
                    )
                },
                onDial = ::openDialer,
            )
        }
        InquiryScreen(state, actions)
    }

    private fun openDialer(phone: String): Boolean = try {
        startActivity(Intent(Intent.ACTION_DIAL, "tel:$phone".toUri()))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private fun askNotificationPermissionIfNeeded() {
        if (!isAdded) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(requireContext(), POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = requireContext().getSharedPreferences(PERMISSION_PREFERENCES_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(PERMISSION_ASKED_KEY, false)) return
        prefs.edit().putBoolean(PERMISSION_ASKED_KEY, true).apply()
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.notification_permission_disclosure_title)
            .setMessage(R.string.inquiry_notification_permission_disclosure_message)
            .setPositiveButton(R.string.notification_permission_disclosure_allow) { dialog, _ ->
                dialog.dismiss()
                requestNotificationPermissionLauncher.launch(POST_NOTIFICATIONS)
            }
            .setNegativeButton(R.string.notification_permission_disclosure_later, null)
            .show()
            .applyGodoTypography()
    }

    private fun clearInquiryNotifications() {
        val manager = requireContext().getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.activeNotifications.filter { it.notification.channelId == InquiryPush.CHANNEL_ID }.forEach {
                manager.cancel(it.tag, it.id)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        InquiryPush.isChatVisible = true
        clearInquiryNotifications()
    }

    override fun onPause() {
        InquiryPush.isChatVisible = false
        super.onPause()
    }

    private companion object {
        const val PERMISSION_PREFERENCES_NAME = "inquiry_push"
        const val PERMISSION_ASKED_KEY = "notification_permission_asked"
    }
}
