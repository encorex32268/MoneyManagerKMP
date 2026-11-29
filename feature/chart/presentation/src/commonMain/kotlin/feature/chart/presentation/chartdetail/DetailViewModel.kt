package feature.chart.presentation.chartdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.domain.repository.ExpenseRepository
import core.domain.repository.TypeRepository
import core.domain.date.DateConverter
import core.domain.date.toDayString
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class DetailViewModel(
    private val typeId: Long,
    private val year: Int,
    private val month: Int,
    expenseRepository: ExpenseRepository,
    typeRepository: TypeRepository,
) : ViewModel() {

    private val timeRange = DateConverter.getMonthStartAndEndTime(year = year, month = month)

    val state: StateFlow<DetailState> = combine(
        expenseRepository.getExpenseByTime(
            startTimeOfMonth = timeRange.first,
            endTimeOfMonth = timeRange.second,
        ),
        typeRepository.getTypes(),
    ) { expenses, types ->
        val filtered = expenses
            .filter { it.typeId == typeId && !it.isIncome }
            .sortedByDescending { it.timestamp }
        val matchedType = types.find { it.typeIdTimestamp == typeId } ?: DetailState().type
        val dataGroup = filtered
            .groupBy { it.timestamp.toDayString() }
            .toList()
        DetailState(
            items = dataGroup,
            total = filtered.sumOf { it.cost },
            type = matchedType,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        DetailState(),
    )
}
