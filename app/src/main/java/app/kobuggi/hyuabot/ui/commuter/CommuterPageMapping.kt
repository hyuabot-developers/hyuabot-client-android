package app.kobuggi.hyuabot.ui.commuter

import app.kobuggi.hyuabot.CommuterBusPageQuery

/** 통학버스 응답을 노선 목록으로 옮긴다 (통학버스 화면 · 캠퍼스 허브 공용). [korean]이면 한국어 설명을 쓴다. */
internal fun CommuterBusPageQuery.Data.toRoutes(korean: Boolean): List<CommuterRoute> = CommuterLogic.routes(
    commute.map { r ->
        CommuterLogic.CommuteInput(
            r.name, r.description.korean, r.description.english,
            r.timetable.map { t ->
                CommuterLogic.EntryInput(
                    t.name, t.order, t.time.toString(), t.stop?.name, t.stop?.description, t.stop?.latitude, t.stop?.longitude,
                )
            },
        )
    },
    korean,
)
