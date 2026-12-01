package app.kobuggi.hyuabot.ui.shuttle

import androidx.compose.runtime.saveable.SaverScope
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShuttleStateSaversTest {
    private val stops = listOf(ShuttleVia("dormitory_o", LocalTime.of(8, 0)), ShuttleVia("station", LocalTime.of(8, 10)))
    private val trip = ShuttleTrip(7, "DH", "10DH", LocalTime.of(8, 0), stops)
    private val chip = ShuttleChip(ShuttleChipKind.Direct, ShuttleChipLabel.Direct)
    private val alarm = ShuttleAlarmSpec(
        boardingStopId = "dormitory_o",
        boardingStopLocation = ShuttleLatLng(37.3, 126.8),
        chip = chip,
        trip = trip,
        alarmKey = "dormitory_o|7",
        departureTimeMillis = 1_000L,
        minutes = 5,
        routeStops = stops.map { it.stop to it.time },
        locations = mapOf("dormitory_o" to ShuttleLatLng(37.3, 126.8)),
        defaultDestinationId = "station",
    )
    private val alt = ShuttleAltRow(
        ShuttleAltSlot.StationCampus, "4-1", ShuttleAltTone.General, ShuttleAltLabel.Dormitory, "한대앞역", 37.0, 126.0,
        listOf(ShuttleAltArrival(5, 3, true, null), ShuttleAltArrival(20, null, false, LocalTime.of(14, 40))),
    )

    private fun roundTrip(sheet: OpenSheet): OpenSheet? = ShuttleStateSavers.decode(requireNotNull(ShuttleStateSavers.encode(sheet)))

    @Test
    fun everySheetPayloadSurvivesTheRoundTrip() {
        val sheets = listOf(
            OpenSheet.Settings,
            OpenSheet.Help,
            OpenSheet.Notice("https://example.com"),
            OpenSheet.Stop(ShuttleStopSpec(ShuttleStop.Station, 37.3, 126.8)),
            OpenSheet.Via(ShuttleViaSpec(chip, "dormitory_o", "station", stops, alarm)),
            OpenSheet.Via(ShuttleViaSpec(chip, "dormitory_o", null, stops, null)),
            OpenSheet.Alarm(alarm),
            OpenSheet.AltStop(ShuttleAltStopSpec(ShuttleStop.Station, 37.3, 126.8, alt)),
        )
        sheets.forEach { assertEquals(it, roundTrip(it)) }
    }

    @Test
    fun garbageBytesRestoreAsClosed() {
        assertNull(ShuttleStateSavers.decode(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun directionSetKeepsKnownKeysOnly() {
        val saver = ShuttleStateSavers.DirectionSetSaver
        val set = setOf(ShuttleDirection.Station, ShuttleDirection.Campus)
        val saved = requireNotNull(with(saver) { SaverScope { true }.save(set) })
        assertEquals(set, saver.restore(saved))
        assertEquals(setOf(ShuttleDirection.Station), saver.restore(arrayListOf(ShuttleDirection.Station.key, "nope")))
    }
}
