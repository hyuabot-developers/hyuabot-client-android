package app.kobuggi.hyuabot.ui.bus

// 버스 위치 시트의 표시 규칙. 문구는 만들지 않고 값만 돌려준다(글자는 화면이 리소스로 적는다).

/** 정류장에 있는 버스 한 대. */
data class BusApproachVehicle(val seats: BusSeats)

/**
 * 서버가 주는 접근 정류장 하나(가까운 순, 내 정류장 제외). 순환 노선은 이름이 겹치므로 [sequence]로 구분한다.
 */
data class BusApproachStation(val sequence: Int, val name: String, val vehicles: List<BusApproachVehicle>)

/** 시트가 받아 둔 값. */
data class BusApproachSheetModel(val stopName: String, val stations: List<BusApproachStation>)

/**
 * 타임라인 한 줄. [stopsBefore]가 null이면 내 정류장(맨 아래), [collapsedCount]가 0보다 크면 접힌 정류장 묶음이다.
 * [stopsBefore]는 접기와 상관없이 실제 몇 정류장 전인지다.
 */
data class BusApproachRow(
    val key: String,
    val name: String,
    val stopsBefore: Int?,
    val vehicles: List<BusApproachVehicle>,
    /** '(미정차)' · '(경유)' 정류장: 서지 않고 지나간다. */
    val passThrough: Boolean = false,
    val collapsedCount: Int = 0,
) {
    val isCollapsed: Boolean get() = collapsedCount > 0
    val isCurrent: Boolean get() = stopsBefore == null && !isCollapsed
}

/** 위(먼 정류장) → 아래(내 정류장) 순서의 타임라인. */
data class BusApproachTimeline(val rows: List<BusApproachRow>, val hasVehicles: Boolean)

object BusApproachLogic {
    const val MIN_STOPS = 5

    /**
     * 도착 행을 눌렀을 때 열 노선 ID(행이 가진 서버 노선 ID). 시간표 기준 행이거나, 버스가 이미 이 정류장에 있어
     * (0전) 접근 목록(내 정류장 제외)에 나오지 않으면 null(누를 수 없는 행).
     */
    fun routeIdFor(row: BusArrivalRow): Int? {
        val stops = row.stopsBefore
        if (!row.isRealtime || stops == null || stops <= 0) return null
        return row.routeId
    }

    /** 서버 좌석 수 → 표시 값. null · 음수는 입석 버스(숨김), 0은 만석. */
    fun seatsOf(seats: Int?): BusSeats = when {
        seats == null || seats < 0 -> BusSeats.Unknown
        seats == 0 -> BusSeats.Full
        else -> BusSeats.Available(seats)
    }

    /**
     * 보여 줄 정류장(가까운 순): 두 번째로 가까운 버스가 있는 정류장의 한 정류장 먼 곳까지, 최소 [MIN_STOPS]개
     * (받은 것이 적으면 전부). 버스가 한 대뿐이면 그 버스 기준, 없으면 가까운 [MIN_STOPS]개. 한 정류장의 두 대는 두 대로 센다.
     */
    fun window(stations: List<BusApproachStation>): List<BusApproachStation> {
        val vehicleIndices = stations.flatMapIndexed { index, station -> station.vehicles.map { index } }
        val cut = vehicleIndices.getOrNull(1) ?: vehicleIndices.firstOrNull()
        val count = maxOf(MIN_STOPS, cut?.let { it + 2 } ?: 0)
        return stations.take(count)
    }

    /** GBIS 이름이 '(미정차)' · '(경유)'로 끝나면 서지 않는 정류장. */
    fun isPassThrough(name: String): Boolean {
        val trimmed = name.trim()
        return trimmed.endsWith("(미정차)") || trimmed.endsWith("(경유)")
    }

    /**
     * 창 안 정류장(가까운 순) → 표시 줄(가까운 순). 바로 앞 정류장(인덱스 0), 버스가 있는 정류장과 그 양옆 정류장
     * (한 정류장 먼 곳 · 한 정류장 가까운 곳, 있으면)은 늘 남기고, 나머지가 2개 이상 이어지면 한 줄로 접는다
     * (1개면 그대로 둔다). 창 끝(가장 먼 쪽)에 닿은 나머지는 위에 남는 정류장이 없으므로 접지 않고 잘라 낸다.
     * [BusApproachRow.stopsBefore]는 실제 인덱스 + 1.
     */
    fun collapse(shown: List<BusApproachStation>): List<BusApproachRow> {
        fun stopRow(index: Int) = shown[index].let { station ->
            BusApproachRow(
                key = "seq-${station.sequence}",
                name = station.name,
                stopsBefore = index + 1,
                vehicles = station.vehicles,
                passThrough = isPassThrough(station.name),
            )
        }
        val kept = buildSet {
            if (shown.isNotEmpty()) add(0)
            shown.forEachIndexed { index, station ->
                if (station.vehicles.isNotEmpty()) addAll(listOf(index - 1, index, index + 1).filter { it in shown.indices })
            }
        }
        val rows = mutableListOf<BusApproachRow>()
        val run = mutableListOf<Int>()
        fun flush() {
            if (run.size >= 2) {
                rows += BusApproachRow(
                    key = "gap-${shown[run.first()].sequence}",
                    name = "",
                    stopsBefore = null,
                    vehicles = emptyList(),
                    collapsedCount = run.size,
                )
            } else {
                run.forEach { rows += stopRow(it) }
            }
            run.clear()
        }
        shown.indices.forEach { index ->
            if (index in kept) {
                flush()
                rows += stopRow(index)
            } else {
                run += index
            }
        }
        // 창 끝에 닿은 나머지(run)는 버린다.
        return rows
    }

    /**
     * 타임라인: 창 안 정류장을 접어([collapse]) 먼 순으로 뒤집고 맨 아래에 내 정류장([currentStopName])을 붙인다.
     */
    fun timeline(stations: List<BusApproachStation>, currentStopName: String): BusApproachTimeline {
        val shown = window(stations)
        val rows = collapse(shown).asReversed() +
            BusApproachRow(key = "current", name = currentStopName, stopsBefore = null, vehicles = emptyList())
        return BusApproachTimeline(rows, shown.any { it.vehicles.isNotEmpty() })
    }
}
