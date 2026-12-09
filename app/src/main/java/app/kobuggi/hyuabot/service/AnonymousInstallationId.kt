package app.kobuggi.hyuabot.service

import android.content.Context
import androidx.core.content.edit
import java.util.UUID

private const val PREFERENCES_NAME = "shuttle_presence"
private const val INSTALLATION_ID_KEY = "anonymous_installation_id"

/**
 * 셔틀 혼잡도 · 문의 · 학식 제보가 함께 쓰는 익명 설치 ID. 처음 부를 때 만들어 저장한다.
 * 이름은 처음 쓴 셔틀 혼잡도 때의 것을 그대로 둔다(이미 저장된 값을 이어 쓰기 위해).
 */
fun anonymousInstallationId(context: Context): String = synchronized(lock) {
    cached ?: context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).let { preferences ->
        preferences.getString(INSTALLATION_ID_KEY, null) ?: UUID.randomUUID().toString().lowercase().also {
            preferences.edit { putString(INSTALLATION_ID_KEY, it) }
        }
    }.also { cached = it }
}

// 여러 곳에서 처음 동시에 불러도 ID를 하나만 만들도록 잠그고, 만든 값은 기억해 둔다.
private val lock = Any()

@Volatile
private var cached: String? = null
