package app.irouse.android

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/** System glyphs follow the app language. Han characters keep their full spacing at display sizes. */
@Composable
internal fun rouseTypography(): Typography {
    val language = LocalConfiguration.current.locales[0].language
    return remember(language) {
        val cjk = language in setOf("zh", "ja", "ko")
        fun style(
            size: Int, height: Int, weight: FontWeight = FontWeight.Normal,
            tracking: Float = 0f, heading: Boolean = false,
        ) = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = size.sp, lineHeight = height.sp, fontWeight = weight,
            letterSpacing = (if (cjk) 0f else tracking).sp,
            fontFeatureSettings = "tnum",
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            lineBreak = if (heading) LineBreak.Heading else LineBreak.Paragraph,
        )
        val strong = FontWeight.SemiBold
        val medium = FontWeight.Medium
        Typography(
            displayLarge = style(40, 48, strong, -.9f, true),
            displayMedium = style(36, 44, strong, -.8f, true),
            displaySmall = style(34, 41, strong, -.7f, true),
            headlineLarge = style(28, if (cjk) 36 else 34, strong, -.5f, true),
            headlineMedium = style(22, if (cjk) 30 else 28, strong, -.32f, true),
            headlineSmall = style(20, if (cjk) 27 else 25, strong, -.24f, true),
            titleLarge = style(20, if (cjk) 27 else 25, strong, -.24f, true),
            titleMedium = style(17, 24, medium, -.14f, true),
            titleSmall = style(15, 22, strong, -.1f, true),
            bodyLarge = style(17, if (cjk) 25 else 22),
            bodyMedium = style(15, if (cjk) 22 else 20),
            bodySmall = style(13, 19),
            labelLarge = style(16, 23, strong, -.12f, true),
            labelMedium = style(13, 18, medium, -.08f, true),
            labelSmall = style(12, 17, medium, -.05f, true),
        )
    }
}
