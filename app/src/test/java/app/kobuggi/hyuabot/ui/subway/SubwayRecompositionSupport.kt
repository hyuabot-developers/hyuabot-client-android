package app.kobuggi.hyuabot.ui.subway

import java.time.temporal.ChronoUnit

/** What the ViewModel publishes when a 20 s poll returns the same trains (stamped to the minute, as displayed). */
internal fun SubwayScreenModel.repolled(): SubwayScreenModel = copy(loadedAt = loadedAt.plusSeconds(20).truncatedTo(ChronoUnit.MINUTES))
