package app.kobuggi.hyuabot.ui.shuttle

import androidx.compose.runtime.saveable.Saver
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

// 회전 · 테마 변경 때 셔틀 화면의 열린 시트와 펼친 노선도를 되살리는 Saver.
// 시트 값은 정류장 · 편 정보까지 담고 있어 Java 직렬화로 바이트 배열에 담는다.
// 담지 못하거나(직렬화 불가) 되살리지 못하면(앱 업데이트로 클래스가 바뀜) 시트를 닫은 채로 두고 앱은 계속 동작한다.

internal object ShuttleStateSavers {
    val OpenSheetSaver: Saver<OpenSheet?, ByteArray> = Saver(
        save = { sheet -> sheet?.let(::encode) },
        restore = ::decode,
    )

    /** 노선도를 펼친 방면 → 방면 키 목록. 모르는 키는 건너뛴다. */
    val DirectionSetSaver: Saver<Set<ShuttleDirection>, ArrayList<String>> = Saver(
        save = { directions -> ArrayList(directions.map { it.key }) },
        restore = { keys -> keys.mapNotNull(ShuttleDirection::from).toSet() },
    )

    /** 즐겨찾기 카드의 노선도 펼침(정류장|방면 키). 같은 방면이 여러 정류장에 있을 수 있어 방면만으로는 가를 수 없다. */
    val KeySetSaver: Saver<Set<String>, ArrayList<String>> = Saver(
        save = { keys -> ArrayList(keys) },
        restore = { keys -> keys.toSet() },
    )

    internal fun encode(sheet: OpenSheet): ByteArray? = try {
        ByteArrayOutputStream().also { bytes -> ObjectOutputStream(bytes).use { it.writeObject(sheet) } }.toByteArray()
    } catch (_: Exception) {
        null
    }

    internal fun decode(bytes: ByteArray): OpenSheet? = try {
        ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() as? OpenSheet }
    } catch (_: Exception) {
        null
    }
}
