package app.kobuggi.hyuabot.ui.inquiry

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.service.InquiryMessage
import app.kobuggi.hyuabot.service.InquiryService
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class InquiryUiState(
    /** 뒤로 버튼 설명에 쓰는 진입 화면 이름 (예: 캠퍼스 · 셔틀 · 버스). */
    val entryScreenName: String = InquiryLogic.DEFAULT_ENTRY_SCREEN_NAME,
    val threadId: String? = null,
    val messages: List<InquiryMessage> = emptyList(),
    /** 고른 빠른 응답. 서버로는 보내지 않는다. */
    val selected: InquiryQuickReply? = null,
    /** 스레드를 열지 못했을 때만 true. */
    val loadFailed: Boolean = false,
    /** 스레드와 기존 대화를 처음 불러오는 중. 이 동안은 환영 · 빠른 응답을 그리지 않는다. */
    val loading: Boolean = false,
    val draft: String = "",
    val pending: InquiryPending? = null,
    /** 방금 보낸 메시지 id (시각 대신 '방금'). */
    val justSentId: Long? = null,
    /** 새로 온 운영자 메시지 id: 이 항목만 liveRegion Polite. */
    val liveMessageId: Long? = null,
) {
    val canSend: Boolean get() = InquiryLogic.canSend(draft) && pending?.state != InquirySendState.Sending
}

@HiltViewModel
class InquiryViewModel @Inject constructor(
    private val inquiryService: InquiryService,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    // 지도 · 시간표로 갔다 돌아오면 호스트 Fragment와 ViewModel이 다시 만들어지므로, 쓰던 입력과 고른 빠른 응답은 저장해 둔다.
    private val _state = MutableStateFlow(
        InquiryUiState(
            draft = savedState.get<String>(KEY_DRAFT).orEmpty(),
            selected = savedState.get<String>(KEY_SELECTED)?.let { name -> InquiryQuickReply.entries.firstOrNull { it.name == name } },
        ),
    )
    val state: StateFlow<InquiryUiState> = _state.asStateFlow()

    private var started = false
    private var fixture = false
    private var entryScreen = InquiryLogic.DEFAULT_ENTRY_SCREEN
    private var entryScreenName = InquiryLogic.DEFAULT_ENTRY_SCREEN_NAME
    private var firstFresh = true

    val isFixture: Boolean get() = fixture

    /**
     * 진입 인자(nav 인자 entryScreen · entryScreenName)로 스레드를 연다. 한 번만 실행한다.
     * 디버그 빌드에서 [fixtureQuery]가 있으면 네트워크 없이 보드 상태를 그대로 보여 준다.
     */
    fun start(entryScreen: String?, entryScreenName: String?, fixtureQuery: String?, isDebug: Boolean) {
        if (started) return
        started = true
        this.entryScreen = entryScreen?.takeIf { it.isNotBlank() } ?: InquiryLogic.DEFAULT_ENTRY_SCREEN
        this.entryScreenName = entryScreenName?.takeIf { it.isNotBlank() } ?: InquiryLogic.DEFAULT_ENTRY_SCREEN_NAME
        _state.update { it.copy(entryScreenName = this.entryScreenName) }
        if (isDebug && fixtureQuery != null) {
            fixture = true
            _state.value = InquiryFixture.parse(fixtureQuery).copy(entryScreenName = this.entryScreenName)
            return
        }
        _state.update { it.copy(loading = true) }
        openThread()
    }

    /** 오류 상태의 '다시 시도': 스레드를 다시 연다. */
    fun retryLoad() {
        if (fixture) return
        _state.update { it.copy(loadFailed = false, loading = true) }
        openThread()
    }

    private fun openThread() {
        viewModelScope.launch {
            val thread = inquiryService.openThread(subject = null, entryScreen = entryScreen, entryScreenName = entryScreenName)
            if (thread == null) {
                _state.update { it.copy(loadFailed = true, loading = false) }
                return@launch
            }
            _state.update { it.copy(threadId = thread.id, loadFailed = false) }
            launch { inquiryService.syncPushToken() }
            refresh(markRead = true)
            _state.update { it.copy(loading = false) }
        }
    }

    /**
     * 화면이 보이는 동안(호출한 쪽이 STARTED 동안 실행) 스레드가 있으면 SSE로 새 메시지를 받고,
     * 끊기면 1초 뒤 다시 연결하며, 30초마다 폴링한다. 취소되면 둘 다 멈춘다.
     */
    suspend fun keepFresh() {
        if (fixture) return
        _state.map { it.threadId }.distinctUntilChanged().collectLatest { id ->
            if (id == null) return@collectLatest
            coroutineScope {
                // 처음 열 때는 openThread가 이미 불렀다. 다시 앞으로 올 때는 놓친 메시지를 바로 받는다.
                if (!firstFresh) launch { refresh(markRead = true) }
                firstFresh = false
                val events = Channel<Unit>(Channel.CONFLATED)
                launch {
                    while (isActive) {
                        try {
                            inquiryService.streamEvents { event -> if (event.threadId == id) events.trySend(Unit) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // 폴링이 대신 대화를 갱신하는 동안 다시 연결한다.
                        }
                        delay(InquiryLogic.STREAM_RECONNECT_DELAY_MS)
                    }
                }
                launch { for (event in events) refresh(markRead = true) }
                launch {
                    while (isActive) {
                        delay(InquiryLogic.POLL_INTERVAL_MS)
                        refresh(markRead = false)
                    }
                }
            }
        }
    }

    private suspend fun refresh(markRead: Boolean) {
        val id = _state.value.threadId ?: return
        val updated = inquiryService.messages(id)
        val previous = _state.value.messages
        // 조회 실패는 빈 목록으로 오므로 이미 보이는 대화를 지우지 않는다.
        if (updated.isEmpty() && previous.isNotEmpty()) return
        // 처음 불러온 대화(previous 비어 있음)는 '새로 온' 메시지가 아니다.
        val newAdmin = previous.isNotEmpty() && InquiryLogic.hasNewAdminMessage(previous, updated)
        val liveId = if (previous.isEmpty()) null else InquiryLogic.newestAdminId(previous, updated)
        // 운영자 메시지가 새로 오면 이미 떠 있던 빠른 응답 질문 · 답변은 숨긴다.
        _state.update {
            it.copy(
                messages = updated,
                liveMessageId = liveId ?: it.liveMessageId,
                selected = if (newAdmin) null else it.selected,
            )
        }
        if (newAdmin) savedState[KEY_SELECTED] = null
        if (markRead || newAdmin) inquiryService.markRead(id)
    }

    fun select(reply: InquiryQuickReply) {
        savedState[KEY_SELECTED] = reply.name
        _state.update { it.copy(selected = reply) }
    }

    fun onDraftChange(text: String) {
        savedState[KEY_DRAFT] = text
        _state.update { it.copy(draft = text) }
    }

    fun send() {
        val current = _state.value
        val id = current.threadId ?: return
        if (!current.canSend) return
        val text = InquiryLogic.sanitize(current.draft)
        // 메시지를 보내면 이미 떠 있던 빠른 응답 질문 · 답변은 숨긴다.
        savedState[KEY_DRAFT] = ""
        savedState[KEY_SELECTED] = null
        _state.update {
            it.copy(draft = "", pending = InquiryPending(text, InquirySendState.Sending), justSentId = null, selected = null)
        }
        dispatch(id, text)
    }

    /** 실패한 마지막 메시지의 '다시 보내기': 보내는 중으로 바꾸고 다시 보낸다. */
    fun resend() {
        val current = _state.value
        val id = current.threadId ?: return
        val pending = current.pending?.takeIf { it.state == InquirySendState.Failed } ?: return
        _state.update { it.copy(pending = pending.copy(state = InquirySendState.Sending)) }
        dispatch(id, pending.body)
    }

    private fun dispatch(threadId: String, text: String) {
        if (fixture) return
        viewModelScope.launch {
            val sent = inquiryService.send(threadId, text)
            if (sent == null) {
                _state.update { it.copy(pending = InquiryPending(text, InquirySendState.Failed)) }
            } else {
                _state.update {
                    it.copy(
                        messages = if (it.messages.any { m -> m.id == sent.id }) it.messages else it.messages + sent,
                        pending = null,
                        justSentId = sent.id,
                    )
                }
                refresh(markRead = false)
            }
        }
    }

    private companion object {
        const val KEY_DRAFT = "draft"
        const val KEY_SELECTED = "selected"
    }
}
