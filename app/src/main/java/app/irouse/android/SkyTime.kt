package app.irouse.android

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Only the landscape scrubs time. Vertical gestures still scroll and the picker stays precise. */
@Composable
internal fun SkyTime(
    minutes: Int, depth: Dp, change: (Int) -> Unit, inset: Boolean = false,
    content: @Composable () -> Unit,
) {
    val current by rememberUpdatedState(minutes)
    val update by rememberUpdatedState(change)
    val feedback = LocalHapticFeedback.current
    val motion = LocalMotionEnabled.current
    var dragging by remember { mutableStateOf(false) }
    var displacement by remember { mutableFloatStateOf(0f) }
    val drift = animateFloatAsState(displacement, if (dragging || !motion) snap() else
        spring(dampingRatio = .82f, stiffness = 190f), label = "Sun settles")
    val earlier = stringResource(R.string.time_earlier)
    val later = stringResource(R.string.time_later)
    val hint = stringResource(R.string.sky_scrub)
    var visitor by remember { mutableIntStateOf(0) }
    val secret = stringResource(R.string.sky_secret)
    val time = wallTime(minutes / 60, minutes % 60)
    Box(Modifier.fillMaxWidth()) {
        MorningSky(Modifier.matchParentSize(), depth, reveal = !inset, inset = inset,
            minutes = minutes, drift = drift)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            content()
            Box(
                Modifier.fillMaxWidth().height(depth).clearAndSetSemantics {
                    contentDescription = hint
                    stateDescription = time
                    onClick(secret) { visitor++; true }
                    customActions = listOf(
                        CustomAccessibilityAction(earlier) { change(shiftedMinutes(minutes, -1)); true },
                        CustomAccessibilityAction(later) { change(shiftedMinutes(minutes, 1)); true },
                    )
                }.pointerInput(Unit) { detectTapGestures { visitor++ } }
                .pointerInput(feedback) {
                    val spacing = 13.dp.toPx()
                    var origin = 0
                    var distance = 0f
                    var last = 0
                    fun settle() {
                        dragging = false
                        displacement = 0f
                    }
                    detectHorizontalDragGestures(
                        onDragStart = {
                            origin = current
                            distance = 0f
                            last = 0
                            dragging = true
                        },
                        onDragCancel = { update(origin); settle() },
                        onDragEnd = { settle() },
                    ) { _, dx ->
                        distance += dx
                        displacement = .36f * kotlin.math.tanh(distance / (size.width * .36f))
                        val notch = skyNotches(distance, spacing)
                        if (last != notch) {
                            last = notch
                            val next = shiftedMinutes(origin, notch)
                            update(next)
                            if (next % 15 == 0) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    }
                },
                contentAlignment = Alignment.BottomCenter,
            ) {
                LakeVisitor(visitor, daylight(minutes) < .42f, Modifier.matchParentSize())
                val ink = MaterialTheme.colorScheme.onSurface
                Row(
                    Modifier.padding(bottom = if (inset) 6.dp else 9.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = .87f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    @Composable fun arrow(side: Float) {
                        Canvas(Modifier.size(10.dp)) {
                            val end = center + Offset(side * size.width * .2f, 0f)
                            for (sign in listOf(-1, 1)) drawLine(ink, end,
                                center + Offset(-side * size.width * .15f, sign * size.height * .33f),
                                1.6.dp.toPx(), StrokeCap.Round)
                        }
                    }
                    arrow(-1f)
                    Text(if (dragging) time else hint, color = ink, style = MaterialTheme.typography.labelMedium)
                    arrow(1f)
                }
            }
        }
    }
}
