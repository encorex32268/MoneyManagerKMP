package core.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Immutable
sealed interface UiText {
    data class DynamicString(val value: String) : UiText
    data class StringResourceId(
        val id: StringResource,
        val args: List<Any> = emptyList()
    ) : UiText

    @Composable
    fun asString(): String {
        return when (this) {
            is DynamicString -> value
            is StringResourceId -> stringResource(
                resource = id,
                formatArgs = args.toTypedArray()
            )
        }
    }
}