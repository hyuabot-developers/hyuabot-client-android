package app.kobuggi.hyuabot.util

import androidx.navigation.NavController
import androidx.navigation.NavDirections
import app.kobuggi.hyuabot.ui.navigation.AppNavigator

object NavControllerExtension {
    @Suppress("UnusedReceiverParameter")
    fun NavController.safeNavigate(directions: NavDirections) {
        AppNavigator.navigate(directions)
    }

}
