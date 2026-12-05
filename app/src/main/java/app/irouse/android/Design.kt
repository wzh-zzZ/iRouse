package app.irouse.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Day = lightColorScheme(
    primary = Color(0xFF874509), onPrimary = Color.White,
    primaryContainer = Color(0xFFF8D6AB), onPrimaryContainer = Color(0xFF3C200B),
    secondary = Color(0xFF5D5B3D), onSecondary = Color.White,
    background = Color(0xFFF7F4EE), onBackground = Color(0xFF251F18),
    surface = Color(0xFFFFFCF7), onSurface = Color(0xFF251F18),
    surfaceVariant = Color(0xFFF0EAE0), onSurfaceVariant = Color(0xFF62564A),
    outline = Color(0xFF857869), outlineVariant = Color(0xFFE2D9CC),
    error = Color(0xFF9B3425), onError = Color.White,
)
private val Night = darkColorScheme(
    primary = Color(0xFFF3BC7B), onPrimary = Color(0xFF351C08),
    primaryContainer = Color(0xFF543315), onPrimaryContainer = Color(0xFFFFDFBC),
    secondary = Color(0xFFCECC9F), onSecondary = Color(0xFF2D2B16),
    background = Color(0xFF191713), onBackground = Color(0xFFF4ECDE),
    surface = Color(0xFF26221D), onSurface = Color(0xFFF4ECDE),
    surfaceVariant = Color(0xFF312A22), onSurfaceVariant = Color(0xFFCFC0AC),
    outline = Color(0xFF9E907F), outlineVariant = Color(0xFF443B30),
    error = Color(0xFFFFB4A5), onError = Color(0xFF59170B),
)

@Composable
fun RouseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Night else Day,
        typography = Typography(
            headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.55).sp),
            headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold),
            titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
            titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
            bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
        ),
        content = content,
    )
}

@Composable
fun TimeText(text: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    val config = LocalConfiguration.current
    val size = when {
        compact -> 42
        config.fontScale > 1.5f || config.screenWidthDp < 350 -> 48
        else -> 66
    }
    Text(
        text, modifier,
        style = TextStyle(
            fontSize = size.sp, lineHeight = (size + 4).sp, fontWeight = FontWeight.Medium,
            letterSpacing = (-size / 27f).sp, fontFeatureSettings = "tnum",
        ),
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
fun PageHeading(title: String, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
        actions()
    }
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
    val shape = RoundedCornerShape(24.dp)
    if (primary) {
        Button(onClick, modifier.defaultMinSize(minHeight = 48.dp), enabled = enabled, shape = shape) {
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
    } else {
        OutlinedButton(onClick, modifier.defaultMinSize(minHeight = 48.dp), enabled = enabled, shape = shape) {
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun SettingRow(title: String, detail: String? = null, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) {
    val click = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Row(
        Modifier.fillMaxWidth().then(click).defaultMinSize(minHeight = 52.dp)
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
fun Sunrise(modifier: Modifier = Modifier) {
    val amber = MaterialTheme.colorScheme.primary
    Canvas(modifier.size(30.dp)) {
        val w = size.width
        drawArc(amber, 180f, 180f, false, Offset(w * .22f, w * .34f),
            Size(w * .56f, w * .56f), style = Stroke(width = w * .068f, cap = StrokeCap.Round))
        drawLine(amber, Offset(w * .12f, w * .67f), Offset(w * .88f, w * .67f), w * .066f, StrokeCap.Round)
        drawLine(amber, Offset(w * .28f, w * .83f), Offset(w * .72f, w * .83f), w * .066f, StrokeCap.Round)
        drawLine(amber, Offset(w * .50f, w * .08f), Offset(w * .50f, w * .20f), w * .058f, StrokeCap.Round)
    }
}

@Composable
fun TabSymbol(index: Int, color: Color) {
    if (index == 0) {
        Sunrise(Modifier.size(24.dp))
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
