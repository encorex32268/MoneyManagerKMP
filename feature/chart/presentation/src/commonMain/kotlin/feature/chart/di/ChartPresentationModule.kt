package feature.chart.di

import feature.chart.presentation.ChartViewModel
import feature.chart.presentation.chartdetail.DetailViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val chartPresentationModule = module {
    viewModelOf(::ChartViewModel)
    viewModel { (typeId: Long, year: Int, month: Int) ->
        DetailViewModel(
            typeId = typeId,
            year = year,
            month = month,
            expenseRepository = get(),
            typeRepository = get(),
        )
    }
}
