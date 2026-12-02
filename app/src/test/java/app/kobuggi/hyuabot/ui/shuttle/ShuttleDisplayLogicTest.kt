package app.kobuggi.hyuabot.ui.shuttle

import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShuttleDisplayLogicTest {
    // 2026-11-25는 수요일, 11-28은 토요일.
    private val wednesday = LocalDateTime.of(2026, 11, 25, 14, 2)

    private fun trip(seq: Int, tag: String, name: String, hh: Int, mm: Int, vararg stops: Pair<String, String>) = ShuttleTrip(
        seq = seq,
        routeTag = tag,
        routeName = name,
        time = LocalTime.of(hh, mm),
        stops = stops.map { (stop, time) -> ShuttleVia(stop, LocalTime.parse(time)) },
    )

    private fun feed(
        stop: ShuttleStop,
        order: List<ShuttleTrip> = emptyList(),
        destinations: Map<ShuttleDirection, List<ShuttleTrip>> = emptyMap(),
    ) = ShuttleStopFeed(stop, 37.0, 126.0, order, destinations)

    private fun build(
        feed: ShuttleStopFeed,
        now: LocalDateTime = wednesday,
        settings: ShuttleSettings = ShuttleSettings(),
        alts: Map<ShuttleAltSlot, List<ShuttleAltRow>> = emptyMap(),
        halted: Boolean = false,
    ) = ShuttleDisplayLogic.build(feed, settings, alts, now, halted)

    private fun runs(count: Int, startHour: Int = 15, tag: String = "DH", name: String = "10DH") =
        (0 until count).map { trip(it + 1, tag, name, startHour, it * 5) }

    private fun cards(model: ShuttleStopModel) = (model.content as ShuttleContent.Directions).cards

    // ───────────────────────── 칩 ─────────────────────────

    private fun chip(stop: ShuttleStop, direction: ShuttleDirection?, tag: String, name: String = "X") =
        ShuttleDisplayLogic.chip(stop, direction, tag, name)

    @Test
    fun directCircularAndJungangChipsFollowTheDirection() {
        val dorm = ShuttleStop.DormitoryOut
        assertEquals(ShuttleChip(ShuttleChipKind.Direct, ShuttleChipLabel.Direct), chip(dorm, ShuttleDirection.Station, "DH"))
        // DY는 terminal 색이지만 글자는 '직행'.
        assertEquals(ShuttleChip(ShuttleChipKind.Terminal, ShuttleChipLabel.Direct), chip(dorm, ShuttleDirection.Terminal, "DY"))
        assertEquals(ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.Circular), chip(dorm, ShuttleDirection.Station, "C"))
        assertEquals(ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.Circular), chip(dorm, ShuttleDirection.Terminal, "CDS"))
        assertEquals(ShuttleChip(ShuttleChipKind.Jungang, ShuttleChipLabel.Jungang), chip(dorm, ShuttleDirection.Jungang, "DJ"))
    }

    @Test
    fun jungangTripInsideTheStationCardIsDirect() {
        // 한대앞 방면 카드 안의 DJ는 '직행'(direct 색).
        assertEquals(
            ShuttleChip(ShuttleChipKind.Direct, ShuttleChipLabel.Direct),
            chip(ShuttleStop.DormitoryOut, ShuttleDirection.Station, "DJ"),
        )
        // 한대앞 → 캠퍼스의 DJ는 중앙역.
        assertEquals(
            ShuttleChip(ShuttleChipKind.Jungang, ShuttleChipLabel.Jungang),
            chip(ShuttleStop.Station, ShuttleDirection.Campus, "DJ"),
        )
    }

    @Test
    fun inboundStopsColourByRouteNameSuffix() {
        assertEquals(
            ShuttleChip(ShuttleChipKind.Terminal, ShuttleChipLabel.Shuttlecock),
            chip(ShuttleStop.Terminal, ShuttleDirection.Campus, "DH", "10S"),
        )
        assertEquals(
            ShuttleChip(ShuttleChipKind.Fallback, ShuttleChipLabel.Dormitory),
            chip(ShuttleStop.JungangStation, ShuttleDirection.Campus, "DH", "10D"),
        )
    }

    @Test
    fun orderModeChipsAreDestinationNames() {
        val dorm = ShuttleStop.DormitoryOut
        assertEquals(ShuttleChip(ShuttleChipKind.Direct, ShuttleChipLabel.Station), chip(dorm, null, "DH"))
        assertEquals(ShuttleChip(ShuttleChipKind.Terminal, ShuttleChipLabel.Terminal), chip(dorm, null, "DY"))
        assertEquals(ShuttleChip(ShuttleChipKind.Jungang, ShuttleChipLabel.Jungang), chip(dorm, null, "DJ"))
        assertEquals(ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.Circular), chip(dorm, null, "C"))
        assertEquals(ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.ShuttlecockFinish), chip(dorm, null, "CDS"))
    }

    // ───────────────────────── 04:00 운행일 ─────────────────────────

    @Test
    fun timesBeforeFourAmSortAfterTheEvening() {
        assertTrue(
            ShuttleDisplayLogic.serviceSeconds(LocalTime.of(0, 30)) > ShuttleDisplayLogic.serviceSeconds(LocalTime.of(23, 50)),
        )
        assertTrue(
            ShuttleDisplayLogic.serviceSeconds(LocalTime.of(4, 0)) < ShuttleDisplayLogic.serviceSeconds(LocalTime.of(23, 50)),
        )
    }

    @Test
    fun beforeFourAmIsStillYesterdaysServiceDay() {
        // 토요일 03:59는 아직 금요일 운행일, 04:00부터 토요일.
        assertFalse(ShuttleDisplayLogic.isWeekend(LocalDateTime.of(2026, 11, 28, 3, 59)))
        assertTrue(ShuttleDisplayLogic.isWeekend(LocalDateTime.of(2026, 11, 28, 4, 0)))
        // 월요일 03:59는 아직 일요일.
        assertTrue(ShuttleDisplayLogic.isWeekend(LocalDateTime.of(2026, 11, 30, 3, 59)))
    }

    @Test
    fun aPastMidnightTripIsUpcomingAtElevenFiftyButGoneAfterItDeparts() {
        val late = listOf(trip(1, "DH", "10DH", 0, 30), trip(2, "DH", "10DH", 23, 40))
        val feed = feed(ShuttleStop.Terminal, destinations = mapOf(ShuttleDirection.Campus to late))
        val at2350 = build(feed, LocalDateTime.of(2026, 11, 25, 23, 50))
        // 23:40은 지났고 00:30만 남는다.
        assertEquals(listOf(LocalTime.of(0, 30)), cards(at2350).single().rows.map { it.trip.time })
        assertEquals(40, cards(at2350).single().rows.single().minutes)
        // 00:40에는 둘 다 지나 정류장 전체가 끝난 상태(Late)다.
        val at0040 = build(feed, LocalDateTime.of(2026, 11, 26, 0, 40))
        assertFalse((at0040.content as ShuttleContent.OtherTransitOnly).halted)
    }

    // ───────────────────────── 방면 · 행 수 ─────────────────────────

    @Test
    fun outboundStopsHaveThreeDirectionsWithThreeRows() {
        val destinations = ShuttleStop.DormitoryOut.directions.associateWith { runs(5) }
        val model = build(feed(ShuttleStop.DormitoryOut, destinations = destinations))
        assertEquals(
            listOf(ShuttleDirection.Station, ShuttleDirection.Terminal, ShuttleDirection.Jungang),
            cards(model).map { it.direction },
        )
        assertTrue(cards(model).all { it.rows.size == 3 })
    }

    @Test
    fun stationShowsCampusFirstWithThreeRowsPerCard() {
        val destinations = ShuttleStop.Station.directions.associateWith { runs(10) }
        val cards = cards(build(feed(ShuttleStop.Station, destinations = destinations)))
        assertEquals(
            listOf(ShuttleDirection.Campus, ShuttleDirection.Terminal, ShuttleDirection.Jungang),
            cards.map { it.direction },
        )
        assertEquals(listOf(3, 3, 3), cards.map { it.rows.size })
    }

    @Test
    fun inboundStopsHaveOnlyTheCampusCardWithSevenRows() {
        val feed = feed(ShuttleStop.JungangStation, destinations = mapOf(ShuttleDirection.Campus to runs(12)))
        assertEquals(listOf(7), cards(build(feed)).map { it.rows.size })
    }

    @Test
    fun orderModeShowsOneCardWithAtMostEightRows() {
        val feed = feed(ShuttleStop.DormitoryOut, order = runs(12), destinations = mapOf(ShuttleDirection.Station to runs(3)))
        val model = build(feed, settings = ShuttleSettings(orderMode = true))
        val order = (model.content as ShuttleContent.Order).card
        assertEquals(8, order.rows.size)
        assertEquals(ShuttleStop.DormitoryOut.directions, order.links)
        // 히어로는 '다음 셔틀' 한 칸.
        assertEquals(1, model.hero.size)
        assertNull(model.hero.single().direction)
    }

    // ───────────────────────── 끝남 · 운행 없음 ─────────────────────────

    @Test
    fun endedAndNoServiceDifferByTheUnfilteredDay() {
        val past = listOf(trip(1, "DH", "10DH", 9, 0))
        val destinations = mapOf(
            ShuttleDirection.Station to runs(2),
            ShuttleDirection.Terminal to past,
            ShuttleDirection.Jungang to emptyList(),
        )
        val model = build(feed(ShuttleStop.DormitoryOut, destinations = destinations))
        val byDirection = cards(model).associateBy { it.direction }
        assertEquals(ShuttleDirectionStatus.Running, byDirection.getValue(ShuttleDirection.Station).status)
        assertEquals(ShuttleDirectionStatus.Ended, byDirection.getValue(ShuttleDirection.Terminal).status)
        assertEquals(ShuttleDirectionStatus.NoService, byDirection.getValue(ShuttleDirection.Jungang).status)
        // 끝난 방면 · 운행 없는 방면은 카드를 남기되 히어로에서 뺀다.
        assertEquals(listOf(ShuttleDirection.Station), model.hero.map { it.direction })
        assertTrue(byDirection.getValue(ShuttleDirection.Terminal).rows.isEmpty())
    }

    @Test
    fun everyDirectionEndedIsTheLateState() {
        val past = listOf(trip(1, "DH", "10DH", 9, 0))
        val destinations = ShuttleStop.DormitoryOut.directions.associateWith { past }
        val model = build(feed(ShuttleStop.DormitoryOut, destinations = destinations))
        val content = model.content as ShuttleContent.OtherTransitOnly
        assertFalse(content.halted)
        assertTrue(model.hero.isEmpty())
    }

    @Test
    fun serverHaltFlagIsHaltEvenWhenTripsExistAndOnWeekends() {
        val destinations = ShuttleStop.DormitoryOut.directions.associateWith { runs(2) }
        val stopFeed = feed(ShuttleStop.DormitoryOut, destinations = destinations)
        val weekday = build(stopFeed, halted = true)
        assertTrue((weekday.content as ShuttleContent.OtherTransitOnly).halted)
        assertTrue(weekday.hero.isEmpty())
        val saturday = build(feed(ShuttleStop.DormitoryOut), LocalDateTime.of(2026, 11, 28, 14, 0), halted = true)
        assertTrue((saturday.content as ShuttleContent.OtherTransitOnly).halted)
    }

    @Test
    fun noServiceOnEveryDirectionOnAWeekdayWithoutTheServerFlagIsNotHalt() {
        val model = build(feed(ShuttleStop.DormitoryOut))
        assertTrue(model.content is ShuttleContent.Directions)
        assertTrue(cards(model).all { it.status == ShuttleDirectionStatus.NoService })
    }

    @Test
    fun noServiceOnEveryDirectionOnAWeekendStaysAsOrdinaryCards() {
        val saturday = LocalDateTime.of(2026, 11, 28, 14, 0)
        val model = build(feed(ShuttleStop.DormitoryOut), saturday)
        assertTrue(model.isWeekend)
        assertTrue(cards(model).all { it.status == ShuttleDirectionStatus.NoService })
    }

    // ───────────────────────── 막차 · 시간 ─────────────────────────

    @Test
    fun lastRunIsTheLastOfTheWholeRemainingListNotOfTheShownRows() {
        // 5편 남고 3편만 보이면 막차 표시가 없다.
        val five = build(feed(ShuttleStop.DormitoryOut, destinations = mapOf(ShuttleDirection.Station to runs(5))))
        assertTrue(cards(five).first().rows.none { it.isLast })
        // 2편이 남으면 두 번째가 막차다.
        val two = build(feed(ShuttleStop.DormitoryOut, destinations = mapOf(ShuttleDirection.Station to runs(2))))
        assertEquals(listOf(false, true), cards(two).first().rows.map { it.isLast })
    }

    @Test
    fun remainingMinutesTruncateAndSoonMeansOneMinuteOrLess() {
        val now = LocalDateTime.of(2026, 11, 25, 14, 0, 30)
        val trips = listOf(trip(1, "DH", "10DH", 14, 1), trip(2, "DH", "10DH", 14, 10))
        val rows = cards(build(feed(ShuttleStop.Terminal, destinations = mapOf(ShuttleDirection.Campus to trips)), now)).single().rows
        assertEquals(listOf(0, 9), rows.map { it.minutes })
        assertEquals(listOf(true, false), rows.map { it.isSoon })
    }

    @Test
    fun aTripOnTheCurrentSecondIsStillShown() {
        val now = LocalDateTime.of(2026, 11, 25, 14, 10, 0)
        val trips = listOf(trip(1, "DH", "10DH", 14, 10))
        val card = cards(build(feed(ShuttleStop.Terminal, destinations = mapOf(ShuttleDirection.Campus to trips)), now)).single()
        assertEquals(ShuttleDirectionStatus.Running, card.status)
        assertEquals(0, card.rows.single().minutes)
    }

    @Test
    fun shuttlecockOutDyTripNeedsABoardingCheck() {
        val trips = listOf(trip(1, "DY", "10DY", 15, 0), trip(2, "DH", "10DH", 15, 5))
        val feed = feed(ShuttleStop.ShuttlecockOut, destinations = mapOf(ShuttleDirection.Terminal to trips))
        val rows = cards(build(feed)).first { it.direction == ShuttleDirection.Terminal }.rows
        assertEquals(listOf(true, false), rows.map { it.needsBoardingCheck })
    }

    // ───────────────────────── 히어로 ─────────────────────────

    @Test
    fun heroHasOneCellPerRunningDirectionUpToThree() {
        val destinations = ShuttleStop.Station.directions.associateWith { runs(2) }
        val model = build(feed(ShuttleStop.Station, destinations = destinations))
        assertEquals(3, model.hero.size)
        assertEquals(ShuttleDirection.Campus, model.hero.first().direction)
        val inbound = build(feed(ShuttleStop.Terminal, destinations = mapOf(ShuttleDirection.Campus to runs(2))))
        assertEquals(1, inbound.hero.size)
    }

    // ───────────────────────── 경유 · 노선도 · 다른 교통편 ─────────────────────────

    @Test
    fun viaStopsStartAtBoardingAndEndAtTheDirectionEnd() {
        val trip = trip(
            1, "DJ", "10DJ", 15, 0,
            "dormitory_o" to "15:00:00", "shuttlecock_o" to "15:02:00", "station" to "15:10:00",
            "terminal" to "15:20:00", "jungang_stn" to "15:30:00",
        )
        val toStation = ShuttleDisplayLogic.viaStops(ShuttleStop.ShuttlecockOut, ShuttleDirection.Station, trip)
        assertEquals(listOf("shuttlecock_o", "station"), toStation.map { it.stop })
        val toCampus = ShuttleDisplayLogic.viaStops(ShuttleStop.DormitoryOut, null, trip)
        assertEquals(5, toCampus.size)
    }

    @Test
    fun routeStripKeepsBoardingNextSecondLastAndEndWhenTooLong() {
        val via = listOf("a", "b", "c", "d", "e", "f").map { ShuttleVia(it, LocalTime.NOON) }
        assertEquals(listOf("a", "b", "e", "f"), ShuttleDisplayLogic.stripStops(via).map { it.stop })
        assertEquals(via.take(4), ShuttleDisplayLogic.stripStops(via.take(4)))
    }

    @Test
    fun matrixCollapsesSameRoutesAndOrdersColumnsAlongTheRoute() {
        val direct = trip(1, "DH", "10DH", 15, 0, "dormitory_o" to "15:00:00", "shuttlecock_o" to "15:02:00", "station" to "15:10:00")
        val directLater = trip(2, "DH", "10DH", 16, 0, "dormitory_o" to "16:00:00", "shuttlecock_o" to "16:02:00", "station" to "16:10:00")
        val circular = trip(3, "C", "10C", 15, 30, "dormitory_o" to "15:30:00", "station" to "15:40:00")
        val matrix = ShuttleDisplayLogic.matrix(
            ShuttleStop.DormitoryOut,
            ShuttleDirection.Station,
            listOf(directLater, circular, direct),
        )
        assertNotNull(matrix)
        assertEquals(listOf("dormitory_o", "shuttlecock_o", "station"), matrix!!.columns)
        assertEquals(2, matrix.rows.size)
        assertEquals(ShuttleChipKind.Direct, matrix.rows.first().chip.kind)
    }

    @Test
    fun altRowsFollowTheSlotsOfTheCardAndTheSetting() {
        val row = ShuttleAltRow(
            ShuttleAltSlot.DormitoryStation, "10-1", ShuttleAltTone.General, ShuttleAltLabel.SangnoksuToward,
            "한양대컨벤션센터", 37.0, 126.0, listOf(ShuttleAltArrival(7, 4, true, null)),
        )
        val alts = mapOf(ShuttleAltSlot.DormitoryStation to listOf(row))
        val destinations = ShuttleStop.DormitoryOut.directions.associateWith { runs(2) }
        val feed = feed(ShuttleStop.DormitoryOut, destinations = destinations)
        val on = cards(build(feed, alts = alts)).associateBy { it.direction }
        assertEquals(listOf(row), on.getValue(ShuttleDirection.Station).alts)
        assertTrue(on.getValue(ShuttleDirection.Terminal).alts.isEmpty())
        val off = cards(build(feed, settings = ShuttleSettings(showAlt = false), alts = alts))
        assertTrue(off.all { it.alts.isEmpty() })
    }

    @Test
    fun stationToCampusCardKeepsTheFourDashOneRowBeforeTheTenDashOneRow() {
        fun alt(badge: String, label: ShuttleAltLabel) = ShuttleAltRow(
            ShuttleAltSlot.StationCampus, badge, ShuttleAltTone.General, label, "한대앞역", 37.0, 126.0, emptyList(),
        )
        val four = alt("4-1", ShuttleAltLabel.Dormitory)
        val ten = alt("10-1", ShuttleAltLabel.SangnoksuFrom)
        val alts = mapOf(ShuttleAltSlot.StationCampus to listOf(four, ten))
        val feed = feed(ShuttleStop.Station, destinations = ShuttleStop.Station.directions.associateWith { runs(1) })
        val campus = cards(build(feed, alts = alts)).single { it.direction == ShuttleDirection.Campus }
        assertEquals(listOf("4-1", "10-1"), campus.alts.map { it.badge })
        val halted = build(feed, alts = alts, halted = true).content as ShuttleContent.OtherTransitOnly
        assertEquals(listOf("4-1", "10-1"), halted.alts.map { it.badge })
    }

    @Test
    fun altArrivalKeepsServerMinutesAndDrawsTheClockFromThem() {
        val now = LocalDateTime.of(2026, 3, 3, 14, 0)
        assertEquals(
            ShuttleAltArrival(7, 4, true, null),
            ShuttleDisplayLogic.altArrival(7, 4, true, LocalTime.of(13, 50), travelMinutes = 12, now = now),
        )
    }

    @Test
    fun altArrivalAddsTravelMinutesToTheOriginDepartureWhenThereAreNoMinutes() {
        val now = LocalDateTime.of(2026, 3, 3, 14, 0)
        // 13:55 from the origin + 12 minutes = 14:07 at this stop, 7 minutes from now.
        assertEquals(
            ShuttleAltArrival(7, null, false, LocalTime.of(14, 7)),
            ShuttleDisplayLogic.altArrival(null, null, false, LocalTime.of(13, 55), travelMinutes = 12, now = now),
        )
        // Arriving exactly now is still shown.
        assertEquals(
            ShuttleAltArrival(0, null, false, LocalTime.of(14, 0)),
            ShuttleDisplayLogic.altArrival(null, null, false, LocalTime.of(13, 48), travelMinutes = 12, now = now),
        )
    }

    @Test
    fun altArrivalDropsArrivalsThatAlreadyPassedOrHaveNoTime() {
        val now = LocalDateTime.of(2026, 3, 3, 14, 0)
        assertNull(ShuttleDisplayLogic.altArrival(null, null, false, LocalTime.of(13, 40), travelMinutes = 12, now = now))
        assertNull(ShuttleDisplayLogic.altArrival(null, null, false, null, travelMinutes = 12, now = now))
    }

    @Test
    fun altRowNextIsTheEarliestArrivalNotTheFirstRealtimeOne() {
        val row = ShuttleAltRow(
            ShuttleAltSlot.Dormitory80, "80A", ShuttleAltTone.Trunk, ShuttleAltLabel.TechnoPark,
            "한양대컨벤션센터", 37.0, 126.0,
            listOf(ShuttleAltArrival(18, 9, true, null), ShuttleAltArrival(5, null, false, LocalTime.of(14, 5))),
        )
        assertEquals(5, row.next?.minutes)
        assertNull(row.copy(arrivals = listOf(ShuttleAltArrival(null, null, false, null))).next)
    }

    @Test
    fun presenceLevelFollowsRemainingSeatsAgainstFortyFive() {
        assertEquals(ShuttlePresenceLevel.Relaxed, ShuttlePresence(19).level)
        assertEquals(ShuttlePresenceLevel.Normal, ShuttlePresence(20).level)
        assertEquals(ShuttlePresenceLevel.Normal, ShuttlePresence(34).level)
        assertEquals(ShuttlePresenceLevel.Crowded, ShuttlePresence(35).level)
    }

    // ───────────────────────── 즐겨찾기 ─────────────────────────

    @Test
    fun favoriteKeysParseOnlyDirectionsTheStopHas() {
        assertEquals(ShuttleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station), ShuttleFavorite.from("dormitory_o|STATION"))
        assertEquals("dormitory_o|STATION", ShuttleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station).key)
        // 예술인 정류장에는 한대앞 방면 카드가 없다.
        assertNull(ShuttleFavorite.from("terminal|STATION"))
        assertNull(ShuttleFavorite.from("unknown|CAMPUS"))
        assertNull(ShuttleFavorite.from("dormitory_o"))
    }

    @Test
    fun favoriteListFollowsStopChipThenCardOrder() {
        val list = ShuttleFavorite.list(setOf("station|JUNGANG", "dormitory_o|TERMINAL", "station|CAMPUS", "dormitory_o|STATION", "bad"))
        assertEquals(
            listOf(
                ShuttleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station),
                ShuttleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Terminal),
                ShuttleFavorite(ShuttleStop.Station, ShuttleDirection.Campus),
                ShuttleFavorite(ShuttleStop.Station, ShuttleDirection.Jungang),
            ),
            list,
        )
    }

    @Test
    fun favoriteCardsMatchTheStopScreenCards() {
        val dorm = feed(ShuttleStop.DormitoryOut, destinations = mapOf(ShuttleDirection.Station to runs(5)))
        val station = feed(ShuttleStop.Station, destinations = mapOf(ShuttleDirection.Campus to runs(2, tag = "DH", name = "10DH")))
        val favorites = listOf(
            ShuttleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station),
            ShuttleFavorite(ShuttleStop.Station, ShuttleDirection.Campus),
        )
        val result = ShuttleDisplayLogic.favoriteCards(
            mapOf(ShuttleStop.DormitoryOut to dorm, ShuttleStop.Station to station), favorites, ShuttleSettings(), emptyMap(), wednesday,
        )
        assertEquals(favorites, result.map { it.favorite })
        assertEquals(cards(build(dorm)).first { it.direction == ShuttleDirection.Station }, result[0].card)
        assertEquals(ShuttleStop.Station, result[1].model.stop)
        assertTrue(result[1].model.hero.isEmpty())
    }

    @Test
    fun favoriteCardOfAFinishedStopIsEndedInsteadOfOtherTransit() {
        // 14:02에 모든 편이 지난 정류장: 정류장 화면은 '다른 교통편'만, 즐겨찾기 카드는 '오늘 운행이 끝났어요'.
        val dorm = feed(ShuttleStop.DormitoryOut, destinations = mapOf(ShuttleDirection.Station to runs(2, startHour = 9)))
        assertTrue(build(dorm).content is ShuttleContent.OtherTransitOnly)
        val card = ShuttleDisplayLogic.favoriteCards(
            mapOf(ShuttleStop.DormitoryOut to dorm),
            listOf(ShuttleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station)),
            ShuttleSettings(), emptyMap(), wednesday,
        ).single().card
        assertEquals(ShuttleDirectionStatus.Ended, card.status)
        assertTrue(card.rows.isEmpty())
    }

    @Test
    fun favoriteCardOnAHaltDayHasNoRowsEvenWithTrips() {
        val dorm = feed(ShuttleStop.DormitoryOut, destinations = mapOf(ShuttleDirection.Station to runs(3)))
        val card = ShuttleDisplayLogic.favoriteCards(
            mapOf(ShuttleStop.DormitoryOut to dorm),
            listOf(ShuttleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station)),
            ShuttleSettings(), emptyMap(), wednesday, halted = true,
        ).single().card
        assertEquals(ShuttleDirectionStatus.NoService, card.status)
        assertTrue(card.rows.isEmpty())
    }

    @Test
    fun favoriteCardsStayDirectionCardsInOrderModeAndSkipMissingStops() {
        val dorm = feed(ShuttleStop.DormitoryOut, destinations = mapOf(ShuttleDirection.Station to runs(5)))
        val result = ShuttleDisplayLogic.favoriteCards(
            mapOf(ShuttleStop.DormitoryOut to dorm),
            listOf(ShuttleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station), ShuttleFavorite(ShuttleStop.Terminal, ShuttleDirection.Campus)),
            ShuttleSettings(orderMode = true), emptyMap(), wednesday,
        )
        assertEquals(1, result.size)
        assertEquals(ShuttleDirection.Station, result.single().card.direction)
        assertEquals(3, result.single().card.rows.size)
        assertTrue(result.single().card.rows.all { it.direction == ShuttleDirection.Station })
    }
}
