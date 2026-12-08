package app.kobuggi.hyuabot.ui.bus

/** What the ViewModel publishes when a 15 s poll returns the same arrivals (a new, equal model). */
internal fun BusScreenModel.repolled(): BusScreenModel = copy(tabs = tabs.toMap(), notices = notices.toList())
