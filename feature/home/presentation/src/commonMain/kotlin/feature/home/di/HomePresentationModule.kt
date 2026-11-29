package feature.home.di

import feature.home.presentation.HomeViewModel
import feature.home.presentation.add.AddViewModel
import feature.home.presentation.add.type.TypeViewModel
import feature.home.presentation.add.type.category.TypeCategoryEditViewModel
import feature.home.presentation.edit.EditExpenseViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val homePresentationModule = module {
    viewModel {
        HomeViewModel(
            repository = get(),
            spendingLimitRepository = get(),
            keySettings = get(),
        )
    }
    viewModel { params ->
        AddViewModel(
            expenseId = params.getOrNull(),
            repository = get(),
            typeRepository = get()
        )
    }
    viewModel { (expenseId: String) ->
        EditExpenseViewModel(
            expenseId = expenseId,
            repository = get(),
            typeRepository = get()
        )
    }
    viewModelOf(::TypeViewModel)
    viewModel { (typeId: String) ->
        TypeCategoryEditViewModel(
            typeId = typeId,
            repository = get()
        )
    }
}
