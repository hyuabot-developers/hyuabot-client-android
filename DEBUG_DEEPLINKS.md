# Debug deep links

Debug builds accept `hyuabot://debug/<route>?<key>=<value>`. The debug host is
handled only when `BuildConfig.DEBUG` is true; release builds continue to use
the existing public routes and ignore this host.

Examples:

```sh
adb shell am start -a android.intent.action.VIEW \
  -d 'hyuabot://debug/shuttle?stop=station&to=terminal'
adb shell am start -a android.intent.action.VIEW \
  -d 'hyuabot://debug/bus-departure-dialog?stopID=216000383&firstRouteID=216000068'
adb shell am start -a android.intent.action.VIEW \
  -d 'hyuabot://debug/building-webview?title=Library&url=https%3A%2F%2Fhyuabot.app'
```

Supported page routes are `home`, `shuttle`, `bus`, `subway`, `cafeteria`,
`reading-room`, `map`, `setting`, `contact`, `calendar`, `inquiry`, and
`campus`. Timetable routes are `shuttle-timetable`, `bus-timetable`, and
`subway-timetable`.

Supported navigation dialogs are `bus-help-dialog`, `bus-stop-info`,
`bus-departure-dialog`, and `bus-route-dialog`. `licenses` opens the open source
licenses screen.

Supported direct sheets are `home-quick-settings`, `bus-quick-settings`,
and `building-webview`. The shuttle sheets are covered by
`hyuabot://debug/shuttle?fixture=`.

Useful arguments include `stopID`, `destinationID`, `from`, `firstRouteID`,
`secondRouteID`, `thirdRouteID`, `routeID`, `seq`, `stationID`, `heading`,
`tab`, `stop`, `to`, `url`, and `title`. Missing or invalid numeric values use
safe preview defaults.

The cafeteria page accepts a debug-only fixture, for example
`hyuabot://debug/cafeteria?state=sheetLocation`. Supported states are `default`,
`tomorrow`, `loading`, `failed`, `emptyMeal`, `emptyDay`, `sheet`, `sheetLocation`,
`reports` (menu report lines and a struck-through sold-out menu), `reportSheet`
(the same, with the report sheet open; reports sent from it are not sent to the server),
and `photos` (rows with a dish photo, without one, and with one that cannot be loaded).
Force-stop the app first when the cafeteria page is already open.

The subway realtime page accepts a debug-only fixture, for example
`hyuabot://debug/subway?state=transfer`. Supported states are `default` (`line4`),
`suin`, `transfer`, `late`, `lateTransfer`, `loading`, `loadingTransfer`, and `error`.
The subway timetable page (`subway-timetable`) supports `default`, `weekend`, `oido`,
`last`, `loading`, and `error`. Force-stop the app first when the page is already open.

The shuttle realtime page accepts a debug-only fixture, for example
`hyuabot://debug/shuttle?fixture=expand`. Supported fixtures are `default` (dormitory, 14:02),
`expand`, `diagram`, `shuttlecock` (15:40, 41 viewers, boarding-check flag), `time` (order mode,
departure clock), `station`, `stationexpand`, `inbound`, `evening` (18:30, Jungang ended, alert on),
`late`, `halt`, `weekend`, `stale`, `loading`, `error`, and the sheets `settings`, `stop`, `via`,
`alarm`, `alt`, and `help`. All of them run through the real display logic with a fixed clock.
Without `fixture=`, `hyuabot://debug/shuttle?stop=station&to=terminal` still opens the live page on that
stop and scrolls to that direction. Force-stop the app first when the page is already open. Check dark
mode and large text with `adb shell cmd uimode night yes` and
`adb shell settings put system font_scale 1.65`.

The shuttle timetable page (`shuttle-timetable`) takes `from` (stop id, default `dormitory_o`) and `to`
(direction key such as `STATION`, `TERMINAL`, `JUNGANG`, `CAMPUS`), for example
`hyuabot://debug/shuttle-timetable?from=station&to=CAMPUS`. With `fixture=` it shows a fixed screen on the
same display logic with a frozen 14:02 weekday clock: `default` (dormitory to Hanyang Univ. at Ansan), `campus`
(Station to campus), `weekend` (weekend tab picked on a weekday), `last` (22:45, next trip is the last),
`via` (via sheet open), `filter` (condition sheet, 12/25 holiday date), `noservice` (weekend tab, Jungang
direction), `noperiod` (2/27 outside any service period), `loading`, and `error`. Dark mode and large text
come from the device settings. Force-stop the app first when the page is already open.

The campus map page accepts a debug-only fixture, for example
`hyuabot://debug/map?state=rooms`. Supported states are `browse`, `list`, `building`, `noguide`,
`search`, `empty`, `loading`, `result`, `sheet`, `searcherror`, `firstload`, and the building catalog
states `noinfo` (a building with no rooms and no guide), `rooms` (room list opened from a building),
`roomsresult` (room list opened from a room result), `recents` (recent searches on an empty query),
and `local` (on-device search). `query=` sets the search text and `building=` the selected building.
Fixtures use a fixed catalog and keep recent searches in memory only. Force-stop the app first when
the page is already open.

The bus realtime page accepts a debug-only fixture, for example
`hyuabot://debug/bus?state=seoul`. Supported states are `default` (`city`), `seoul`,
`suwon`, `campus`, `artist`, `gangnam`, `late`, `loading`, `error`, and the sheets
`settings`, `stop`, `log`, and `help`. The bus timetable page (`bus-timetable`) supports
`default`, `saturday`, `merged`, `empty`, `late`, `loading`, and `error`. The old
`bus-help-dialog`, `bus-stop-info`, `bus-departure-dialog` and `bus-route-dialog` links
are gone; the sheets are part of the bus page now. Force-stop the app first when the page
is already open.
