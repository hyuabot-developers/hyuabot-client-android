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

Supported navigation dialogs are `shuttle-stop-dialog`,
`shuttle-help-dialog`, `shuttle-timetable-dialog`,
`shuttle-timetable-filter-dialog`, `bus-help-dialog`, `bus-stop-info`,
`bus-departure-dialog`, and `bus-route-dialog`. `licenses` opens the open source
licenses screen.

Supported direct sheets are `home-quick-settings`, `bus-quick-settings`,
`shuttle-quick-settings`, `shuttle-via`, and `building-webview`.

Useful arguments include `stopID`, `destinationID`, `firstRouteID`,
`secondRouteID`, `thirdRouteID`, `routeID`, `seq`, `stationID`, `heading`,
`tab`, `stop`, `to`, `url`, and `title`. Missing or invalid numeric values use
safe preview defaults.

The cafeteria page accepts a debug-only fixture, for example
`hyuabot://debug/cafeteria?state=sheetLocation`. Supported states are `default`,
`tomorrow`, `loading`, `failed`, `emptyMeal`, `emptyDay`, `sheet`, and
`sheetLocation`. Force-stop the app first when the cafeteria page is already open.

The subway realtime page accepts a debug-only fixture, for example
`hyuabot://debug/subway?state=transfer`. Supported states are `default` (`line4`),
`suin`, `transfer`, `late`, `lateTransfer`, `loading`, `loadingTransfer`, and `error`.
The subway timetable page (`subway-timetable`) supports `default`, `weekend`, `oido`,
`last`, `loading`, and `error`. Force-stop the app first when the page is already open.

The bus realtime page accepts a debug-only fixture, for example
`hyuabot://debug/bus?state=seoul`. Supported states are `default` (`city`), `seoul`,
`suwon`, `campus`, `artist`, `gangnam`, `late`, `loading`, `error`, and the sheets
`settings`, `stop`, `log`, and `help`. The bus timetable page (`bus-timetable`) supports
`default`, `saturday`, `merged`, `empty`, `late`, `loading`, and `error`. The old
`bus-help-dialog`, `bus-stop-info`, `bus-departure-dialog` and `bus-route-dialog` links
are gone; the sheets are part of the bus page now. Force-stop the app first when the page
is already open.
