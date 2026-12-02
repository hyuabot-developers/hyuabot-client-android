package app.kobuggi.hyuabot.ui.calendar

import app.kobuggi.hyuabot.CalendarPageQuery
import app.kobuggi.hyuabot.service.database.entity.Event
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 학사일정 응답을 저장용 [Event] 행으로 펼친다. 번역은 부르는 쪽이 정한다. */
internal fun CalendarPageQuery.Calendar.toEvents(): List<Event> = categories.flatMap { category ->
    category.events.map {
        Event(
            eventID = it.seq,
            title = it.title,
            description = it.description,
            startDate = it.start.toString(),
            endDate = it.end.toString(),
            category = category.name,
            categoryID = category.seq,
        )
    }
}

/** 제목 · 설명 · 분류 이름을 앱 언어로 옮긴 사본 (iOS Calendar.transformTranslated와 같음). */
internal suspend fun List<Event>.translatedForAppLocale(): List<Event> = withContext(Dispatchers.Default) {
    // 분류 이름은 일정마다 반복되므로 한 번씩만 옮긴다.
    val categories = map { it.category }.distinct().associateWith { DynamicTextTranslator.translateForCurrentAppLocale(it) }
    map {
        it.copy(
            title = DynamicTextTranslator.translateForCurrentAppLocale(it.title),
            description = DynamicTextTranslator.translateForCurrentAppLocale(it.description),
            category = categories[it.category] ?: it.category,
        )
    }
}

/** 저장된 행을 화면용 일정으로 바꾼다 (학사일정 화면 · 캠퍼스 허브 공용). */
internal fun Event.toCalendarEvent() = CalendarEvent(
    id = eventID,
    title = title,
    start = CalendarLayoutLogic.parseDate(startDate),
    end = CalendarLayoutLogic.parseDate(endDate),
    categoryID = categoryID,
    categoryName = category,
)
