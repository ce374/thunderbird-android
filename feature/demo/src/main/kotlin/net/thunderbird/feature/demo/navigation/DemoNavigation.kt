package net.thunderbird.feature.demo.navigation

import androidx.navigation.NavGraphBuilder
import net.thunderbird.core.ui.navigation.Navigation
import net.thunderbird.core.ui.navigation.deepLinkComposable
import net.thunderbird.feature.demo.ui.account.DemoAccountScreen
import net.thunderbird.feature.demo.ui.display.DisplayScreen

interface DemoNavigation : Navigation<DemoRoute>

class DefaultDemoNavigation : DemoNavigation {
    override fun registerRoutes(
        navGraphBuilder: NavGraphBuilder,
        onBack: () -> Unit,
        onFinish: (DemoRoute) -> Unit,
    ) {
        with(navGraphBuilder) {
            deepLinkComposable<DemoRoute.Account>(
                basePath = DemoRoute.DEMO_ACCOUNT_ROUTE,
            ) {
                DemoAccountScreen(
                    onFinish = onFinish,
                    onBack = onBack,
                )
            }

            deepLinkComposable<DemoRoute.Display>(
                basePath = DemoRoute.DISPLAY_ROUTE,
            ) {
                DisplayScreen(
                    onBack = onBack,
                )
            }
        }
    }
}
