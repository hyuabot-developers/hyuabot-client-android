package app.kobuggi.hyuabot.ui.inquiry

import app.kobuggi.hyuabot.service.InquiryMessage
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** 앱에 들어 있는 정적 빠른 응답. 서버로는 보내지 않는다. */
enum class InquiryQuickReply { LostItem, Timetable }

enum class InquirySender { Me, Admin, System }

enum class InquirySendState { Sent, Sending, Failed }

/** 아직 서버에 올라가지 않은(보내는 중 · 실패) 내 말풍선. */
data class InquiryPending(val body: String, val state: InquirySendState)

/** 화면에 그릴 한 줄의 메시지 (서버 메시지 또는 전송 중인 내 메시지). */
data class InquiryEntry(
    val id: Long,
    val sender: InquirySender,
    val body: String,
    val createdAt: ZonedDateTime?,
    val read: Boolean,
    val sendState: InquirySendState = InquirySendState.Sent,
    /** 방금 보낸 메시지: 시각 대신 '방금'을 보여 준다. */
    val justSent: Boolean = false,
)

/** 대화 목록의 한 줄. */
sealed interface InquiryRow {
    val key: String

    data class DateLine(val date: LocalDate) : InquiryRow {
        override val key: String get() = "date-$date"
    }

    data class SystemLine(val entry: InquiryEntry, val topGap: Int) : InquiryRow {
        override val key: String get() = "msg-${entry.id}"
    }

    /** [topGap]은 dp. [showSender]는 운영자 묶음의 첫 말풍선만 true. */
    data class Bubble(val entry: InquiryEntry, val topGap: Int, val showSender: Boolean) : InquiryRow {
        override val key: String get() = "msg-${entry.id}"
    }
}

/** LazyColumn의 모든 항목. 위에서 아래 순서. */
sealed interface InquiryItem {
    val key: String

    data object Welcome : InquiryItem {
        override val key: String get() = "welcome"
    }

    data object LoadError : InquiryItem {
        override val key: String get() = "load-error"
    }

    data object QuickReplyHeader : InquiryItem {
        override val key: String get() = "quick-header"
    }

    data class QuickReplyRow(val reply: InquiryQuickReply, val isFirst: Boolean) : InquiryItem {
        override val key: String get() = "quick-${reply.name}"
    }

    data class Conversation(val row: InquiryRow) : InquiryItem {
        override val key: String get() = row.key
    }

    data class Question(val reply: InquiryQuickReply) : InquiryItem {
        override val key: String get() = "question"
    }

    data class AnswerLabel(val reply: InquiryQuickReply) : InquiryItem {
        override val key: String get() = "answer-label"
    }

    data class Answer(val reply: InquiryQuickReply) : InquiryItem {
        override val key: String get() = "answer"
    }
}

object InquiryLogic {
    const val POLL_INTERVAL_MS = 30_000L
    const val STREAM_RECONNECT_DELAY_MS = 1_000L

    /** 진입 인자 기본값 (nav_graph의 기본값과 같다). */
    const val DEFAULT_ENTRY_SCREEN = "campus"
    const val DEFAULT_ENTRY_SCREEN_NAME = "캠퍼스"

    const val LOST_PHONE_DISPLAY = "031-400-4412"
    const val LOST_PHONE_DIAL = "0314004412"
    const val TIMETABLE_PHONE_DISPLAY = "031-400-4406"
    const val TIMETABLE_PHONE_DIAL = "0314004406"

    /** 셔틀버스 사무실 좌표. */
    const val OFFICE_LATITUDE = 37.292753
    const val OFFICE_LONGITUDE = 126.837145

    const val MAX_INPUT_LINES = 5

    private const val GAP_SAME_SENDER = 4
    private const val GAP_DEFAULT = 16

    /** 보드(Inquiry.dc.html)의 날짜 줄 · SYSTEM 줄 앞 간격. */
    const val GAP_DATE = 24
    const val GAP_SYSTEM = 8

    fun senderOf(senderType: String): InquirySender = when (senderType) {
        "USER" -> InquirySender.Me
        "ADMIN" -> InquirySender.Admin
        else -> InquirySender.System
    }

    /**
     * "2026-11-07T14:02:00+09:00[Asia/Seoul]"를 읽는다. ISO_ZONED_DATE_TIME은 '[Asia/Seoul]'까지 그대로 읽고,
     * 오프셋만 있어도 읽는다. 읽지 못하면 null.
     */
    fun parseTime(raw: String?, zone: ZoneId = ZoneId.systemDefault()): ZonedDateTime? {
        if (raw.isNullOrBlank()) return null
        return runCatching { ZonedDateTime.parse(raw).withZoneSameInstant(zone) }.getOrNull()
    }

    fun entryOf(message: InquiryMessage, zone: ZoneId = ZoneId.systemDefault()): InquiryEntry = InquiryEntry(
        id = message.id,
        sender = senderOf(message.senderType),
        body = message.body,
        createdAt = parseTime(message.createdAt, zone),
        // 읽음 = 운영자가 읽음 (USER 메시지의 readAt이 있을 때).
        read = !message.readAt.isNullOrBlank(),
    )

    /** 보내는 중인 말풍선의 임시 id (서버 id는 양수). */
    const val PENDING_ID = -1L

    /**
     * 서버 메시지 뒤에 전송 중·실패 메시지를 붙인다. [justSentId]인 메시지는 '방금'으로 표시한다.
     */
    fun entries(
        messages: List<InquiryMessage>,
        pending: InquiryPending?,
        justSentId: Long?,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<InquiryEntry> {
        val result = messages.map { entryOf(it, zone).copy(justSent = it.id == justSentId) }.toMutableList()
        if (pending != null) {
            result += InquiryEntry(
                id = PENDING_ID,
                sender = InquirySender.Me,
                body = pending.body,
                createdAt = null,
                read = false,
                sendState = pending.state,
            )
        }
        return result
    }

    /** 날짜가 바뀔 때 날짜 줄을 넣고, 말풍선 사이 간격(같은 보낸이 4 · 그 밖 16 · 날짜 줄 24 · SYSTEM 줄 8)과 운영자 라벨 위치를 계산한다. */
    fun rows(entries: List<InquiryEntry>, zone: ZoneId = ZoneId.systemDefault()): List<InquiryRow> {
        val result = mutableListOf<InquiryRow>()
        var previousDate: LocalDate? = null
        entries.forEach { entry ->
            val date = entry.createdAt?.withZoneSameInstant(zone)?.toLocalDate()
            if (date != null && date != previousDate) {
                result += InquiryRow.DateLine(date)
                previousDate = date
            }
            val previous = result.lastOrNull()
            val gap = if (previous == null) 0 else GAP_DEFAULT
            if (entry.sender == InquirySender.System) {
                result += InquiryRow.SystemLine(entry, if (previous == null) 0 else GAP_SYSTEM)
            } else {
                val previousBubble = previous as? InquiryRow.Bubble
                val sameSender = previousBubble?.entry?.sender == entry.sender
                result += InquiryRow.Bubble(
                    entry = entry,
                    topGap = if (sameSender) GAP_SAME_SENDER else gap,
                    showSender = entry.sender == InquirySender.Admin && !sameSender,
                )
            }
        }
        return result
    }

    /** 대화·환영·빠른 응답·답변 카드를 한 목록으로 합친다. */
    fun items(
        entries: List<InquiryEntry>,
        selected: InquiryQuickReply?,
        loadFailed: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
        loading: Boolean = false,
    ): List<InquiryItem> {
        val result = mutableListOf<InquiryItem>()
        if (entries.isEmpty()) {
            // 기존 대화를 아직 불러오는 중이면 환영·빠른 응답을 잠깐 보였다가 숨기지 않도록 비워 둔다.
            if (loading) return result
            result += InquiryItem.Welcome
            if (loadFailed) result += InquiryItem.LoadError
        } else {
            rows(entries, zone).forEach { result += InquiryItem.Conversation(it) }
        }
        if (selected != null) {
            result += InquiryItem.Question(selected)
            result += InquiryItem.AnswerLabel(selected)
            result += InquiryItem.Answer(selected)
        } else if (entries.isEmpty()) {
            result += InquiryItem.QuickReplyHeader
            InquiryQuickReply.entries.forEachIndexed { index, reply ->
                result += InquiryItem.QuickReplyRow(reply, isFirst = index == 0)
            }
        }
        return result
    }

    /** 칩 줄은 대화가 있거나 빠른 응답을 골랐을 때만 보인다. */
    fun showChips(hasConversation: Boolean, selected: InquiryQuickReply?): Boolean = hasConversation || selected != null

    /** 앞뒤 공백을 지운 입력. 비면 보낼 수 없다. */
    fun sanitize(draft: String): String = draft.trim()

    fun canSend(draft: String): Boolean = sanitize(draft).isNotEmpty()

    /** 새로 온 운영자 메시지가 있는지: 이전보다 ADMIN이 늘었으면 true. */
    fun hasNewAdminMessage(previous: List<InquiryMessage>, updated: List<InquiryMessage>): Boolean =
        updated.count { it.senderType == "ADMIN" } > previous.count { it.senderType == "ADMIN" }

    /** 새 운영자 메시지 중 가장 마지막 것의 id (접근성 liveRegion용). */
    fun newestAdminId(previous: List<InquiryMessage>, updated: List<InquiryMessage>): Long? {
        val known = previous.map { it.id }.toSet()
        return updated.lastOrNull { it.senderType == "ADMIN" && it.id !in known }?.id
    }

    /** '오전 9:12' (로케일 짧은 시각). */
    fun formatTime(time: ZonedDateTime, locale: Locale): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(time)

    /** 오늘이면 [todayLabel], 아니면 한국어 '11월 7일 (금)' · 그 밖의 언어는 로케일 날짜. */
    fun formatDate(date: LocalDate, today: LocalDate, locale: Locale, todayLabel: String): String {
        if (date == today) return todayLabel
        val formatter = if (locale.language == Locale.KOREAN.language) {
            DateTimeFormatter.ofPattern("M월 d일 (E)", locale)
        } else {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        }
        return formatter.format(date)
    }
}
