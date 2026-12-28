package net.thunderbird.feature.demo.navigation

import kotlinx.serialization.Serializable
import net.thunderbird.core.ui.navigation.Route

@Serializable
sealed interface DemoRoute : Route {
    companion object {
        private const val BASE_PATH = "app://demo"
        const val DEMO_ACCOUNT_ROUTE = "$BASE_PATH/account"
        const val DISPLAY_ROUTE = "$BASE_PATH/display"
    }

    @Serializable
    data class Account(val accountId: String = "") : DemoRoute {
        override val basePath: String = BASE_PATH
        override fun route(): String = DEMO_ACCOUNT_ROUTE
    }

    @Serializable
    data object Display : DemoRoute {
        override val basePath: String = BASE_PATH
        override fun route(): String = DISPLAY_ROUTE
    }
}
