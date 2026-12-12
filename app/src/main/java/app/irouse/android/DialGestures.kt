package app.irouse.android

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

/** Each notch is relative to the draft, so a precise 06:53 can always be recovered by sliding back. */
internal fun shiftedMinutes(initial: Int, notches: Int): Int = Math.floorMod(initial + notches * 5, 1440)

internal fun skyNotches(distance: Float, spacing: Float): Int =
    (abs(distance) / spacing).roundToInt() * if (distance < 0) -1 else 1

/** A continuous clockwise turn, including the wrap at twelve. No progress from jumps across the dial. */
internal class Winding {
    private var last = 0f
    var turn = 0f
        private set

    fun move(angle: Float): Boolean {
        val difference = angle - last
        val delta = difference - kotlin.math.round(difference)
        if (abs(delta) > .22f) return false
        turn = (turn + delta).coerceIn(0f, 1f)
        last = angle
        return true
    }

    val complete get() = turn >= .955f && abs(last) <= .055f
}

internal fun angleFromTop(x: Float, y: Float) = (kotlin.math.atan2(x, -y) / (2 * PI)).toFloat()

// Stylized dawn/dusk transitions, independent of location and the phone's current display theme.
internal fun daylight(minutes: Int): Float =
    minOf((minutes - 270) / 150f, (1200 - minutes) / 150f).coerceIn(0f, 1f)

/** Keep the fourth sun lit throughout the long break. The next work session begins a new cycle. */
internal fun litSuns(rounds: Int, resting: Boolean): Int =
    if (resting && rounds > 0) (rounds - 1) % 4 + 1 else rounds % 4
