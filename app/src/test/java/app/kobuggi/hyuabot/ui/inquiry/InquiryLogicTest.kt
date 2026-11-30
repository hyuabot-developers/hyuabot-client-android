package app.kobuggi.hyuabot.ui.inquiry

import app.kobuggi.hyuabot.service.InquiryMessage
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InquiryLogicTest {
    private val seoul = ZoneId.of("Asia/Seoul")

    private fun message(id: Long, type: String, at: String?, readAt: String? = null, body: String = "m$id") =
        InquiryMessage(id = id, senderType = type, body = body, readAt = readAt, createdAt = at)

    @Test
    fun parsesZonedAndOffsetTimestamps() {
        val zoned = InquiryLogic.parseTime("2026-11-07T14:02:00+09:00[Asia/Seoul]", seoul)
        assertNotNull(zoned)
        assertEquals(14, zoned!!.hour)
        assertEquals(LocalDate.of(2026, 11, 7), zoned.toLocalDate())
        assertEquals(14, InquiryLogic.parseTime("2026-11-07T05:02:00Z", seoul)!!.hour)
        assertNull(InquiryLogic.parseTime("not a date", seoul))
        assertNull(InquiryLogic.parseTime(null, seoul))
        assertNull(InquiryLogic.parseTime("  ", seoul))
    }

    @Test
    fun mapsSenderTypes() {
        assertEquals(InquirySender.Me, InquiryLogic.senderOf("USER"))
        assertEquals(InquirySender.Admin, InquiryLogic.senderOf("ADMIN"))
        assertEquals(InquirySender.System, InquiryLogic.senderOf("SYSTEM"))
        assertEquals(InquirySender.System, InquiryLogic.senderOf(""))
    }

    @Test
    fun readIsOnlyWhenReadAtPresent() {
        assertTrue(InquiryLogic.entryOf(message(1, "USER", null, readAt = "2026-11-07T14:05:00+09:00"), seoul).read)
        assertFalse(InquiryLogic.entryOf(message(1, "USER", null, readAt = null), seoul).read)
        assertFalse(InquiryLogic.entryOf(message(1, "USER", null, readAt = ""), seoul).read)
    }

    @Test
    fun rowsInsertDateLineWhenDateChangesAndComputeGaps() {
        val entries = InquiryLogic.entries(
            listOf(
                message(1, "SYSTEM", "2026-11-07T14:00:00+09:00"),
                message(2, "USER", "2026-11-07T14:02:00+09:00"),
                message(3, "USER", "2026-11-07T14:03:00+09:00"),
                message(4, "ADMIN", "2026-11-07T14:10:00+09:00"),
                message(5, "ADMIN", "2026-11-07T14:11:00+09:00"),
                message(6, "USER", "2026-11-08T09:12:00+09:00"),
            ),
            pending = null,
            justSentId = null,
            zone = seoul,
        )
        val rows = InquiryLogic.rows(entries, seoul)
        assertEquals(
            listOf("date-2026-11-07", "msg-1", "msg-2", "msg-3", "msg-4", "msg-5", "date-2026-11-08", "msg-6"),
            rows.map { it.key },
        )
        assertTrue(rows[0] is InquiryRow.DateLine)
        assertEquals(InquiryLogic.GAP_SYSTEM, (rows[1] as InquiryRow.SystemLine).topGap)
        assertEquals(16, (rows[2] as InquiryRow.Bubble).topGap)
        assertEquals(4, (rows[3] as InquiryRow.Bubble).topGap)
        val firstAdmin = rows[4] as InquiryRow.Bubble
        assertEquals(16, firstAdmin.topGap)
        assertTrue(firstAdmin.showSender)
        val secondAdmin = rows[5] as InquiryRow.Bubble
        assertEquals(4, secondAdmin.topGap)
        assertFalse(secondAdmin.showSender)
        assertEquals(16, (rows[7] as InquiryRow.Bubble).topGap)
    }

    @Test
    fun firstRowHasNoTopGapAndMessagesWithoutTimeHaveNoDateLine() {
        val entries = InquiryLogic.entries(listOf(message(1, "USER", null)), null, null, seoul)
        val rows = InquiryLogic.rows(entries, seoul)
        assertEquals(1, rows.size)
        assertEquals(0, (rows[0] as InquiryRow.Bubble).topGap)
    }

    @Test
    fun pendingMessageIsAppendedAsLastOwnBubble() {
        val entries = InquiryLogic.entries(
            listOf(message(1, "USER", "2026-11-07T14:02:00+09:00")),
            InquiryPending("hello", InquirySendState.Failed),
            justSentId = null,
            zone = seoul,
        )
        assertEquals(2, entries.size)
        val last = entries.last()
        assertEquals(InquiryLogic.PENDING_ID, last.id)
        assertEquals(InquirySendState.Failed, last.sendState)
        assertEquals(InquirySender.Me, last.sender)
        val rows = InquiryLogic.rows(entries, seoul)
        assertEquals(4, (rows.last() as InquiryRow.Bubble).topGap)
    }

    @Test
    fun justSentMarksOnlyThatMessage() {
        val entries = InquiryLogic.entries(
            listOf(message(1, "USER", null), message(2, "USER", null)),
            null,
            justSentId = 2,
            zone = seoul,
        )
        assertFalse(entries[0].justSent)
        assertTrue(entries[1].justSent)
    }

    @Test
    fun itemsStartWithWelcomeAndQuickReplyList() {
        val items = InquiryLogic.items(emptyList(), null, loadFailed = false, zone = seoul)
        assertEquals(
            listOf("welcome", "quick-header", "quick-LostItem", "quick-Timetable"),
            items.map { it.key },
        )
        assertTrue((items[2] as InquiryItem.QuickReplyRow).isFirst)
        assertFalse((items[3] as InquiryItem.QuickReplyRow).isFirst)
    }

    @Test
    fun selectedReplyShowsQuestionAndAnswerInsteadOfList() {
        val items = InquiryLogic.items(emptyList(), InquiryQuickReply.Timetable, loadFailed = false, zone = seoul)
        assertEquals(listOf("welcome", "question", "answer-label", "answer"), items.map { it.key })
        assertEquals(InquiryQuickReply.Timetable, (items.last() as InquiryItem.Answer).reply)
    }

    @Test
    fun loadFailureKeepsQuickRepliesBelowTheError() {
        val items = InquiryLogic.items(emptyList(), null, loadFailed = true, zone = seoul)
        assertEquals(
            listOf("welcome", "load-error", "quick-header", "quick-LostItem", "quick-Timetable"),
            items.map { it.key },
        )
    }

    @Test
    fun conversationReplacesWelcomeAndHidesQuickReplyList() {
        val entries = InquiryLogic.entries(listOf(message(1, "USER", "2026-11-07T14:02:00+09:00")), null, null, seoul)
        val items = InquiryLogic.items(entries, null, loadFailed = false, zone = seoul)
        assertEquals(listOf("date-2026-11-07", "msg-1"), items.map { it.key })
    }

    @Test
    fun selectedReplyShowsBelowAnExistingConversation() {
        val entries = InquiryLogic.entries(listOf(message(1, "USER", "2026-11-07T14:02:00+09:00")), null, null, seoul)
        val items = InquiryLogic.items(entries, InquiryQuickReply.LostItem, loadFailed = false, zone = seoul)
        assertEquals(listOf("date-2026-11-07", "msg-1", "question", "answer-label", "answer"), items.map { it.key })
    }

    @Test
    fun nothingIsDrawnWhileTheExistingConversationLoads() {
        assertTrue(InquiryLogic.items(emptyList(), null, loadFailed = false, zone = seoul, loading = true).isEmpty())
    }

    @Test
    fun chipsShowWithConversationOrSelection() {
        assertFalse(InquiryLogic.showChips(hasConversation = false, selected = null))
        assertTrue(InquiryLogic.showChips(hasConversation = true, selected = null))
        assertTrue(InquiryLogic.showChips(hasConversation = false, selected = InquiryQuickReply.LostItem))
    }

    @Test
    fun draftIsTrimmedAndBlankCannotBeSent() {
        assertEquals("hi there", InquiryLogic.sanitize("  hi there \n"))
        assertFalse(InquiryLogic.canSend("   \n "))
        assertFalse(InquiryLogic.canSend(""))
        assertTrue(InquiryLogic.canSend(" a "))
    }

    @Test
    fun detectsNewAdminMessages() {
        val before = listOf(message(1, "USER", null), message(2, "ADMIN", null))
        val same = before + message(3, "USER", null)
        val more = before + message(4, "ADMIN", null)
        assertFalse(InquiryLogic.hasNewAdminMessage(before, same))
        assertTrue(InquiryLogic.hasNewAdminMessage(before, more))
        assertNull(InquiryLogic.newestAdminId(before, same))
        assertEquals(4L, InquiryLogic.newestAdminId(before, more))
    }

    @Test
    fun formatsDatesAndTimes() {
        val today = LocalDate.of(2026, 11, 9)
        assertEquals("오늘", InquiryLogic.formatDate(today, today, Locale.KOREAN, "오늘"))
        assertEquals("11월 6일 (금)", InquiryLogic.formatDate(LocalDate.of(2026, 11, 6), today, Locale.KOREAN, "오늘"))
        val time = InquiryLogic.parseTime("2026-11-07T09:12:00+09:00[Asia/Seoul]", seoul)!!
        assertTrue(InquiryLogic.formatTime(time, Locale.KOREAN).contains("9:12"))
    }
}
