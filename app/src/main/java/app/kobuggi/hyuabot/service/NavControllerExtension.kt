package app.kobuggi.hyuabot.service

import androidx.navigation.NavController
import androidx.navigation.NavDirections
import app.kobuggi.hyuabot.ui.navigation.AppNavigator

/** Routes a Safe Args direction through the Compose NavHost (see [AppNavigator]). */
@Suppress("UnusedReceiverParameter")
fun NavController.safeNavigate(direction: NavDirections) {
    AppNavigator.navigate(direction)
}

