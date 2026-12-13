package org.csu.lightcompanion.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ===== 轻伴「手账」色板：牛皮纸底 + 墨棕字 + 印章赭 + 和纸胶带色 =====
val KraftPaper = Color(0xFFF5EEDF)   // 纸底
val PaperWhite = Color(0xFFFFFCF3)   // 卡片纸
val Ink = Color(0xFF4A3D33)          // 墨棕
val InkSoft = Color(0xFF8A7A69)      // 淡墨
val Terracotta = Color(0xFFBC6D4C)   // 印章赭
val TerracottaDeep = Color(0xFF8E4E33)
val TapeButter = Color(0xFFE9D3A0)   // 黄油胶带
val TapePink = Color(0xFFE5BFB7)
val TapeSage = Color(0xFFC8D5BC)
val TapeSky = Color(0xFFBFD2DD)

// 四维荧光笔色
val SleepBlue = Color(0xFF8FAFC4)
val ActivityOrange = Color(0xFFDD9E6B)
val MoodPurple = Color(0xFFC3A3BE)
val BodyGreen = Color(0xFF93A98C)

val SubText = InkSoft

private val LightColors = lightColorScheme(
    primary = Terracotta,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3E0D2),
    onPrimaryContainer = TerracottaDeep,
    secondary = Ink,
    onSecondary = Color.White,
    secondaryContainer = TapeButter.copy(alpha = 0.55f),
    onSecondaryContainer = Ink,
    tertiary = Color(0xFF7D8F76),
    onTertiary = Color.White,
    tertiaryContainer = TapeSage,
    onTertiaryContainer = Color(0xFF38452F),
    background = KraftPaper,
    onBackground = Ink,
    surface = PaperWhite,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF0E7D4),
    onSurfaceVariant = InkSoft,
    outline = InkSoft,
    outlineVariant = Ink.copy(alpha = 0.22f),
    error = Color(0xFFB4543E)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE0A184),
    onPrimary = Color(0xFF3F2418),
    primaryContainer = Color(0xFF5C3A2A),
    onPrimaryContainer = Color(0xFFF3E0D2),
    secondary = Color(0xFFE3D6C4),
    onSecondary = Color(0xFF2E261D),
    secondaryContainer = Color(0xFF4A4033),
    onSecondaryContainer = TapeButter,
    tertiary = Color(0xFFB5C4A8),
    onTertiary = Color(0xFF2A3524),
    tertiaryContainer = Color(0xFF3E4A35),
    onTertiaryContainer = TapeSage,
    background = Color(0xFF211D17),
    onBackground = Color(0xFFEDE6D8),
    surface = Color(0xFF2B261F),
    onSurface = Color(0xFFEDE6D8),
    surfaceVariant = Color(0xFF383228),
    onSurfaceVariant = Color(0xFFBFB2A0),
    outline = Color(0xFF8A7A69),
    outlineVariant = Color(0xFF5A5245),
    error = Color(0xFFE8A08C)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

// 标题用衬线体，贴近手账/笔记本的"印刷感"；正文保持无衬线保证可读性
private val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 38.sp, fontWeight = FontWeight.Bold, lineHeight = 46.sp, letterSpacing = 1.2.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 23.sp, fontWeight = FontWeight.Bold, lineHeight = 31.sp, letterSpacing = 0.6.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp, letterSpacing = 0.4.sp
    ),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 27.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp, letterSpacing = 0.3.sp)
)

/** 按档位取墨色强调：偏低=赭红，平稳=墨棕，较好=苔绿 */
fun bandAccent(band: String?): Color = when {
    band == null -> Ink
    band.contains("偏低") -> TerracottaDeep
    band.contains("较好") -> Color(0xFF5F7A52)
    else -> Ink
}

/** 按档位取卡片纸胶带颜色 */
fun bandTape(band: String?): Color = when {
    band == null -> TapeButter
    band.contains("偏低") -> TapePink
    band.contains("较好") -> TapeSage
    else -> TapeButter
}

@Composable
fun LightCompanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
