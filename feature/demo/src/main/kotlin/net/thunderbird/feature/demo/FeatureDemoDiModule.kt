package net.thunderbird.feature.demo

import net.thunderbird.feature.demo.domain.DemoAccountCreator
import net.thunderbird.feature.demo.domain.DemoEmailGenerator
import net.thunderbird.feature.demo.domain.DemoManager
import net.thunderbird.feature.demo.domain.DemoMessageInserter
import net.thunderbird.feature.demo.domain.DemoStore
import net.thunderbird.feature.demo.domain.DemoZipParser
import net.thunderbird.feature.demo.navigation.DemoNavigation
import net.thunderbird.feature.demo.navigation.DefaultDemoNavigation
import net.thunderbird.feature.demo.ui.account.DemoAccountViewModel
import net.thunderbird.feature.demo.ui.display.DisplayViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

val featureDemoDiModule = module {
    single<DemoStore> { DemoStore(context = androidContext()) }

    single { DemoZipParser(logger = get()) }

    single {
        DemoMessageInserter(
            messageStoreManager = get(),
            saveMessageDataCreator = get(),
            logger = get(),
        )
    }

    single { DemoEmailGenerator() }

    single {
        DemoAccountCreator(
            accountManager = get(),
            accountDefaultsProvider = get(),
            localFoldersCreator = get(),
            messagingController = get(),
            backendManager = get(),
            unifiedInboxConfigurator = get(),
            avatarMonogramCreator = get(),
            demoStore = get(),
            messageInserter = get(),
            generator = get(),
            context = androidContext(),
            logger = get(),
        )
    }

    single<DemoManager> {
        DemoManager(
            accountCreator = get(),
            accountManager = get(),
            parser = get(),
            inserter = get(),
            generator = get(),
            store = get(),
            backgroundAccountRemover = get(),
            messagingController = get(),
            logger = get(),
        )
    }

    single<DemoNavigation> { DefaultDemoNavigation() }

    viewModel { DemoAccountViewModel(demoManager = get()) }

    viewModel { DisplayViewModel(demoManager = get()) }
}
