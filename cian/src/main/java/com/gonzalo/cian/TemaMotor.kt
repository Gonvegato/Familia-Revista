package com.gonzalo.cian

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font as GFont
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.nucleo.comoBool
import com.gonzalo.familia.nucleo.comoLong
import com.gonzalo.familia.nucleo.comoMapa
import com.gonzalo.familia.nucleo.comoTexto

/**
 * Motor completo de apariencia de Altair — idéntico al de Lyra / Orion / Sirius / Pulsar:
 * paletas (predeterminada: **Eucalipto**), 9 fondos hondos, 36 acentos, «A tu manera» (HSV + #RRGGBB + Google Fonts),
 * lectura en directo de Polaris (`TemaAtrio`), copia desde la cuenta (`CopiaAtrio`), contraste AA automático
 * (`acentoLegible`) y sincronización de los ajustes de apariencia en la cuenta (`ajustes/altair`).
 */

data class Tones(
    val paper: Long, val crudo: Long, val ink: Long,
    val general: Long, val gfx: Long, val story: Long, val music: Long, val gameplay: Long, val gold: Long,
    val sand: Long = 0, val line: Long = 0, val edge: Long = 0, val muted: Long = 0,
) {
    private fun mix(a: Long, b: Long, t: Float) = lerp(Color(a), Color(b), t)
    val cPaper get() = Color(paper)
    val cCrudo get() = Color(crudo)
    val cInk get() = Color(ink)
    val cSand get() = if (sand != 0L) Color(sand) else mix(paper, ink, 0.07f)
    val cLine get() = if (line != 0L) Color(line) else mix(paper, ink, 0.13f)
    val cEdge get() = if (edge != 0L) Color(edge) else mix(paper, ink, 0.30f)
    val cMuted get() = if (muted != 0L) Color(muted) else mix(paper, ink, 0.60f)
    val darkBg: Boolean get() = Color(paper).let { 0.299f * it.red + 0.587f * it.green + 0.114f * it.blue } < 0.5f
}

data class Palette(val id: String, val name: String, val group: String, val light: Tones, val dark: Tones)
data class FontChoice(val name: String, val weights: IntArray)
data class Accent(val id: String, val name: String, val light: Long, val dark: Long)
class Fondo(val id: String, val name: String, val oscuro: Boolean, val tones: Tones)

internal fun t(
    paper: Long, crudo: Long, ink: Long, general: Long, gfx: Long, story: Long, music: Long, gameplay: Long, gold: Long,
    sand: Long = 0, line: Long = 0, edge: Long = 0, muted: Long = 0,
) = Tones(
    paper or 0xFF000000, crudo or 0xFF000000, ink or 0xFF000000,
    general or 0xFF000000, gfx or 0xFF000000, story or 0xFF000000, music or 0xFF000000, gameplay or 0xFF000000, gold or 0xFF000000,
    if (sand == 0L) 0 else sand or 0xFF000000, if (line == 0L) 0 else line or 0xFF000000,
    if (edge == 0L) 0 else edge or 0xFF000000, if (muted == 0L) 0 else muted or 0xFF000000,
)

val PALETTES: List<Palette> = listOf(
    // Altair (predeterminada): «Eucalipto» (#EDF2EE · #16231D · #2D7A62; de noche #111B16 · #E4EFE9 · #58B598)
    Palette(
        "eucalipto", "Eucalipto", "Altair",
        t(0xEDF2EE, 0xF6FAF7, 0x16231D, 0x2D7A62, 0x16231D, 0x5D7066, 0x8CA398, 0x225E4B, 0x2D7A62, sand = 0xE0EAE3, line = 0xD0DDD4, edge = 0x9DB2A5, muted = 0x5D7066),
        t(0x111B16, 0x182620, 0xE4EFE9, 0x58B598, 0xE4EFE9, 0x8CA398, 0x62786E, 0x72CCA9, 0x58B598, sand = 0x20322A, line = 0x293D34, edge = 0x455E52, muted = 0x8CA398),
    ),
    // La familia: papel #F8F0D4 y texto negro (de noche, al revés), con acento eucalipto
    Palette(
        "familia", "Familia", "Altair",
        t(0xF8F0D4, 0xFBF6E5, 0x000000, 0x2D7A62, 0x000000, 0x57544A, 0x888475, 0x225E4B, 0x2D7A62),
        t(0x000000, 0x0F0E0D, 0xF8F0D4, 0x58B598, 0xF8F0D4, 0xA19C8A, 0x706C5F, 0x72CCA9, 0x58B598),
    ),
    Palette(
        "revista", "Revista", "Polaris",
        t(0xF3EEE4, 0xFAF6EE, 0x15120F, 0xC8372D, 0x15120F, 0x5A524A, 0x968C80, 0x8E241C, 0xB8861B, 0xE9E2D5, 0xD9D0C1, 0xBDB2A0, 0x7C746A),
        t(0x141210, 0x1C1916, 0xF1EBE0, 0xE0533F, 0xF1EBE0, 0xBDB2A0, 0x847B70, 0xF08A78, 0xE0B456, 0x221E1A, 0x2E2924, 0x4A433B, 0x9C9387),
    ),
    Palette(
        "vitrina", "Vitrina", "Polaris",
        t(0xF5F3EF, 0xFFFFFF, 0x14151A, 0xE85A2E, 0x3E6BE0, 0x8B5CF6, 0x1F9D72, 0xC98A00, 0xD99A00, 0xECE9E3, 0xE4E0D9, 0xC9C4BB, 0x6D6A64),
        t(0x0B0C10, 0x16181E, 0xF3F1EC, 0xFF7A50, 0x7AA2FF, 0xC59BFF, 0x5FD4A8, 0xFFC857, 0xFFC857, 0x1D2028, 0x252932, 0x3A3F4B, 0x9AA0AD),
    ),
    Palette(
        "atrio", "Polaris", "Polaris",
        t(0xF4F2ED, 0xFBFAF7, 0x1E1D22, 0xC4473F, 0x4E78B8, 0xBF8E34, 0x3B9273, 0x7763B8, 0xC99A22, 0xECE9E2, 0xE2DED5, 0xC9C4BA, 0x86827A),
        t(0x121214, 0x1B1B1E, 0xEDEBE6, 0xE2665D, 0x7EA3DE, 0xDDB061, 0x5EBA96, 0xA18FDF, 0xE2B947, 0x26262A, 0x303035, 0x4E4E55, 0x9D988F),
    ),
    Palette(
        "terracota", "Terracota", "Altair",
        t(0xF5EDE3, 0xFBF7F2, 0x221915, 0xC45335, 0x221915, 0x7A6B62, 0xA3948A, 0x9E4128, 0xC45335, sand = 0xEAE0D3, line = 0xDED3C5, muted = 0x7A6B62),
        t(0x1A1412, 0x241C19, 0xF0E6DA, 0xE37354, 0xF0E6DA, 0xA3948A, 0x73665E, 0xF08A6E, 0xE37354, sand = 0x2E2420, line = 0x362B27, muted = 0xA3948A),
    ),
    Palette(
        "ciruela", "Ciruela", "Altair",
        t(0xF4EEF2, 0xFAF6F8, 0x211620, 0x803D6B, 0x211620, 0x736170, 0x9C8A98, 0x622B51, 0x803D6B, sand = 0xE8DFE5, line = 0xDDD1D9, muted = 0x736170),
        t(0x191119, 0x231823, 0xEFE6EC, 0xC276A9, 0xEFE6EC, 0xA3909F, 0x786575, 0xD690BF, 0xC276A9, sand = 0x2C1F2C, line = 0x362736, muted = 0xA3909F),
    ),
    Palette(
        "oled", "OLED", "Polaris",
        t(0xFFFFFF, 0xF6F6F6, 0x0A0A0A, 0x2D7A62, 0x2F6FEB, 0xC08A00, 0x1E9E6A, 0x7B4DE0, 0xC99A00),
        t(0x000000, 0x0E0E10, 0xF2F2F2, 0x58B598, 0x6EA8FF, 0xFFC94A, 0x3EE0A0, 0xB592FF, 0xFFD24A),
    ),
    Palette(
        "papel", "Papel", "Polaris",
        t(0xF3EAD7, 0xFBF5E8, 0x2B2118, 0xB0442F, 0x3F6D8E, 0xA77B22, 0x4F7D3A, 0x7A4F8A, 0xB8861B),
        t(0x1E1A14, 0x29231B, 0xEDE3CF, 0xE07A5F, 0x7FA7C4, 0xD8B25C, 0x8FB873, 0xB48BC4, 0xE0B456),
    ),
    Palette(
        "bosque", "Bosque", "Polaris",
        t(0xEEF2EC, 0xF8FAF6, 0x17241C, 0xB5523B, 0x3E7397, 0xA88A2B, 0x2F7D4F, 0x6C5A9E, 0xB59324),
        t(0x0F1A14, 0x16241C, 0xE1EBE3, 0xE87F64, 0x7CB2D6, 0xD9BC5C, 0x63C48B, 0xA894D8, 0xE5C454),
    ),
    Palette(
        "oceano", "Océano", "Polaris",
        t(0xEAF3F6, 0xF7FBFC, 0x0F2530, 0xD1495B, 0x1F78B4, 0xC99B2F, 0x1E9A8A, 0x5F5FC4, 0xD4A72C),
        t(0x07161D, 0x0E222B, 0xDDEEF3, 0xFF7085, 0x4FB3FF, 0xF2C766, 0x3FD6C1, 0x9A9BFF, 0xFFD166),
    ),
    Palette(
        "lavanda", "Lavanda", "Polaris",
        t(0xF2EFF8, 0xFBFAFE, 0x251E36, 0xC2486B, 0x4A6FC2, 0xB88B2E, 0x3A8C78, 0x7B55D3, 0xC29A2A),
        t(0x15121F, 0x1E1A2C, 0xEAE4F7, 0xF07B9E, 0x86A6F2, 0xE5C06A, 0x6CCDB3, 0xB79CFF, 0xF0C860),
    ),
    Palette(
        "vino", "Vino", "Polaris",
        t(0xF6EEEE, 0xFDF9F8, 0x2C1418, 0xA3243B, 0x46679E, 0xA97D2C, 0x3F7F5F, 0x7A4C8F, 0xB98C2B),
        t(0x1A0C10, 0x251216, 0xF2E3E5, 0xE5566F, 0x86A2D6, 0xDDB565, 0x6FBF94, 0xB487CC, 0xE7BF5A),
    ),
    Palette(
        "nord", "Nord", "Editores",
        t(0xE5E9F0, 0xECEFF4, 0x2E3440, 0xBF616A, 0x5E81AC, 0xD08770, 0xA3BE8C, 0xB48EAD, 0xD08770, sand = 0xD8DEE9, line = 0xD8DEE9),
        t(0x2E3440, 0x3B4252, 0xECEFF4, 0xBF616A, 0x88C0D0, 0xEBCB8B, 0xA3BE8C, 0xB48EAD, 0xD08770, sand = 0x434C5E, line = 0x434C5E, edge = 0x4C566A),
    ),
    Palette(
        "dracula", "Dracula", "Editores",
        t(0xFFFBEB, 0xFFFFFF, 0x1F1F1F, 0xCB3A2A, 0x036A96, 0x846E15, 0x14710A, 0x644AC9, 0xA34D14, sand = 0xE2DECA, line = 0xE2DECA, edge = 0xCFCFDE, muted = 0x6C664B),
        t(0x282A36, 0x353747, 0xF8F8F2, 0xFF5555, 0x8BE9FD, 0xF1FA8C, 0x50FA7B, 0xBD93F9, 0xFFB86C, sand = 0x44475A, line = 0x44475A, edge = 0x6272A4),
    ),
    Palette(
        "catppuccin", "Catppuccin", "Editores",
        t(0xE6E9EF, 0xEFF1F5, 0x4C4F69, 0xD20F39, 0x1E66F5, 0xDF8E1D, 0x40A02B, 0x8839EF, 0xFE640B, sand = 0xDCE0E8, line = 0xCCD0DA, edge = 0x9CA0B0, muted = 0x6C6F85),
        t(0x181825, 0x1E1E2E, 0xCDD6F4, 0xF38BA8, 0x89B4FA, 0xF9E2AF, 0xA6E3A1, 0xCBA6F7, 0xFAB387, sand = 0x313244, line = 0x313244, edge = 0x45475A, muted = 0xA6ADC8),
    ),
    Palette(
        "gruvbox", "Gruvbox", "Editores",
        t(0xFBF1C7, 0xF9F5D7, 0x3C3836, 0x9D0006, 0x076678, 0xB57614, 0x79740E, 0x8F3F71, 0xAF3A03, sand = 0xEBDBB2, line = 0xD5C4A1, edge = 0xBDAE93, muted = 0x7C6F64),
        t(0x282828, 0x32302F, 0xEBDBB2, 0xFB4934, 0x83A598, 0xFABD2F, 0xB8BB26, 0xD3869B, 0xFE8019, sand = 0x3C3836, line = 0x3C3836, edge = 0x504945, muted = 0xA89984),
    ),
    Palette(
        "solarized", "Solarized", "Editores",
        t(0xEEE8D5, 0xFDF6E3, 0x586E75, 0xDC322F, 0x268BD2, 0xB58900, 0x859900, 0x6C71C4, 0xCB4B16),
        t(0x002B36, 0x073642, 0x93A1A1, 0xDC322F, 0x268BD2, 0xB58900, 0x859900, 0x6C71C4, 0xCB4B16, muted = 0x839496),
    ),
    Palette(
        "tokyonight", "Tokyo Night", "Editores",
        t(0xE1E2E7, 0xEDEEF2, 0x3760BF, 0xF52A65, 0x2E7DE9, 0x8C6C3E, 0x587539, 0x9854F1, 0xB15C00, line = 0xB7C1E3),
        t(0x1A1B26, 0x24283B, 0xC0CAF5, 0xF7768E, 0x7AA2F7, 0xE0AF68, 0x9ECE6A, 0xBB9AF7, 0xFF9E64, sand = 0x292E42, line = 0x3B4261, edge = 0x545C7E, muted = 0x737AA2),
    ),
    Palette(
        "rosepine", "Rosé Pine", "Editores",
        t(0xFAF4ED, 0xFFFAF3, 0x464261, 0xB4637A, 0x56949F, 0xEA9D34, 0x286983, 0x907AA9, 0xD7827E, sand = 0xF2E9E1, line = 0xF2E9E1, edge = 0x9893A5, muted = 0x797593),
        t(0x191724, 0x1F1D2E, 0xE0DEF4, 0xEB6F92, 0x9CCFD8, 0xF6C177, 0x31748F, 0xC4A7E7, 0xEBBCBA, sand = 0x26233A, line = 0x26233A, edge = 0x6E6A86, muted = 0x908CAA),
    ),
    Palette(
        "everforest", "Everforest", "Editores",
        t(0xEFEBD4, 0xFDF6E3, 0x5C6A72, 0xF85552, 0x3A94C5, 0xDFA000, 0x8DA101, 0xDF69BA, 0xF57D26, sand = 0xE6E2CC, line = 0xE6E2CC, edge = 0x939F91, muted = 0x939F91),
        t(0x2D353B, 0x343F44, 0xD3C6AA, 0xE67E80, 0x7FBBB3, 0xDBBC7F, 0xA7C080, 0xD699B6, 0xE69875, sand = 0x3D484D, line = 0x3D484D, edge = 0x475258, muted = 0x859289),
    ),
)

/** Los 9 fondos hondos y sobrios para toda la app (idénticos a `marfil/Fondos.kt`). */
val FONDOS: List<Fondo> = listOf(
    Fondo("papelreal", "Papel de verdad", false, t(0xF8F2DF, 0xFCF8EA, 0x2B2418, 0x8C2A22, 0x2B2418, 0x5A4E33, 0x8A7B58, 0x8C2A22, 0x9A6B12, sand = 0xEFE6CC, line = 0xDDD0AE, edge = 0xBFAE84, muted = 0x5E5337)),
    Fondo("granate", "Granate", true, t(0x5A1424, 0x6C1C30, 0xF8EDE8, 0xF0C26A, 0xF8EDE8, 0xDDBFC3, 0xB88A92, 0xF0C26A, 0xE9B94F, sand = 0x7A2639, line = 0x8F3D52, edge = 0xA85A6E, muted = 0xD3AAB2)),
    Fondo("bosque", "Verde bosque", true, t(0x12382B, 0x1B4837, 0xEDF3E8, 0xE2C86C, 0xEDF3E8, 0xBFD2BE, 0x8FB09A, 0xE2C86C, 0xDDBF58, sand = 0x25573F, line = 0x37705A, edge = 0x4F8A73, muted = 0xA9C7B3)),
    Fondo("marino", "Azul marino", true, t(0x10264A, 0x193560, 0xE9EEF7, 0xE6BA5E, 0xE9EEF7, 0xBCC9E0, 0x8DA2C6, 0xE6BA5E, 0xE0B050, sand = 0x234474, line = 0x38598C, edge = 0x5273A6, muted = 0xA3B4D2)),
    Fondo("petroleo", "Petróleo", true, t(0x0F3D44, 0x174F58, 0xE7F2F1, 0xF2C46D, 0xE7F2F1, 0xB5D3D2, 0x86B3B3, 0xF2C46D, 0xEDBB5E, sand = 0x1F6370, line = 0x317B86, edge = 0x4C98A2, muted = 0x9CC6C6)),
    Fondo("berenjena", "Berenjena", true, t(0x3C1A4A, 0x4D235F, 0xF6EAF4, 0xF2A9C2, 0xF6EAF4, 0xD6B8D8, 0xA98AB4, 0xF2A9C2, 0xEDB66C, sand = 0x5E2E75, line = 0x74428B, edge = 0x8E5DA5, muted = 0xC7A8CE)),
    Fondo("chocolate", "Chocolate", true, t(0x3A2218, 0x4A2E22, 0xF4E8DB, 0xE9A860, 0xF4E8DB, 0xD3BBA3, 0xA88B72, 0xE9A860, 0xE2A04E, sand = 0x5A3A2B, line = 0x704B3A, edge = 0x8B6650, muted = 0xC2A78E)),
    Fondo("pizarra", "Pizarra", true, t(0x232D38, 0x2D3A48, 0xE8EDF2, 0xE9B867, 0xE8EDF2, 0xBAC5D1, 0x8A9AAB, 0xE9B867, 0xE2B05A, sand = 0x3B4B5D, line = 0x4F6176, edge = 0x6A7F96, muted = 0xA2B0BF)),
    Fondo("mostaza", "Ámbar", false, t(0xD9A53A, 0xE6B954, 0x2A1E08, 0x6E1424, 0x2A1E08, 0x5A4412, 0x8A6A1E, 0x6E1424, 0x6E1424, sand = 0xCB962A, line = 0xB98521, edge = 0x8F6713, muted = 0x47340B)),
)

val ACCENT_COLORS: List<Accent> = listOf(
    Accent("eucalipto", "Eucalipto", 0xFF2D7A62, 0xFF58B598),
    Accent("rojo", "Rojo", 0xFFC8372D, 0xFFE0533F),
    Accent("azul", "Azul", 0xFF2F5D8A, 0xFF7FA7C4),
    Accent("verde", "Verde", 0xFF3F7A4A, 0xFF8FB873),
    Accent("mostaza", "Ámbar", 0xFFB8861B, 0xFFE0B456),
    Accent("naranja", "Naranja", 0xFFC8642D, 0xFFE8894F),
    Accent("rosa", "Rosa", 0xFFB83A6B, 0xFFE07AA1),
    Accent("morado", "Morado", 0xFF7A4E8C, 0xFFB48BC4),
    Accent("tinta", "Tinta", 0xFF15120F, 0xFFF1EBE0),
    Accent("electrico", "Eléctrico", 0xFF1F4BFF, 0xFF7D95FF),
    Accent("fucsia", "Fucsia", 0xFFE6007E, 0xFFFF4DA6),
    Accent("amarillo", "Amarillo", 0xFFA87600, 0xFFFFCE00),
    Accent("turquesa", "Turquesa", 0xFF0F7C80, 0xFF5CC8C9),
    Accent("granate", "Granate", 0xFF7B1E2B, 0xFFD9707F),
    Accent("burdeos", "Burdeos", 0xFF5C1A33, 0xFFC56B8A),
    Accent("cereza", "Cereza", 0xFFB3122E, 0xFFF0566E),
    Accent("coral", "Coral", 0xFFD2574A, 0xFFF08A7C),
    Accent("terracota", "Terracota", 0xFFB5562F, 0xFFE0936A),
    Accent("cobre", "Bronce", 0xFF9A5B2E, 0xFFD7A06B),
    Accent("marron", "Marrón", 0xFF5B3A1E, 0xFFC9A27A),
    Accent("chocolate", "Chocolate", 0xFF3E2A1F, 0xFFB79B88),
    Accent("ocre", "Ocre", 0xFF9C7A12, 0xFFD9B646),
    Accent("oliva", "Oliva", 0xFF6B6B1E, 0xFFB9B864),
    Accent("verdeingles", "Inglés", 0xFF1F4D3A, 0xFF86C1A3),
    Accent("bosque", "Bosque", 0xFF2F5A2E, 0xFF8DC68A),
    Accent("esmeralda", "Esmeralda", 0xFF0E7A55, 0xFF5CCBA1),
    Accent("petroleo", "Petróleo", 0xFF17525C, 0xFF72B7C2),
    Accent("marino", "Marino", 0xFF1B2A41, 0xFF9DB4D3),
    Accent("cobalto", "Zafiro", 0xFF2548A8, 0xFF7F9CE8),
    Accent("indigo", "Índigo", 0xFF3B3A8C, 0xFF9E9CE6),
    Accent("ciruela", "Ciruela", 0xFF5B2A59, 0xFFC08ABD),
    Accent("lavanda", "Lavanda", 0xFF7C6BB0, 0xFFBDB0E6),
    Accent("rosapalo", "Rosa palo", 0xFFB5707E, 0xFFE8AAB5),
    Accent("pizarra", "Pizarra", 0xFF4A5560, 0xFFA9B4BF),
    Accent("grafito", "Grafito", 0xFF2B2E33, 0xFFC5C9CF),
    Accent("salvia", "Salvia", 0xFF6F8A6B, 0xFFB5CDB0),
)

val DISPLAY_FONTS: List<FontChoice> = listOf(
    FontChoice("Fraunces", intArrayOf(100, 200, 300, 400, 500, 600, 700, 800, 900)),
    FontChoice("Playfair Display", intArrayOf(400, 500, 600, 700, 800, 900)),
    FontChoice("DM Serif Display", intArrayOf(400)),
    FontChoice("Cormorant Garamond", intArrayOf(300, 400, 500, 600, 700)),
    FontChoice("EB Garamond", intArrayOf(400, 500, 600, 700, 800)),
    FontChoice("Libre Baskerville", intArrayOf(400, 500, 600, 700)),
    FontChoice("Lora", intArrayOf(400, 500, 600, 700)),
    FontChoice("Cinzel", intArrayOf(400, 500, 600, 700, 800, 900)),
    FontChoice("Bebas Neue", intArrayOf(400)),
    FontChoice("Oswald", intArrayOf(200, 300, 400, 500, 600, 700)),
    FontChoice("Space Grotesk", intArrayOf(300, 400, 500, 600, 700)),
    FontChoice("Bricolage Grotesque", intArrayOf(200, 300, 400, 500, 600, 700, 800)),
    FontChoice("Syne", intArrayOf(400, 500, 600, 700, 800)),
    FontChoice("Bodoni Moda", intArrayOf(400, 500, 600, 700, 800, 900)),
    FontChoice("Young Serif", intArrayOf(400)),
    FontChoice("Instrument Serif", intArrayOf(400)),
    FontChoice("Caveat", intArrayOf(400, 500, 600, 700)),
    FontChoice("Fredoka", intArrayOf(300, 400, 500, 600, 700)),
    FontChoice("Zilla Slab", intArrayOf(300, 400, 500, 600, 700)),
)

val BODY_FONTS: List<FontChoice> = listOf(
    FontChoice("Inter", intArrayOf(100, 200, 300, 400, 500, 600, 700, 800, 900)),
    FontChoice("DM Sans", intArrayOf(100, 200, 300, 400, 500, 600, 700, 800, 900)),
    FontChoice("Manrope", intArrayOf(200, 300, 400, 500, 600, 700, 800)),
    FontChoice("Outfit", intArrayOf(100, 200, 300, 400, 500, 600, 700, 800, 900)),
    FontChoice("Plus Jakarta Sans", intArrayOf(200, 300, 400, 500, 600, 700, 800)),
    FontChoice("Work Sans", intArrayOf(100, 200, 300, 400, 500, 600, 700, 800, 900)),
    FontChoice("IBM Plex Sans", intArrayOf(100, 200, 300, 400, 500, 600, 700)),
    FontChoice("IBM Plex Mono", intArrayOf(100, 200, 300, 400, 500, 600, 700)),
    FontChoice("Space Grotesk", intArrayOf(300, 400, 500, 600, 700)),
    FontChoice("Source Serif 4", intArrayOf(200, 300, 400, 500, 600, 700, 800, 900)),
    FontChoice("Lora", intArrayOf(400, 500, 600, 700)),
    FontChoice("Atkinson Hyperlegible", intArrayOf(400, 700)),
)

fun invertir(t: Tones): Tones {
    fun L(c: Color) = c.toArgb().toLong() and 0xFFFFFFFFL
    val crudo = lerp(Color(t.ink or 0xFF000000), Color(t.paper or 0xFF000000), 0.05f)
    return t.copy(
        paper = t.ink or 0xFF000000, crudo = L(crudo), ink = t.paper or 0xFF000000,
        gfx = if (t.gfx == t.ink) t.paper else t.gfx, sand = 0, line = 0, edge = 0, muted = 0,
    )
}

object Modo {
    var oscuro by mutableStateOf(false)
    /** 0 como el móvil, 1 claro, 2 oscuro. */
    var eleccion by mutableStateOf(0)
}

object Skin {
    val ESCALAS_NOMBRES = mapOf(90 to "Pequeño", 100 to "Normal", 112 to "Grande", 125 to "Muy grande")
    var palette by mutableStateOf(PALETTES.first { it.id == "eucalipto" })
    var display by mutableStateOf("Atrio")
    var body by mutableStateOf("Atrio")
    var accentId by mutableStateOf("paleta")
    var escala by mutableStateOf(100)
    var invertido by mutableStateOf(false)
    var origenAtrio by mutableStateOf(false)
    var fondoId by mutableStateOf("")
    var fondoPropio by mutableStateOf(0L)
    var tintaPropia by mutableStateOf(0L)
    var acentoPropio by mutableStateOf(0L)
    var ajustesAt = 0L

    fun conPropios(t: Tones, fondo: Long = fondoPropio, tintaP: Long = tintaPropia, acentoP: Long = acentoPropio): Tones {
        var r = t
        if (fondo != 0L || tintaP != 0L) {
            val papel = if (fondo != 0L) fondo else r.paper
            val tinta = when {
                tintaP != 0L -> tintaP
                fondo != 0L -> if (Color(papel).luminance() < 0.4f) 0xFFF1EBE0 else 0xFF15120F
                else -> r.ink
            }
            val crudo = lerp(Color(papel), Color(tinta), 0.04f).toArgb().toLong() and 0xFFFFFFFFL
            r = r.copy(paper = papel, crudo = crudo, ink = tinta, gfx = tinta, sand = 0, line = 0, edge = 0, muted = 0)
        }
        if (acentoP != 0L) r = r.copy(general = acentoP)
        return r
    }

    private fun propiosPara(noche: Boolean): Tones = (if (noche) palette.dark else palette.light).let { b ->
        ACCENT_COLORS.firstOrNull { it.id == accentId }?.let { a -> b.copy(general = (if (noche) a.dark else a.light) or 0xFF000000) } ?: b
    }

    fun tonosPara(noche: Boolean): Tones {
        val fondo = FONDOS.firstOrNull { it.id == fondoId }
        if (fondo != null) {
            val b = fondo.tones
            val a = ACCENT_COLORS.firstOrNull { it.id == accentId }
            return conPropios(if (a == null || accentId == "paleta" || accentId == "eucalipto") b else b.copy(general = (if (fondo.oscuro) a.dark else a.light) or 0xFF000000))
        }
        return conPropios(if (invertido) invertir(TemaAtrio.tonos.takeIf { origenAtrio } ?: propiosPara(noche))
        else (TemaAtrio.tonos.takeIf { origenAtrio } ?: propiosPara(noche)))
    }

    val tones: Tones get() = tonosPara(Modo.oscuro)

    private val provider = GoogleFont.Provider(
        providerAuthority = "com.google.android.gms.fonts",
        providerPackage = "com.google.android.gms",
        certificates = R.array.com_google_android_gms_fonts_certs,
    )
    private val cache = HashMap<String, FontFamily>()
    val listas = mutableStateMapOf<String, Boolean>()

    fun lista(name: String): Boolean = name.isBlank() || name == "Atrio" || name == "Vitrina" || listas[name] == true

    suspend fun preparaLetras(resolver: FontFamily.Resolver) {
        for (n in listOf(display, body).distinct()) {
            if (lista(n)) continue
            val f = family(n) ?: continue
            runCatching { resolver.preload(f) }
            listas[n] = true
        }
    }

    fun family(name: String): FontFamily? {
        if (name.isBlank() || name == "Atrio") return null
        if (name == "Vitrina") return VitrinaDisplay
        return cache.getOrPut(name) {
            val c = (DISPLAY_FONTS + BODY_FONTS).firstOrNull { it.name == name }
            val ws = c?.weights?.takeIf { it.isNotEmpty() } ?: intArrayOf(400, 700)
            FontFamily(ws.map { GFont(GoogleFont(name), provider, FontWeight(it)) })
        }
    }

    private fun p(c: Context) = c.getSharedPreferences("cian_tema", Context.MODE_PRIVATE)

    fun cargar(c: Context) {
        val prefs = p(c)
        palette = PALETTES.firstOrNull { it.id == prefs.getString("paleta", "eucalipto") } ?: PALETTES.first()
        display = prefs.getString("display", "Atrio").orEmpty().ifBlank { "Atrio" }
        body = prefs.getString("body", "Atrio").orEmpty().ifBlank { "Atrio" }
        accentId = prefs.getString("acento", "paleta")?.takeIf { id -> id == "paleta" || ACCENT_COLORS.any { it.id == id } } ?: "paleta"
        escala = prefs.getInt("escala", 100).coerceIn(80, 140)
        invertido = prefs.getBoolean("invertido", false)
        origenAtrio = prefs.getBoolean("origen_atrio", false)
        Modo.eleccion = prefs.getInt("modo", 0).coerceIn(0, 2)
        fondoId = prefs.getString("fondo_id", "")?.takeIf { id -> FONDOS.any { it.id == id } } ?: ""
        ajustesAt = prefs.getLong("ajustes_at", 0L)
        fondoPropio = prefs.getLong("fondo_propio", 0L)
        tintaPropia = prefs.getLong("tinta_propia", 0L)
        acentoPropio = prefs.getLong("acento_propio", 0L)
        // Leer si hay una apariencia más reciente en la cuenta
        sincronizarDesdeCuenta(c)
    }

    fun sincronizarDesdeCuenta(c: Context) {
        val nodo = runCatching { LaFamilia.coleccion("ajustes").nodo("altair") }.getOrNull() ?: return
        val at = nodo.entero("at")
        if (at <= ajustesAt) return
        val s = nodo.mapa("skin").takeIf { it.isNotEmpty() } ?: return
        palette = PALETTES.firstOrNull { it.id == s["paleta"].comoTexto() } ?: palette
        display = s["display"].comoTexto().ifBlank { display }
        body = s["body"].comoTexto().ifBlank { body }
        accentId = s["acento"].comoTexto().takeIf { id -> id == "paleta" || ACCENT_COLORS.any { it.id == id } } ?: accentId
        escala = s["escala"].comoLong().toInt().takeIf { it in 80..140 } ?: escala
        invertido = s["invertido"].comoBool()
        origenAtrio = s["origenAtrio"].comoBool()
        Modo.eleccion = s["modo"].comoLong().toInt().coerceIn(0, 2)
        fondoId = s["fondoId"].comoTexto().takeIf { id -> FONDOS.any { it.id == id } } ?: ""
        fondoPropio = s["fondoPropio"].comoLong()
        tintaPropia = s["tintaPropia"].comoLong()
        acentoPropio = s["acentoPropio"].comoLong()
        ajustesAt = at
        persistir(c)
    }

    fun guardar(c: Context) {
        ajustesAt = System.currentTimeMillis()
        persistir(c)
        val skinMapa: Map<String, Any?> = mapOf(
            "paleta" to palette.id, "display" to display, "body" to body,
            "acento" to accentId, "escala" to escala, "invertido" to invertido,
            "origenAtrio" to origenAtrio, "modo" to Modo.eleccion, "fondoId" to fondoId,
            "fondoPropio" to fondoPropio, "tintaPropia" to tintaPropia, "acentoPropio" to acentoPropio,
        )
        runCatching { LaFamilia.coleccion("ajustes").pon("altair", mapOf("at" to ajustesAt, "skin" to skinMapa), hora = ajustesAt) }
    }

    private fun persistir(c: Context) {
        p(c).edit()
            .putLong("ajustes_at", ajustesAt)
            .putString("paleta", palette.id)
            .putString("display", display)
            .putString("body", body)
            .putString("acento", accentId)
            .putBoolean("invertido", invertido)
            .putBoolean("origen_atrio", origenAtrio)
            .putInt("escala", escala)
            .putInt("modo", Modo.eleccion)
            .putString("fondo_id", fondoId)
            .putLong("fondo_propio", fondoPropio)
            .putLong("tinta_propia", tintaPropia)
            .putLong("acento_propio", acentoPropio)
            .apply()
    }
}

fun Skin.aColoresDeSerie() {
    palette = PALETTES.first { it.id == "eucalipto" }
    accentId = "paleta"
    fondoPropio = 0L; tintaPropia = 0L; acentoPropio = 0L
    fondoId = ""; invertido = false; origenAtrio = false
}

fun Skin.aColoresFamilia() {
    palette = PALETTES.first { it.id == "familia" }
    accentId = "paleta"
    fondoPropio = 0L; tintaPropia = 0L; acentoPropio = 0L
    fondoId = ""; invertido = false; origenAtrio = false
}

// ───── Colores reactivos globales (mismos nombres que en todas las apps de La Familia) ─────
val Paper: Color get() = Skin.tones.cPaper
val Crudo: Color get() = Skin.tones.cCrudo
val Sand: Color get() = Skin.tones.cSand
val Line: Color get() = Skin.tones.cLine
val Charcoal: Color get() = Skin.tones.cInk
val Edge: Color get() = Skin.tones.cEdge
val Muted: Color get() = Skin.tones.cMuted
val AcentoBloque: Color get() = Color(Skin.tones.general)

fun contraste(a: Color, b: Color): Float {
    val la = a.luminance(); val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

fun acentoLegible(c: Color, fondo: Color, hacia: Color, minimo: Float = 4.5f): Color {
    var x = c; var t = 0f
    while (contraste(x, fondo) < minimo && t < 1f) {
        t += 0.04f
        x = lerp(c, hacia, t.coerceAtMost(1f))
    }
    return x
}

val BarraOscuraFondo: Color get() = if (Skin.tones.darkBg) Crudo else Charcoal
val BarraOscuraTinta: Color get() = if (Skin.tones.darkBg) Charcoal else Paper
val BarraOscuraAcento: Color get() = acentoLegible(AcentoBloque, BarraOscuraFondo, BarraOscuraTinta, minimo = 3.2f)
val Peligro: Color get() = if (Skin.tones.darkBg) Color(0xFFEF6F5E) else Color(0xFFB43B2A)

val Acento: Color get() = acentoLegible(AcentoBloque, Paper, Charcoal)
val AcentoCabecera: Color get() = BarraOscuraAcento
val SobreBloque: Color get() = if (AcentoBloque.luminance2() > 0.5f) Color(0xFF14151A) else Color.White
val SobreAcento: Color get() = if (Acento.luminance2() > 0.5f) Color(0xFF14151A) else Color.White
val Dorado: Color get() = Color(Skin.tones.gold)
fun Color.luminance2(): Float = 0.299f * red + 0.587f * green + 0.114f * blue

// ───── Tipografías (mismas que en Marfil / Orion / Sirius) ─────
val AtrioDisplay = FontFamily(
    Font(R.font.display_regular, FontWeight.Normal), Font(R.font.display_medium, FontWeight.Medium),
    Font(R.font.display_semibold, FontWeight.SemiBold), Font(R.font.display_semibold, FontWeight.Bold),
    Font(R.font.display_italic, FontWeight.Normal, FontStyle.Italic),
)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val VitrinaDisplay = FontFamily(
    listOf(400, 500, 600, 700, 800).map { w ->
        Font(
            R.font.bricolage, FontWeight(w),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(w),
                FontVariation.width(100f),
                FontVariation.Setting("opsz", 48f),
            ),
        )
    },
)

val AtrioBody = FontFamily(
    Font(R.font.body_regular, FontWeight.Normal), Font(R.font.body_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.body_medium, FontWeight.Medium), Font(R.font.body_semibold, FontWeight.SemiBold),
    Font(R.font.body_bold, FontWeight.Bold), Font(R.font.body_bold, FontWeight.ExtraBold),
)

val Display: FontFamily get() = Skin.family(Skin.display)?.takeIf { Skin.lista(Skin.display) } ?: AtrioDisplay
val Body: FontFamily get() = Skin.family(Skin.body)?.takeIf { Skin.lista(Skin.body) } ?: AtrioBody
val Grotesca: FontFamily get() = VitrinaDisplay

// Alias usados en Altair
val Cuerpo: FontFamily get() = Body
val EditorialSerif: FontFamily get() = Display

private val base = Typography()
private fun TextStyle.body() = copy(fontFamily = Body)
private fun TextStyle.display() = copy(fontFamily = Display, fontWeight = FontWeight.Normal)

val AppTypography: Typography
    get() = Typography(
        displayLarge = base.displayLarge.display(), displayMedium = base.displayMedium.display(), displaySmall = base.displaySmall.display(),
        headlineLarge = base.headlineLarge.display(), headlineMedium = base.headlineMedium.display(), headlineSmall = base.headlineSmall.display(),
        titleLarge = base.titleLarge.display(), titleMedium = base.titleMedium.body(), titleSmall = base.titleSmall.body(),
        bodyLarge = base.bodyLarge.body().copy(fontSize = 15.sp, lineHeight = 22.sp), bodyMedium = base.bodyMedium.body(), bodySmall = base.bodySmall.body(),
        labelLarge = base.labelLarge.body().copy(fontWeight = FontWeight.SemiBold), labelMedium = base.labelMedium.body().copy(fontWeight = FontWeight.Medium),
        labelSmall = base.labelSmall.body(),
    )

fun appColors() = if (Skin.tones.darkBg) darkColorScheme(
    primary = Charcoal, onPrimary = Crudo, secondary = Acento, onSecondary = SobreAcento,
    background = Paper, onBackground = Charcoal, surface = Crudo, onSurface = Charcoal,
    surfaceVariant = Sand, onSurfaceVariant = Charcoal, surfaceContainer = Crudo, surfaceContainerHigh = Crudo,
    surfaceContainerHighest = Sand, surfaceContainerLow = Crudo, outline = Edge, outlineVariant = Line, error = Acento,
) else lightColorScheme(
    primary = Charcoal, onPrimary = Crudo, secondary = Acento, onSecondary = SobreAcento,
    background = Paper, onBackground = Charcoal, surface = Crudo, onSurface = Charcoal,
    surfaceVariant = Sand, onSurfaceVariant = Charcoal, surfaceContainer = Crudo, surfaceContainerHigh = Crudo,
    surfaceContainerHighest = Sand, surfaceContainerLow = Crudo, outline = Edge, outlineVariant = Line, error = Acento,
)

/** Contenedor de tokens para compatibilidad directa con componentes existentes. */
data class TonosAltair(
    val papel: Color,
    val crudo: Color,
    val arena: Color,
    val linea: Color,
    val tinta: Color,
    val apagado: Color,
    val acento: Color,
    val acentoBrillante: Color,
    val sobreAcento: Color,
    val cabeceraFondo: Color,
    val cabeceraTinta: Color,
    val oscuro: Boolean,
    val barraOscuraFondo: Color = cabeceraFondo,
    val barraOscuraTinta: Color = cabeceraTinta,
    val barraOscuraAcento: Color = acentoBrillante,
    val peligro: Color = if (oscuro) Color(0xFFEF6F5E) else Color(0xFFB43B2A),
)

val LocalTonos = compositionLocalOf {
    TonosAltair(
        papel = Color(0xFFEDF2EE), crudo = Color(0xFFF6FAF7), arena = Color(0xFFE0EAE3),
        linea = Color(0xFFD0DDD4), tinta = Color(0xFF16231D), apagado = Color(0xFF5D7066),
        acento = Color(0xFF2D7A62), acentoBrillante = Color(0xFF58B598), sobreAcento = Color.White,
        cabeceraFondo = Color(0xFF16231D), cabeceraTinta = Color(0xFFEDF2EE), oscuro = false,
    )
}

@Composable
fun AltairTheme(content: @Composable () -> Unit) {
    val letras = LocalFontFamilyResolver.current
    LaunchedEffect(Skin.display, Skin.body) { Skin.preparaLetras(letras) }
    val sistema = isSystemInDarkTheme()
    Modo.oscuro = when (Modo.eleccion) { 1 -> false; 2 -> true; else -> sistema }
    val d = LocalDensity.current
    val tonos = TonosAltair(
        papel = Paper,
        crudo = Crudo,
        arena = Sand,
        linea = Line,
        tinta = Charcoal,
        apagado = Muted,
        acento = Acento,
        acentoBrillante = BarraOscuraAcento,
        sobreAcento = SobreAcento,
        cabeceraFondo = BarraOscuraFondo,
        cabeceraTinta = BarraOscuraTinta,
        oscuro = Skin.tones.darkBg,
        barraOscuraFondo = BarraOscuraFondo,
        barraOscuraTinta = BarraOscuraTinta,
        barraOscuraAcento = BarraOscuraAcento,
        peligro = Peligro,
    )
    CompositionLocalProvider(
        LocalDensity provides Density(d.density, d.fontScale * Skin.escala / 100f),
        LocalTonos provides tonos,
    ) {
        MaterialTheme(colorScheme = appColors(), typography = AppTypography) {
            CompositionLocalProvider(LocalContentColor provides Charcoal, content = content)
        }
    }
}
