package app.kobuggi.hyuabot.ui.inquiry

import app.kobuggi.hyuabot.service.InquiryMessage
import java.net.URLDecoder
import java.time.LocalDate
import java.time.ZoneId

/**
 * 디버그 전용 픽스처. 디자인 보드(Inquiry · InquiryLost · InquiryTimetable · InquiryChat · InquiryFailed · InquiryError)의 상태를 그대로 재현한다.
 * `hyuabot://debug/inquiry?state=welcome|lost|timetable|chat|sending|failed|error&draft=텍스트`
 */
object InquiryFixture {
    private val ZONE: ZoneId = ZoneId.of("Asia/Seoul")

    private fun at(daysAgo: Long, time: String): String {
        val date = LocalDate.now(ZONE).minusDays(daysAgo)
        return "${date}T$time:00+09:00[Asia/Seoul]"
    }

    private fun message(id: Long, type: String, body: String, createdAt: String, readAt: String? = null) =
        InquiryMessage(id = id, senderType = type, body = body, readAt = readAt, createdAt = createdAt)

    /** 대화 중 보드: 날짜 줄 · 내 말풍선(읽음) · 운영자 말풍선 · 날짜 줄 · SYSTEM 줄 · 내 말풍선(읽음) · 운영자 말풍선. */
    val CHAT: List<InquiryMessage> = listOf(
        message(1, "USER", "창의인재원식당 메뉴가 오늘은 안 보여요.", at(2, "14:02"), readAt = at(2, "14:05")),
        message(2, "ADMIN", "식당에서 메뉴 등록이 늦어졌어요. 등록되는 대로 앱에 바로 반영돼요.", at(2, "14:20")),
        message(3, "SYSTEM", "캠퍼스 화면에서 문의했어요", at(0, "09:10")),
        message(4, "USER", "시간표에는 08:40 차가 있는데 오늘 안 왔어요.", at(0, "09:12"), readAt = at(0, "09:15")),
        message(
            5,
            "ADMIN",
            "휴아봇은 학교에서 제공한 시간표를 기준으로 안내해요. 실제 운행이 시간표와 달랐다면 셔틀버스 사무실(031-400-4406)로 문의해 주세요.",
            at(0, "09:30"),
        ),
    )

    fun parse(query: String): InquiryUiState {
        val params = query.split("&").filter { it.contains("=") }
            .associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8") }
        val base = InquiryUiState(threadId = "fixture", draft = params["draft"].orEmpty())
        return when (params["state"]) {
            "lost" -> base.copy(selected = InquiryQuickReply.LostItem)
            "timetable" -> base.copy(selected = InquiryQuickReply.Timetable)
            "chat" -> base.copy(messages = CHAT, selected = null)
            "sending" -> base.copy(messages = CHAT, pending = InquiryPending("내일은 정상 운행하나요?", InquirySendState.Sending))
            "failed" -> base.copy(messages = CHAT, pending = InquiryPending("내일은 정상 운행하나요?", InquirySendState.Failed))
            "error" -> base.copy(threadId = null, loadFailed = true)
            else -> base
        }
    }
}
