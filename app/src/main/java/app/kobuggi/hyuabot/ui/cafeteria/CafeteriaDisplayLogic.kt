package app.kobuggi.hyuabot.ui.cafeteria

import app.kobuggi.hyuabot.CafeteriaPageQuery
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportSnapshot
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.service.time.MealPeriod
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** 식당 하나의 하루치 값. 서버 응답([CafeteriaPageQuery])을 화면 계산에 쓰기 좋게 줄인 것이다. */
data class CafeteriaMenuSource(val type: String, val food: String, val price: String, val imageUrl: String? = null)

data class CafeteriaSource(
    val seq: Int,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    /** 조식 · 중식 · 석식 순서 운영 시간. */
    val runningTimes: List<String?>,
    val menus: List<CafeteriaMenuSource>,
) {
    fun runningTime(meal: MealPeriod): String? = runningTimes.getOrNull(meal.ordinal)

    /** 좌표가 (0, 0)이면 위치를 모르는 식당이다. */
    val hasLocation: Boolean get() = latitude != 0.0 || longitude != 0.0
}

fun CafeteriaPageQuery.Cafeterium.toSource() = CafeteriaSource(
    seq = seq,
    name = name,
    latitude = latitude,
    longitude = longitude,
    runningTimes = listOf(runningTime.breakfast, runningTime.lunch, runningTime.dinner),
    menus = menus.map { CafeteriaMenuSource(it.type, it.food, it.price, it.imageUrl) },
)

enum class CafeteriaCardStatus { BeforeOpen, Open, ClosingSoon, Closed }

data class CafeteriaMenuRow(
    val tag: String?,
    val main: String,
    val sides: String?,
    val price: String?,
    val photoUrl: String? = null,
    /** 제보에 쓰는 행의 원래 값. 번역하거나 다듬은 글자로 만들지 않는다. */
    val target: CafeteriaMenuReportTarget? = null,
    val report: CafeteriaMenuReportSnapshot? = null,
    /** 오늘 메뉴이고 그 식사가 운영 중이라 제보할 수 있다. */
    val canReport: Boolean = false,
) {
    /** 한 줄로 읽어 주는 TalkBack 문장: '{tag}, {대표}, {반찬…}, {가격}'. */
    fun spoken(): String = listOfNotNull(tag, main, sides?.replace(SIDE_SEPARATOR, ", "), price).joinToString(", ")
}

data class CafeteriaCard(
    val seq: Int,
    val timeText: String?,
    val status: CafeteriaCardStatus?,
    val rows: List<CafeteriaMenuRow>,
)

data class CafeteriaWeekDay(val date: LocalDate, val isToday: Boolean, val isSelected: Boolean)

sealed interface CafeteriaEmptyState {
    /** 그날 어느 식사에도 메뉴가 없다. */
    data object NoMenusForDay : CafeteriaEmptyState

    /** 고른 식사만 없고, [alternative]에는 메뉴가 있다. */
    data class NoMenusForMeal(val alternative: MealPeriod) : CafeteriaEmptyState
}

/** 반찬 사이 구분자: 앞뒤를 NBSP로 붙여 '·'가 줄 맨 앞으로 떨어지지 않게 한다. */
const val SIDE_SEPARATOR = " · "

/** 문자열 리소스 없이 부를 때(테스트 등) 쓰는 기본 가격 형식. */
private val DEFAULT_PRICE_FORMAT: (String) -> String = { "${it}원" }

/** 메뉴 행 · 카드 · 주간 · 공유 문구를 계산하는 순수 로직(iOS `CafeteriaDisplayLogic`과 같은 규칙). 시각은 모두 인자로 받는다. */
object CafeteriaDisplayLogic {
    /** 곧 마감으로 보는 마감 전 시간(분). */
    private const val CLOSING_SOON_MINUTES = 30
    private val MENU_REFRESH_INTERVAL = Duration.ofMinutes(5)

    private val tagPattern = Regex("""^\s*(?:\[([^\]]+)]|<([^>]+)>|([\w가-힣]+\)))\s*""")
    private val hangul = Regex("""\p{IsHangul}""")
    private val clockPattern = Regex("""\d{1,2}:\d{2}""")

    /** 따옴표를 빼고, 한국어 앱이면 한글이 없는 토큰(영문 병기)을 뺀다. 다 빠지면 원문을 쓴다. */
    fun localizedFood(food: String, korean: Boolean): String {
        val cleaned = food.replace("\"", "")
        if (!korean) return cleaned
        val filtered = cleaned.split(Regex("""\s+""")).filter { hangul.containsMatchIn(it) }.joinToString(" ")
        return filtered.ifEmpty { cleaned }
    }

    /** `"6,500"` · `"6,500원"` → `"6,500원"`, 빈 값이면 null. */
    fun priceText(price: String, format: (String) -> String = DEFAULT_PRICE_FORMAT): String? {
        val value = price.replace("\"", "").trim()
        if (value.isEmpty()) return null
        return format(value.replace("원", "").trim())
    }

    fun menuRow(food: String, price: String, korean: Boolean, priceFormat: (String) -> String = DEFAULT_PRICE_FORMAT): CafeteriaMenuRow {
        val trimmed = food.trim()
        var tag: String? = null
        var content = trimmed
        tagPattern.find(trimmed)?.let { match ->
            val candidate = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }
            tag = candidate?.takeIf { it.contains("천원의 아침밥") }
            content = trimmed.removeRange(match.range)
        }
        val parts = content.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return CafeteriaMenuRow(
            tag = tag,
            main = localizedFood(parts.firstOrNull() ?: content, korean),
            sides = parts.drop(1).takeIf { it.isNotEmpty() }?.joinToString(SIDE_SEPARATOR) { localizedFood(it, korean) },
            price = priceText(price, priceFormat),
        )
    }

    /** 앱은 암호화되지 않은 연결을 쓰지 않으므로 https 사진만 보여 준다. */
    fun photoUrl(url: String?): String? = url?.takeIf { it.startsWith("https://") && it.length > "https://".length }

    /** 서버가 메뉴를 10분 동안 저장해 두므로 5분보다 자주 확인해도 얻는 것이 없다. */
    fun shouldRefreshMenus(checkedAt: ZonedDateTime?, now: ZonedDateTime): Boolean =
        checkedAt == null || Duration.between(checkedAt, now).abs() >= MENU_REFRESH_INTERVAL

    /** 운영 시간 문자열에서 시작 · 종료 분(0–1439). 시각이 둘보다 적거나 종료가 시작보다 빠르면 null. */
    fun minutesRange(runningTime: String?): Pair<Int, Int>? {
        val minutes = clockPattern.findAll(runningTime ?: return null).mapNotNull { match ->
            val (hour, minute) = match.value.split(":").map { it.toInt() }
            if (hour < 24 && minute < 60) hour * 60 + minute else null
        }.toList()
        if (minutes.size < 2 || minutes[1] < minutes[0]) return null
        return minutes[0] to minutes[1]
    }

    fun timeRangeText(runningTime: String?): String? =
        minutesRange(runningTime)?.let { (start, end) -> "${formatTime(start)}–${formatTime(end)}" }

    fun cardStatus(runningTime: String?, nowMinutes: Int): CafeteriaCardStatus? {
        val (start, end) = minutesRange(runningTime) ?: return null
        return when {
            nowMinutes < start -> CafeteriaCardStatus.BeforeOpen
            nowMinutes > end -> CafeteriaCardStatus.Closed
            end - nowMinutes <= CLOSING_SOON_MINUTES -> CafeteriaCardStatus.ClosingSoon
            else -> CafeteriaCardStatus.Open
        }
    }

    /** 그 식사 메뉴가 있는 식당만, seq 오름차순. */
    fun sources(all: List<CafeteriaSource>, meal: MealPeriod): List<CafeteriaSource> =
        all.filter { source -> source.menus.any { it.type.contains(meal.typeString) } }.sortedBy { it.seq }

    fun counts(all: List<CafeteriaSource>): Map<MealPeriod, Int> = MealPeriod.entries.associateWith { sources(all, it).size }

    /**
     * [showsStatus]는 고른 날이 오늘일 때만 true — 오늘이 아니면 상태 배지를 그리지 않는다.
     * [reports]는 고른 날이 제보 날짜와 같을 때만 넘기고, [acceptsReports]는 고른 날이 오늘이라 운영 중인 식사가 제보를 받을 때 true.
     */
    fun cards(
        all: List<CafeteriaSource>,
        meal: MealPeriod,
        showsStatus: Boolean,
        nowMinutes: Int,
        korean: Boolean,
        priceFormat: (String) -> String = DEFAULT_PRICE_FORMAT,
        reports: Map<CafeteriaMenuReportTarget, CafeteriaMenuReportSnapshot> = emptyMap(),
        acceptsReports: Boolean = false,
    ): List<CafeteriaCard> =
        sources(all, meal).map { source ->
            val time = source.runningTime(meal)
            val status = if (showsStatus) cardStatus(time, nowMinutes) else null
            val canReport = acceptsReports && (status == CafeteriaCardStatus.Open || status == CafeteriaCardStatus.ClosingSoon)
            CafeteriaCard(
                seq = source.seq,
                timeText = timeRangeText(time),
                status = status,
                rows = source.menus.filter { it.type.contains(meal.typeString) }.map { menu ->
                    val target = CafeteriaMenuReportTarget(source.seq, menu.type, menu.food)
                    menuRow(menu.food, menu.price, korean, priceFormat)
                        .copy(photoUrl = photoUrl(menu.imageUrl), target = target, report = reports[target], canReport = canReport)
                },
            )
        }

    /**
     * 처음 열거나 날짜를 바꿨을 때 고를 식사: 시각으로 고른 [preferred]에 메뉴가 있으면 그대로,
     * 없으면 그 뒤 식사 중 메뉴가 있는 첫 식사, 그것도 없으면 앞 식사 중 가장 가까운 것. 하루 종일 없으면 [preferred].
     */
    fun defaultMeal(preferred: MealPeriod, counts: Map<MealPeriod, Int>): MealPeriod {
        fun has(meal: MealPeriod) = (counts[meal] ?: 0) > 0
        if (has(preferred)) return preferred
        return MealPeriod.entries.firstOrNull { it.ordinal > preferred.ordinal && has(it) }
            ?: MealPeriod.entries.lastOrNull { it.ordinal < preferred.ordinal && has(it) }
            ?: preferred
    }

    /** 고른 식사에 식당이 없을 때의 빈 상태. 다른 식사 중 가장 가까운 것을 대안으로 준다. */
    fun emptyState(meal: MealPeriod, counts: Map<MealPeriod, Int>): CafeteriaEmptyState? {
        if ((counts[meal] ?: 0) > 0) return null
        val alternative = MealPeriod.entries
            .filter { it != meal && (counts[it] ?: 0) > 0 }
            .minByOrNull { kotlin.math.abs(it.ordinal - meal.ordinal) }
        return if (alternative != null) CafeteriaEmptyState.NoMenusForMeal(alternative) else CafeteriaEmptyState.NoMenusForDay
    }

    /** 고른 날이 든 월요일 시작 7일. */
    fun weekDays(selected: LocalDate, today: LocalDate): List<CafeteriaWeekDay> {
        val monday = selected.with(DayOfWeek.MONDAY)
        return (0L until 7L).map { offset ->
            val date = monday.plusDays(offset)
            CafeteriaWeekDay(date, isToday = date == today, isSelected = date == selected)
        }
    }

    /** 공유 문구: `yyyy.MM.dd 중식` + 식당별 첫 단어(가격). 보낼 메뉴가 없으면 null. */
    fun shareText(all: List<CafeteriaSource>, meal: MealPeriod, date: LocalDate, mealTitle: String, priceFormat: (String) -> String = DEFAULT_PRICE_FORMAT, nameOf: (Int) -> String): String? {
        val entries = sources(all, meal).mapNotNull { source ->
            val seen = HashSet<String>()
            val lines = source.menus.filter { it.type.contains(meal.typeString) }.mapNotNull { menu ->
                val name = menu.food.replace("\"", "").trim().split(Regex("""\s+""")).firstOrNull().orEmpty()
                if (name.isEmpty() || !seen.add(name)) return@mapNotNull null
                name + (priceText(menu.price, priceFormat)?.let { " ($it)" } ?: "")
            }
            if (lines.isEmpty()) null else "${nameOf(source.seq)}\n" + lines.joinToString("\n")
        }
        if (entries.isEmpty()) return null
        return "${date.format(SHARE_DATE)} $mealTitle\n\n" + entries.joinToString("\n\n")
    }

    private val SHARE_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd")

    private fun formatTime(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)
}
