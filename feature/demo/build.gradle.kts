plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.demo"
    resourcePrefix = "feature_demo_"
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.ui.navigation)
    implementation(projects.core.ui.compose.common)
    implementation(projects.core.android.common)
    implementation(projects.legacy.core)
    implementation(projects.feature.account.api)
    implementation(projects.feature.account.avatar.api)
    implementation(projects.feature.account.settings.api)
    implementation(projects.feature.mail.account.api)

    implementation(libs.androidx.activity.compose)
    implementation(libs.koin.compose.viewmodel)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
