package app.kobuggi.hyuabot.service.query

import com.apollographql.apollo.api.Adapter
import com.apollographql.apollo.api.CustomScalarAdapters
import com.apollographql.apollo.api.json.JsonReader
import com.apollographql.apollo.api.json.JsonWriter
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object LocalTimeAdapter: Adapter<LocalTime> {
    override fun fromJson(reader: JsonReader, customScalarAdapters: CustomScalarAdapters): LocalTime {
        return LocalTime.parse(reader.nextString())
    }

    override fun toJson(writer: JsonWriter, customScalarAdapters: CustomScalarAdapters, value: LocalTime) {
        // LocalTime.toString()은 초가 0이면 "HH:mm"만 쓴다. 서버에는 항상 "HH:mm:ss"로 보낸다.
        writer.value(value.format(DateTimeFormatter.ISO_LOCAL_TIME))
    }
}
