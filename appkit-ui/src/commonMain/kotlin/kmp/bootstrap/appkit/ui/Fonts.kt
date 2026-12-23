package kmp.bootstrap.appkit.ui

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kmp.bootstrap.appkit.AppLog
import kmp.bootstrap.appkit.ui.res.Res
import kmp.bootstrap.appkit.ui.res.inter_bold
import kmp.bootstrap.appkit.ui.res.inter_medium
import kmp.bootstrap.appkit.ui.res.inter_regular
import kmp.bootstrap.appkit.ui.res.inter_semibold
import kmp.bootstrap.appkit.ui.res.jetbrainsmono_bold
import kmp.bootstrap.appkit.ui.res.jetbrainsmono_regular
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.TimeSource
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.Font

/**
 * The kit's embedded fonts: Inter (UI) and JetBrains Mono (numbers), subset to Latin + Vietnamese (~830 KB, OFL, see
 * `appkit-ui/FONT-LICENSES.txt`). [AppTheme] uses them by default for both [AppTypography] and the Material type scale, so every `Text`
 * (even `Text` without a style) draws with the embedded fonts.
 *
 * Why not system fonts: on iPhone, text drawn with system fonts once failed to load (Taper, a "font load failed" log) and
 * once LOST ALL text and icons until the app was killed (Recam, 12/2026, often after returning from the background).
 *
 * Logs (comp `ui`) to learn why if it happens again:
 * - `font file unreadable` (warn): a font file in the app bundle cannot be read (the resource was not copied into the build).
 * - `text check` (info) at launch and whenever the app calls [KitFonts.check] (call it when returning from the background): measures a sample sentence with
 *   the embedded font and the system font (`embedded_w`, `system_w`, px). `same_as_system=true` means the embedded font is not
 *   used (it fell back to the system font).
 * - `text check failed` (warn): measured 0 or threw: text will not show. If `text check` is fine but the screen loses text,
 *   the problem is in drawing (GPU), not fonts.
 */
object KitFonts {
    private val _checks = MutableStateFlow(Check(0, "start"))
    internal val checks: StateFlow<Check> = _checks

    internal data class Check(val n: Int, val reason: String)

    /** Checks that text can still be measured and logs `text check`. Call when the app returns from the background (`reason = "resume"`). */
    fun check(reason: String) = _checks.update { Check(it.n + 1, reason) }

    /** A long enough sample (narrow/wide letters, accented letters, digits): short samples can measure the same px in Inter and the system font. */
    internal const val SAMPLE = "Ag Ếệ ơư 0123 WMwm iIlL fifl — Quý khách vui lòng chờ"

    /** The kit font files (paths in composeResources), to check they are readable at launch. */
    internal val FILES = listOf("font/inter_regular.ttf", "font/jetbrainsmono_regular.ttf")
}

/** Typography with the kit's embedded fonts. Prose (`serif`) also uses Inter: the kit embeds no serif font. */
@Composable
fun kitTypography(): AppTypography {
    val sans = FontFamily(
        Font(Res.font.inter_regular, FontWeight.Normal), Font(Res.font.inter_medium, FontWeight.Medium),
        Font(Res.font.inter_semibold, FontWeight.SemiBold), Font(Res.font.inter_bold, FontWeight.Bold),
    )
    val mono = FontFamily(Font(Res.font.jetbrainsmono_regular, FontWeight.Normal), Font(Res.font.jetbrainsmono_bold, FontWeight.Bold))
    return remember(sans, mono) { AppTypography(sans = sans, mono = mono, serif = sans) }
}

/** The Material 3 type scale switched to [AppTypography.sans] (sizes as in Material's default). */
fun AppTypography.material(): Typography {
    val d = Typography()
    fun TextStyle.f() = copy(fontFamily = sans)
    return Typography(
        displayLarge = d.displayLarge.f(), displayMedium = d.displayMedium.f(), displaySmall = d.displaySmall.f(),
        headlineLarge = d.headlineLarge.f(), headlineMedium = d.headlineMedium.f(), headlineSmall = d.headlineSmall.f(),
        titleLarge = d.titleLarge.f(), titleMedium = d.titleMedium.f(), titleSmall = d.titleSmall.f(),
        bodyLarge = d.bodyLarge.f(), bodyMedium = d.bodyMedium.f(), bodySmall = d.bodySmall.f(),
        labelLarge = d.labelLarge.f(), labelMedium = d.labelMedium.f(), labelSmall = d.labelSmall.f(),
    )
}

/** Only the outermost AppTheme runs the text check (nested AppThemes do not log twice). */
internal val LocalTextCheckRunning = staticCompositionLocalOf { false }

/** Measures the sample with the theme font and the system font; logs on every [KitFonts.check] call (and at launch). */
@OptIn(ExperimentalResourceApi::class)
@Composable
internal fun TextCheck(type: AppTypography) {
    val measurer = rememberTextMeasurer()
    val check by KitFonts.checks.collectAsState()
    LaunchedEffect(Unit) {
        for (path in KitFonts.FILES) {
            val t = TimeSource.Monotonic.markNow()
            runCatching { Res.readBytes(path) }
                .onSuccess { AppLog.d("ui", "font file read", "file" to path, "bytes" to it.size, "ms" to t.elapsedNow().inWholeMilliseconds) }
                .onFailure { AppLog.w("ui", "font file unreadable", "file" to path, error = it) }
        }
    }
    LaunchedEffect(check, type) {
        fun width(f: FontFamily) = runCatching { measurer.measure(KitFonts.SAMPLE, TextStyle(fontFamily = f, fontSize = 14.sp)).size.width }
        val emb = width(type.sans)
        val sys = width(FontFamily.Default)
        val e = emb.getOrNull()
        val s = sys.getOrNull()
        val fields = arrayOf("reason" to check.reason, "embedded_w" to e, "system_w" to s, "same_as_system" to (e != null && e == s))
        if (e == null || e <= 0) AppLog.w("ui", "text check failed", *fields, error = emb.exceptionOrNull() ?: sys.exceptionOrNull())
        else AppLog.i("ui", "text check", *fields)
    }
}

/*
 * Font subsetting (fonttools): U="U+0000-024F,U+0300-036F,U+1E00-1EFF,U+2000-206F,U+20A0-20CF,U+2100-215F,U+2190-21FF,U+2200-22FF,U+2300-23FF,U+25A0-25FF,U+2700-27BF"
 *   pyftsubset Inter-Regular.ttf --unicodes="$U" --layout-features='kern,liga,calt,tnum,case,ccmp,locl,mark,mkmk' --output-file=inter_regular.ttf
 *   pyftsubset JetBrainsMono-Regular.ttf --unicodes="$U" --layout-features='*' --output-file=jetbrainsmono_regular.ttf
 */
