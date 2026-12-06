package doonv.jettop.ui

import android.annotation.SuppressLint
import android.icu.text.SimpleDateFormat
import android.icu.util.Calendar
import android.icu.util.GregorianCalendar
import android.icu.util.ULocale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLocale
import doonv.jettop.LocalDateType
import doonv.jettop.data.DateType
import java.time.format.DateTimeFormatter

@Composable
fun rememberFullDateFormatter(): DateTimeFormatter {
    val locale = LocalLocale.current.platformLocale
    return remember(locale) {
        DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", locale)
    }
}


@SuppressLint("SimpleDateFormat")
@Composable
fun formatYear(year: Int): String {
    val dateType = LocalDateType.current
    val locale = LocalLocale.current.platformLocale
    return remember(year, dateType, locale) {
        val formatter = when (dateType) {
            DateType.Gregorian -> SimpleDateFormat("y", ULocale.forLocale(locale))
            DateType.Hebrew -> SimpleDateFormat("y", "y=hebr", ULocale("he@calendar=hebrew"))
        }
        formatter.format(GregorianCalendar(year, Calendar.JANUARY, 1).time)
    }
}
