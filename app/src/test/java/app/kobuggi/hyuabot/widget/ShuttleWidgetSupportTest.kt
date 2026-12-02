package app.kobuggi.hyuabot.widget

import android.app.Application
import android.content.Context
import android.location.Location
import androidx.test.core.app.ApplicationProvider
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ShuttleWidgetQuery
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ShuttleWidgetSupportTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun distanceToReturnsSquaredCoordinateDistance() {
        val stop = ShuttleWidgetQuery.Stop(
            __typename = "ShuttleStop",
            latitude = 2.0,
            longitude = 5.0,
            name = "station",
            timetable = timetable(),
        )
        val location = Location("test").apply {
            latitude = -1.0
            longitude = 1.0
        }

        assertEquals(25.0, ShuttleWidgetSupport.distanceTo(stop, location), 0.0)
    }

    @Test
    fun makeGroupsKeepsUpcomingTimesInStopOrderAndDropsEmptyOrUnknownRows() {
        val groups = ShuttleWidgetSupport.makeGroups(
            context,
            "dormitory_o",
            timetable(
                destination("TERMINAL", entry(9, 30), entry(7, 50)),
                destination("STATION", *listOf(7, 8, 9, 10, 11, 12, 13).map { entry(it, 0) }.toTypedArray()),
                destination("UNKNOWN", entry(9, 0)),
                destination("JUNGANG"),
            ),
            now = LocalTime.of(8, 0),
        )

        assertEquals(
            listOf(
                ShuttleGroup(
                    context.getString(R.string.shuttle_bound_for_station),
                    listOf(8, 9, 10, 11, 12).map { LocalTime.of(it, 0) },
                ),
                ShuttleGroup(context.getString(R.string.shuttle_bound_for_terminal), listOf(LocalTime.of(9, 30))),
            ),
            groups,
        )
        assertEquals(listOf("08:00", "09:00", "10:00", "11:00", "12:00"), groups.first().times)
    }

    @Test
    fun makeGroupsSplitsTheStationCampusBucketLikeTheApp() {
        val groups = ShuttleWidgetSupport.makeGroups(
            context,
            "station",
            timetable(
                destination(
                    "CAMPUS",
                    entry(10, 0, "DH", "DHD"),
                    entry(10, 5, "DY", "DYS"),
                    entry(10, 10, "C", "C"),
                    entry(10, 15, "DJ", "DJD"),
                ),
                // Circular runs are also listed under the terminal bucket at the same time.
                destination("TERMINAL", entry(10, 10, "C", "C"), entry(10, 20, "C", "C")),
                destination("JUNGANG", entry(10, 15, "DJ", "DJD")),
            ),
            now = LocalTime.of(9, 0),
        )

        assertEquals(
            listOf(
                ShuttleGroup(context.getString(R.string.shuttle_bound_for_dormitory), listOf(LocalTime.of(10, 0))),
                ShuttleGroup(context.getString(R.string.shuttle_type_shuttlecock), listOf(LocalTime.of(10, 5))),
                ShuttleGroup(context.getString(R.string.shuttle_type_circular), listOf(LocalTime.of(10, 10), LocalTime.of(10, 20))),
                ShuttleGroup(context.getString(R.string.shuttle_bound_for_jungang_station), listOf(LocalTime.of(10, 15))),
            ),
            groups,
        )
    }

    @Test
    fun makeGroupsDropsRunsThatEndAtShuttlecockIn() {
        val groups = ShuttleWidgetSupport.makeGroups(
            context,
            "shuttlecock_i",
            timetable(destination("CAMPUS", entry(10, 0, "DH", "DHS"), entry(10, 5, "DH", "DHD"))),
            now = LocalTime.of(9, 0),
        )

        assertEquals(
            listOf(ShuttleGroup(context.getString(R.string.shuttle_bound_for_dormitory), listOf(LocalTime.of(10, 5)))),
            groups,
        )
    }

    @Test
    fun makeGroupsFollowsTheFourOClockServiceDay() {
        val entries = destination("CAMPUS", entry(23, 40), entry(23, 55), entry(0, 30), entry(1, 30))
        val lateEvening = ShuttleWidgetSupport.makeGroups(context, "jungang_stn", timetable(entries), now = LocalTime.of(23, 50))
        assertEquals(listOf(LocalTime.of(23, 55), LocalTime.of(0, 30), LocalTime.of(1, 30)), lateEvening.single().departures)

        val afterMidnight = ShuttleWidgetSupport.makeGroups(context, "jungang_stn", timetable(entries), now = LocalTime.of(1, 0))
        assertEquals(listOf(LocalTime.of(1, 30)), afterMidnight.single().departures)
    }

    @Test
    fun groupKeyFollowsTheIosRules() {
        assertEquals("TERMINAL", ShuttleWidgetSupport.groupKey("shuttlecock_o", "TERMINAL", "DY", "DYD"))
        assertEquals("SHUTTLECOCK", ShuttleWidgetSupport.groupKey("terminal", "CAMPUS", "DY", "DYS"))
        assertEquals("DORMITORY", ShuttleWidgetSupport.groupKey("terminal", "CAMPUS", "DY", "DYD"))
        assertEquals("DORMITORY", ShuttleWidgetSupport.groupKey("jungang_stn", "CAMPUS", "DJ", "DJS"))
        assertNull(ShuttleWidgetSupport.groupKey("station", "STATION", "DH", "DHD"))
        assertNull(ShuttleWidgetSupport.groupKey("dormitory_i", "CAMPUS", "DH", "DHD"))
    }

    @Test
    fun nextRefreshIsJustAfterTheEarliestShownDeparture() {
        val groups = listOf(
            ShuttleGroup("A", listOf(LocalTime.of(14, 20), LocalTime.of(14, 40))),
            ShuttleGroup("B", listOf(LocalTime.of(14, 10))),
        )
        assertEquals(
            LocalDateTime.of(2026, 3, 3, 14, 10, 30),
            ShuttleWidgetSupport.nextRefreshAt(groups, LocalDateTime.of(2026, 3, 3, 14, 0)),
        )
        // Never sooner than a minute from now.
        assertEquals(
            LocalDateTime.of(2026, 3, 3, 14, 11, 0),
            ShuttleWidgetSupport.nextRefreshAt(groups, LocalDateTime.of(2026, 3, 3, 14, 10, 0)),
        )
        assertNull(ShuttleWidgetSupport.nextRefreshAt(emptyList(), LocalDateTime.of(2026, 3, 3, 14, 0)))
    }

    @Test
    fun nextRefreshCrossesMidnightOnTheServiceDay() {
        val groups = listOf(ShuttleGroup("A", listOf(LocalTime.of(23, 55), LocalTime.of(0, 10), LocalTime.of(1, 30))))
        assertEquals(
            LocalDateTime.of(2026, 3, 4, 0, 10, 30),
            ShuttleWidgetSupport.nextRefreshAt(groups, LocalDateTime.of(2026, 3, 3, 23, 58)),
        )
        assertEquals(
            LocalDateTime.of(2026, 3, 4, 1, 30, 30),
            ShuttleWidgetSupport.nextRefreshAt(groups, LocalDateTime.of(2026, 3, 4, 1, 0)),
        )
    }

    @Test
    fun stopDisplayNameMapsKnownStopCodesAndKeepsUnknownCode() {
        assertEquals(
            context.getString(R.string.shuttle_tab_dormitory_out),
            ShuttleWidgetSupport.stopDisplayName(context, "dormitory_o"),
        )
        assertEquals(
            context.getString(R.string.shuttle_tab_dormitory_out),
            ShuttleWidgetSupport.stopDisplayName(context, "dormitory_i"),
        )
        assertEquals(
            context.getString(R.string.shuttle_tab_shuttlecock_out),
            ShuttleWidgetSupport.stopDisplayName(context, "shuttlecock_o"),
        )
        assertEquals(
            context.getString(R.string.shuttle_tab_station),
            ShuttleWidgetSupport.stopDisplayName(context, "station"),
        )
        assertEquals(
            context.getString(R.string.shuttle_tab_terminal),
            ShuttleWidgetSupport.stopDisplayName(context, "terminal"),
        )
        assertEquals(
            context.getString(R.string.shuttle_tab_jungang_station),
            ShuttleWidgetSupport.stopDisplayName(context, "jungang_stn"),
        )
        assertEquals(
            context.getString(R.string.shuttle_tab_shuttlecock_in),
            ShuttleWidgetSupport.stopDisplayName(context, "shuttlecock_i"),
        )
        assertEquals("unknown", ShuttleWidgetSupport.stopDisplayName(context, "unknown"))
    }

    @Test
    fun destinationDisplayNameMapsKnownDestinationCodesAndKeepsUnknownCode() {
        assertEquals(
            context.getString(R.string.shuttle_bound_for_station),
            ShuttleWidgetSupport.destinationDisplayName(context, "STATION"),
        )
        assertEquals(
            context.getString(R.string.shuttle_bound_for_terminal),
            ShuttleWidgetSupport.destinationDisplayName(context, "TERMINAL"),
        )
        assertEquals(
            context.getString(R.string.shuttle_bound_for_jungang_station),
            ShuttleWidgetSupport.destinationDisplayName(context, "JUNGANG"),
        )
        assertEquals(
            context.getString(R.string.shuttle_bound_for_dormitory),
            ShuttleWidgetSupport.destinationDisplayName(context, "CAMPUS"),
        )
        assertEquals(
            context.getString(R.string.shuttle_bound_for_dormitory),
            ShuttleWidgetSupport.destinationDisplayName(context, "DORMITORY"),
        )
        assertEquals(
            context.getString(R.string.shuttle_type_shuttlecock),
            ShuttleWidgetSupport.destinationDisplayName(context, "SHUTTLECOCK"),
        )
        assertEquals(
            context.getString(R.string.shuttle_type_circular),
            ShuttleWidgetSupport.destinationDisplayName(context, "CIRCULAR"),
        )
        assertEquals("UNKNOWN", ShuttleWidgetSupport.destinationDisplayName(context, "UNKNOWN"))
    }

    private fun timetable(
        vararg destinations: ShuttleWidgetQuery.Destination,
    ): ShuttleWidgetQuery.Timetable =
        ShuttleWidgetQuery.Timetable(
            __typename = "ShuttleTimetable",
            destination = destinations.toList(),
        )

    private fun destination(
        code: String,
        vararg entries: ShuttleWidgetQuery.Entry,
    ): ShuttleWidgetQuery.Destination =
        ShuttleWidgetQuery.Destination(
            __typename = "ShuttleDestination",
            destination = code,
            entries = entries.toList(),
        )

    private fun entry(hour: Int, minute: Int, tag: String = "DH", routeName: String = "DHD"): ShuttleWidgetQuery.Entry =
        ShuttleWidgetQuery.Entry(
            __typename = "ShuttleTimetableEntry",
            route = ShuttleWidgetQuery.Route(__typename = "ShuttleRoute", tag = tag, name = routeName),
            time = LocalTime.of(hour, minute),
        )
}
