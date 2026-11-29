package feature.analytics.di

import feature.analytics.presentation.AnalyticsViewModel
import feature.analytics.presentation.backup.BackupViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val analyticsPresentationModule = module {
    viewModel {
        AnalyticsViewModel(
            repository = get()
        )
    }
    viewModelOf(::BackupViewModel)
}
