package app.irouse.android

import java.time.LocalDate
import java.util.Locale

/** Mainland China, State Council notices 国办发明电〔2025〕7号 and 〔2026〕10号.
 * Annual sources and the update procedure are in docs/workdays.md.
 * All comparisons use the alarm's local calendar date, including before first unlock.
 */
internal object ChinaWorkdays {
    const val FIRST_YEAR = 2026
    const val LAST_YEAR = 2027

    private val holidays = setOf(
        20260101..20260103, 20260215..20260223, 20260404..20260406,
        20260501..20260505, 20260619..20260621, 20260925..20260927, 20261001..20261007,
        20270101..20270103, 20270205..20270213, 20270403..20270405,
        20270501..20270505, 20270609..20270609, 20270915..20270915, 20271001..20271007,
    )
    private val makeupDays = setOf(
        20260104, 20260214, 20260228, 20260509, 20260920, 20261010,
        20270131, 20270214, 20270508, 20270926, 20271009,
    )

    fun covered(date: LocalDate) = date.year in FIRST_YEAR..LAST_YEAR

    fun includes(date: LocalDate): Boolean {
        val weekday = date.dayOfWeek.value <= 5
        if (!covered(date)) return weekday
        val key = date.year * 10000 + date.monthValue * 100 + date.dayOfMonth
        return key in makeupDays || (weekday && holidays.none { key in it })
    }

    // Language controls discovery only. Changing it must never reschedule an alarm.
    fun visible(system: Locale?, app: Locale?): Boolean =
        listOfNotNull(system, app).any {
            it.language == "zh" && (it.script.isEmpty() || it.script == "Hans" || it.script == "Hant")
        }
}
