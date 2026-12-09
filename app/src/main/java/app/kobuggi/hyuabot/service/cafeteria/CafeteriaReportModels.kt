package app.kobuggi.hyuabot.service.cafeteria

import java.time.LocalDate

/** 학식 메뉴 제보 종류. [rawValue]는 서버 enum 값이다. */
enum class CafeteriaReportKind(val rawValue: String) {
    SoldOut("SOLD_OUT"),
    Changed("CHANGED"),
    ;

    companion object {
        fun of(rawValue: String): CafeteriaReportKind? = entries.firstOrNull { it.rawValue == rawValue }
    }
}

/** 서버가 메뉴 한 행을 알아보는 값: 식당 · 식사 종류 · 메뉴 원문. 번역하거나 다듬은 글자로 만들지 않는다. */
data class CafeteriaMenuReportTarget(val cafeteriaId: Int, val type: String, val food: String)

/** 제보 한 종류의 상태. [visible]은 두 명 이상 제보했거나 관리자가 확인한 것, [count]는 공개된 경우에만 온다. */
data class CafeteriaReportKindState(val visible: Boolean, val confirmed: Boolean, val count: Int?) {
    companion object {
        val None = CafeteriaReportKindState(visible = false, confirmed = false, count = null)
    }
}

data class CafeteriaMenuReportSnapshot(
    val soldOut: CafeteriaReportKindState,
    val changed: CafeteriaReportKindState,
    /** 이 설치 ID가 남긴 제보. */
    val mine: Set<CafeteriaReportKind>,
) {
    fun state(kind: CafeteriaReportKind): CafeteriaReportKindState = if (kind == CafeteriaReportKind.SoldOut) soldOut else changed
}

/** 오늘 제보 전체. [date]는 제보가 해당하는 서울 날짜로, 고른 날짜가 이와 같을 때만 보여 준다. */
data class CafeteriaReports(val date: LocalDate, val reports: Map<CafeteriaMenuReportTarget, CafeteriaMenuReportSnapshot>)
