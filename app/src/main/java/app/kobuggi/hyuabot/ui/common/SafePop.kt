package app.kobuggi.hyuabot.ui.common

import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController

/**
 * 이 화면에서 뒤로 가는 동작. 한 화면에서 한 번만 pop한다.
 * 전환 애니메이션 중 뒤로 버튼을 연달아 누르면 두 번째 pop이 탭 루트까지 넘어가는 것을 막는다.
 * NavController는 onCreateView 시점에는 아직 없을 수 있어 누른 시점에 찾는다.
 */
internal fun Fragment.singlePopBack(): () -> Unit {
    var popped = false
    return {
        if (!popped) {
            popped = true
            findNavController().popBackStack()
        }
    }
}
