package core.domain.util



expect fun Double.format(digits: Int): String

expect fun Long.toMoneyString(): String

expect fun toDateString(month: Int,day: Int): String