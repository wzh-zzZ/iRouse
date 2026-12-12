package app.irouse.android

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

private val Day = lightColorScheme(
    primary = Color(0xFF87500B), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE9C7), onPrimaryContainer = Color(0xFF482900),
    secondary = Color(0xFF5F594E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1EFEB), onSecondaryContainer = Color(0xFF282521),
    background = Color(0xFFF6F5F3), onBackground = Color(0xFF201D19),
    surface = Color.White, onSurface = Color(0xFF201D19),
    surfaceVariant = Color(0xFFF1EFEB), onSurfaceVariant = Color(0xFF625E58),
    surfaceContainer = Color(0xFFF7F5F1), surfaceContainerHigh = Color(0xFFF0EEE9),
    outline = Color(0xFF827C72), outlineVariant = Color(0xFFE8E4DD),
    error = Color(0xFF9B3425), onError = Color.White,
)

private val Night = darkColorScheme(
    primary = Color(0xFFFFCB84), onPrimary = Color(0xFF382000),
    primaryContainer = Color(0xFF493019), onPrimaryContainer = Color(0xFFFFE1B6),
    secondary = Color(0xFFCFC5B5), onSecondary = Color(0xFF312C24),
    secondaryContainer = Color(0xFF302D28), onSecondaryContainer = Color(0xFFF4EEE5),
    background = Color(0xFF131210), onBackground = Color(0xFFF8F3EB),
    surface = Color(0xFF201E1B), onSurface = Color(0xFFF8F3EB),
    surfaceVariant = Color(0xFF302D28), onSurfaceVariant = Color(0xFFCDC4B7),
    surfaceContainer = Color(0xFF25221E), surfaceContainerHigh = Color(0xFF2E2A25),
    outline = Color(0xFF9C9183), outlineVariant = Color(0xFF39342C),
    error = Color(0xFFFFB4A5), onError = Color(0xFF59170B),
)

private data class DawnColors(
    val panel: Color,
    val halo: Color,
    val edge: Color,
    val action: Color,
    val ink: Color,
    val sun: Color,
)

private val DayDawn = DawnColors(
    panel = Color(0xFFFFF9EF), halo = Color(0xFFFFE4B7), edge = Color(0xFFF0DBBC),
    action = Color(0xFFFFC875), ink = Color(0xFF362100), sun = Color(0xFFD78C32),
)
private val NightDawn = DawnColors(
    panel = Color(0xFF252019), halo = Color(0xFF49301C), edge = Color(0xFF57412C),
    action = Color(0xFFFFC875), ink = Color(0xFF362100), sun = Color(0xFFF1AA56),
)
private val LocalDawn = staticCompositionLocalOf { DayDawn }

internal val ContentWidth = 600.dp

@Composable
fun RouseTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val motion = (rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f) > 0f
    CompositionLocalProvider(
        LocalDawn provides if (dark) NightDawn else DayDawn,
        LocalMotionEnabled provides motion,
    ) {
        MaterialTheme(
            colorScheme = if (dark) Night else Day,
            typography = Typography(
                headlineLarge = TextStyle(fontSize = 36.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
                headlineMedium = TextStyle(fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
                titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
                titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
                bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
                bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
                labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
            ),
            content = content,
        )
    }
}

@Composable
fun TimeText(
    text: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    align: TextAlign? = null,
    muted: Boolean = false,
) {
    val density = LocalDensity.current
    val windowWidth = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val size = when {
        compact && text.length > 6 -> 36
        compact -> 41
        density.fontScale > 1.5f || windowWidth < 355.dp -> 46
        text.length > 6 -> 58
        else -> 72
    }
    BasicText(
        text, modifier,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = size.sp, stepSize = 1.sp),
        style = TextStyle(
            fontSize = size.sp, fontWeight = FontWeight.Medium,
            color = with(MaterialTheme.colorScheme) { if (muted) onSurfaceVariant else onSurface },
            textAlign = align ?: TextAlign.Start,
            letterSpacing = (-size / 30f).sp, fontFeatureSettings = "tnum",
        ),
    )
}

@Composable
fun PageHeading(title: String, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        actions()
    }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun DawnCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalDawn.current
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(colors.panel, colors.halo)))
            .border(1.dp, colors.edge, shape),
        content = content,
    )
}

@Composable
fun GroupLine() {
    HorizontalDivider(
        Modifier.padding(horizontal = 18.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
fun Label(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
fun Caption(message: String, modifier: Modifier = Modifier) {
    Text(message, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Action(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
) {
    val colors = LocalDawn.current
    val shape = RoundedCornerShape(18.dp)
    val interactions = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (primary) colors.action else scheme.secondaryContainer,
        tween(150, easing = EaseIntoPlace),
        label = "Action color",
    )
    Button(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 52.dp).pressFeedback(interactions),
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = container,
            contentColor = if (primary) colors.ink else scheme.onSecondaryContainer),
        interactionSource = interactions,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable
fun SettingRow(title: String, detail: String? = null, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) {
    val click = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Row(
        Modifier.fillMaxWidth().then(click).defaultMinSize(minHeight = 54.dp)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Label(title)
            if (detail != null) Caption(detail)
        }
        Spacer(Modifier.width(10.dp))
        end()
    }
}

@Composable
internal fun EditorPage(
    title: String,
    closeLabel: String,
    close: () -> Unit,
    commitLabel: String,
    commitEnabled: Boolean,
    commit: () -> Unit,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.padding(horizontal = 20.dp)) {
            PageHeading(title) {
                TextButton(onClick = close, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                    Text(closeLabel)
                }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Surface(color = MaterialTheme.colorScheme.background) {
            Action(commitLabel, commit, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                enabled = commitEnabled)
        }
    }
}

@Composable
fun Sunrise(modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary) {
    Canvas(modifier.size(30.dp)) {
        val w = size.width
        drawArc(tint, 180f, 180f, false, Offset(w * .22f, w * .34f),
            Size(w * .56f, w * .56f), style = Stroke(width = w * .068f, cap = StrokeCap.Round))
        drawLine(tint, Offset(w * .12f, w * .67f), Offset(w * .88f, w * .67f), w * .066f, StrokeCap.Round)
        drawLine(tint, Offset(w * .28f, w * .83f), Offset(w * .72f, w * .83f), w * .066f, StrokeCap.Round)
        drawLine(tint, Offset(w * .50f, w * .08f), Offset(w * .50f, w * .20f), w * .058f, StrokeCap.Round)
    }
}

@Composable
internal fun DawnDial(hour: Int, minute: Int, modifier: Modifier = Modifier) {
    val colors = LocalDawn.current
    val accent = MaterialTheme.colorScheme.primary
    val hourHand = clockHand((hour % 12 + minute / 60f) / 12f)
    val minuteHand = clockHand(minute / 60f)
    Canvas(modifier.size(90.dp)) {
        val radius = size.minDimension * .46f
        drawCircle(colors.panel, radius)
        drawCircle(colors.edge, radius, style = Stroke(1.dp.toPx()))
        fun point(turn: Float, distance: Float): Offset {
            val angle = 2 * PI * (turn - .25)
            return center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (radius * distance)
        }
        for (tick in 0 until 12) {
            val main = tick % 3 == 0
            drawLine(if (main) accent else colors.sun, point(tick / 12f, if (main) .73f else .79f),
                point(tick / 12f, .87f), (if (main) 1.4 else .9).dp.toPx(), StrokeCap.Round)
        }
        drawLine(accent, center, point(hourHand.value, .47f), 2.8.dp.toPx(), StrokeCap.Round)
        drawLine(accent, center, point(minuteHand.value, .67f), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(colors.sun, 3.dp.toPx())
    }
}

@Composable
private fun clockHand(turn: Float): State<Float> {
    val motion = LocalMotionEnabled.current
    val hand = remember { Animatable(turn) }
    LaunchedEffect(turn, motion) {
        if (!motion) {
            hand.snapTo(turn)
        } else {
            val delta = turn - hand.value
            hand.animateTo(turn - round(delta), spring(stiffness = 400f, visibilityThreshold = .001f))
        }
    }
    return hand.asState()
}

@Composable
internal fun DawnHorizon(modifier: Modifier = Modifier, reveal: Boolean = false) {
    val colors = LocalDawn.current
    val motion = LocalMotionEnabled.current
    val rise = remember { Animatable(if (reveal && motion) 0f else 1f) }
    if (reveal) LaunchedEffect(motion) {
        if (motion) rise.animateTo(1f, tween(410, easing = EaseIntoPlace))
        else rise.snapTo(1f)
    }
    Canvas(modifier) {
        val horizon = size.height * .68f
        val radius = size.minDimension * .205f
        val sun = Offset(center.x, horizon)
        val riseOffset = if (motion) (1f - rise.value) * radius * .48f else 0f
        drawCircle(Brush.radialGradient(listOf(colors.sun.copy(alpha = .22f), Color.Transparent),
            center = sun, radius = radius * 2.5f), radius = radius * 2.5f, center = sun)
        for (ring in 3 downTo 1) {
            val r = radius * (1f + .36f * ring)
            drawArc(colors.sun.copy(alpha = .31f - ring * .052f), 180f, 180f, false,
                topLeft = sun - Offset(r, r), size = Size(2 * r, 2 * r), style = Stroke(1.dp.toPx()))
        }
        clipRect(bottom = horizon) {
            drawArc(Brush.verticalGradient(listOf(colors.action, colors.sun), horizon - radius, horizon),
                180f, 180f, true, topLeft = sun - Offset(radius, radius - riseOffset),
                size = Size(2 * radius, 2 * radius))
        }
        drawLine(colors.sun.copy(alpha = .58f), Offset(size.width * .12f, horizon),
            Offset(size.width * .88f, horizon), 1.dp.toPx(), StrokeCap.Round)
        for (line in 1..3) {
            val half = size.width * (.28f - .046f * line)
            val y = horizon + size.height * .055f * line
            drawLine(colors.sun.copy(alpha = .40f - .065f * line), Offset(center.x - half, y),
                Offset(center.x + half, y), 1.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
fun TabSymbol(index: Int, color: Color) {
    if (index == 0) {
        Sunrise(Modifier.size(24.dp), color)
    } else Canvas(Modifier.size(24.dp)) {
        val w = size.width
        if (index == 1) {
            drawCircle(color, w * .37f, style = Stroke(w * .069f))
            drawLine(color, Offset(w * .50f, w * .31f), Offset(w * .50f, w * .51f), w * .069f, StrokeCap.Round)
            drawLine(color, Offset(w * .50f, w * .51f), Offset(w * .65f, w * .59f), w * .069f, StrokeCap.Round)
        } else {
            listOf(.52f, .30f, .17f).forEachIndexed { i, top ->
                val x = w * (.25f + .25f * i)
                drawLine(color, Offset(x, w * top), Offset(x, w * .79f), w * .082f, StrokeCap.Round)
            }
        }
    }
}

/** Keep a row when labels fit, then split evenly or stack at larger text sizes. */
@Composable
internal fun Segments(labels: List<String>, selected: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = labels.maxOf { measure.measure(it, style = style, maxLines = 1).size.width }
    val motion = LocalMotionEnabled.current
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surfaceVariant)
            .padding(3.dp).selectableGroup(),
    ) {
        val fit = constraints.maxWidth / (widest + with(density) { 16.dp.roundToPx() }).coerceAtLeast(1)
        val columns = when {
            fit >= labels.size -> labels.size
            fit >= 2 && labels.size == 4 -> 2
            else -> 1
        }
        val rows = labels.size / columns
        val travel = if (motion) spring<Float>(stiffness = 620f) else snap()
        val x = animateFloatAsState((selected % columns).toFloat(), travel, label = "Selection column")
        val y = animateFloatAsState((selected / columns).toFloat(), travel, label = "Selection row")
        Column(Modifier.drawBehind {
            val cell = Size(size.width / columns, size.height / rows)
            val left = if (layoutDirection == LayoutDirection.Ltr) x.value else columns - 1 - x.value
            drawRoundRect(colors.surface, Offset(left * cell.width, y.value * cell.height), cell,
                CornerRadius(13.dp.toPx()))
        }) {
            labels.indices.chunked(columns).forEach { indices ->
                Row(Modifier.fillMaxWidth()) {
                    indices.forEach { index ->
                        val chosen = selected == index
                        val interactions = remember { MutableInteractionSource() }
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(13.dp))
                                .selectable(chosen, interactions, null, role = Role.RadioButton) { select(index) }
                                .defaultMinSize(minHeight = 48.dp).padding(4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(labels[index], Modifier.pressFeedback(interactions),
                                color = if (chosen) colors.primary else colors.onSurfaceVariant,
                                style = style, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Chevron(expanded: Boolean = false) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val rotation = animateFloatAsState(if (expanded) 90f else 0f, tween(160), label = "Disclosure")
    Canvas(Modifier.size(18.dp).graphicsLayer { rotationZ = direction * rotation.value }) {
        val tip = Offset(center.x + direction * size.width * .14f, center.y)
        for (side in listOf(-1, 1)) {
            val end = Offset(center.x - direction * size.width * .14f, center.y + side * size.height * .28f)
            drawLine(ink, tip, end, 1.8.dp.toPx(), StrokeCap.Round)
        }
    }
}
