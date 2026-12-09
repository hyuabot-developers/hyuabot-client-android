package app.kobuggi.hyuabot.ui.cafeteria

import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportSnapshot
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportKind
import app.kobuggi.hyuabot.service.time.MealPeriod

/** 메뉴 행 아래 제보 한 줄. 글자는 화면이 [kind] · [style] · [count]로 문자열 리소스에서 고른다. */
data class CafeteriaReportBadge(val kind: CafeteriaReportKind, val style: Style, val count: Int?) {
    enum class Style { Reported, Confirmed, Pending }
}

/** 제보 시트의 식당 한 곳 · 식사 하나. */
data class CafeteriaReportGroup(val cafeteriaId: Int, val meal: MealPeriod, val timeText: String?, val rows: List<CafeteriaMenuRow>)

/** 제보 버튼이 시트를 여는지, 아니면 어떤 안내를 띄우는지. */
sealed interface CafeteriaReportAvailability {
    data class Available(val groups: List<CafeteriaReportGroup>) : CafeteriaReportAvailability

    /** 메뉴를 불러오는 중이거나 불러오지 못했다. */
    data object NotLoaded : CafeteriaReportAvailability

    /** 오늘이 아닌 날을 골랐다. 제보는 오늘 메뉴만 받는다. */
    data object NotToday : CafeteriaReportAvailability

    /** 오늘 지금 운영 중인 식사가 없다. */
    data object NoOpenMeal : CafeteriaReportAvailability
}

/** 제보 표시 · 제보 가능 여부를 계산하는 순수 로직(iOS `CafeteriaDisplayLogic` 제보 부분 · `CafeteriaReportLogic`과 같은 규칙). */
object CafeteriaReportLogic {
    /** 품절 제보가 공개(두 명 이상)되거나 확인됐을 때만 취소선을 긋는다. 확인 전 제보 하나로는 메뉴를 지우지 않는다. */
    fun isSoldOut(report: CafeteriaMenuReportSnapshot?): Boolean = report?.soldOut?.visible == true

    /** 행 아래 줄: 공개 · 확인된 제보는 모두에게, 아직 공개 전인 내 제보는 나에게만. */
    fun badges(report: CafeteriaMenuReportSnapshot?): List<CafeteriaReportBadge> {
        report ?: return emptyList()
        return CafeteriaReportKind.entries.mapNotNull { kind ->
            val state = report.state(kind)
            when {
                state.visible && state.confirmed -> CafeteriaReportBadge(kind, CafeteriaReportBadge.Style.Confirmed, null)
                state.visible -> CafeteriaReportBadge(kind, CafeteriaReportBadge.Style.Reported, state.count ?: 0)
                kind in report.mine -> CafeteriaReportBadge(kind, CafeteriaReportBadge.Style.Pending, null)
                else -> null
            }
        }
    }

    /** 고른 식사 탭과 상관없이 지금 운영 중인 모든 식사의 제보할 수 있는 메뉴. 식사 → 식당 순. */
    fun groups(
        sources: List<CafeteriaSource>,
        nowMinutes: Int,
        korean: Boolean,
        reports: Map<CafeteriaMenuReportTarget, CafeteriaMenuReportSnapshot> = emptyMap(),
        priceFormat: (String) -> String = { it },
    ): List<CafeteriaReportGroup> {
        val seen = HashSet<CafeteriaMenuReportTarget>()
        return MealPeriod.entries.flatMap { meal ->
            CafeteriaDisplayLogic.cards(sources, meal, showsStatus = true, nowMinutes, korean, priceFormat, reports, acceptsReports = true)
                .mapNotNull { card ->
                    // 두 식사를 함께 적은 메뉴 종류는 두 번 나오므로 처음 것만 둔다.
                    val rows = card.rows.filter { row -> row.canReport && row.target != null && seen.add(row.target) }
                    if (rows.isEmpty()) null else CafeteriaReportGroup(card.seq, meal, card.timeText, rows)
                }
        }
    }

    fun availability(
        sources: List<CafeteriaSource>,
        isToday: Boolean,
        isLoaded: Boolean,
        nowMinutes: Int,
        korean: Boolean,
        reports: Map<CafeteriaMenuReportTarget, CafeteriaMenuReportSnapshot> = emptyMap(),
    ): CafeteriaReportAvailability {
        if (!isToday) return CafeteriaReportAvailability.NotToday
        if (!isLoaded) return CafeteriaReportAvailability.NotLoaded
        val groups = groups(sources, nowMinutes, korean, reports)
        return if (groups.isEmpty()) CafeteriaReportAvailability.NoOpenMeal else CafeteriaReportAvailability.Available(groups)
    }
}
