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
 * Font nhúng của kit: Inter (giao diện) và JetBrains Mono (số), cắt còn Latin + tiếng Việt (~830 KB, OFL, xem
 * `appkit-ui/FONT-LICENSES.txt`). [AppTheme] dùng mặc định cho cả [AppTypography] lẫn kiểu chữ Material, nên mọi `Text`
 * (kể cả `Text` không truyền style) đều vẽ bằng font nhúng.
 *
 * Vì sao không dùng font hệ thống: trên iPhone, chữ vẽ bằng font hệ thống từng nạp lỗi (Taper, log "load font lỗi") và
 * từng MẤT HẾT chữ lẫn biểu tượng cho tới khi tắt hẳn app (Recam, 12/2026, xảy ra thường xuyên sau khi trở lại từ nền).
 *
 * Log (comp `ui`) để biết vì sao nếu còn gặp:
 * - `font file unreadable` (warn): không đọc được file font trong gói app (resource không được chép vào bản build).
 * - `text check` (info) lúc mở app và mỗi lần app gọi [KitFonts.check] (nên gọi khi trở lại từ nền): đo một câu mẫu bằng
 *   font nhúng và bằng font hệ thống (`embedded_w`, `system_w`, px). `same_as_system=true` nghĩa là font nhúng không được
 *   dùng (rơi về hệ thống).
 * - `text check failed` (warn): đo ra 0 hoặc ném lỗi: chữ sẽ không hiện. Nếu `text check` vẫn ổn mà màn hình mất chữ,
 *   lỗi nằm ở khâu vẽ (GPU), không phải font.
 */
object KitFonts {
    private val _checks = MutableStateFlow(Check(0, "start"))
    internal val checks: StateFlow<Check> = _checks

    internal data class Check(val n: Int, val reason: String)

    /** Kiểm lại chữ còn đo được không và ghi log `text check`. Gọi khi app trở lại từ nền (`reason = "resume"`). */
    fun check(reason: String) = _checks.update { Check(it.n + 1, reason) }

    /** Câu mẫu đủ dài (chữ hẹp/rộng, chữ có dấu, số): câu ngắn đo bằng Inter và font hệ thống có thể ra cùng số px. */
    internal const val SAMPLE = "Ag Ếệ ơư 0123 WMwm iIlL fifl — Quý khách vui lòng chờ"

    /** File font của kit (đường dẫn trong composeResources), để kiểm đọc được lúc mở app. */
    internal val FILES = listOf("font/inter_regular.ttf", "font/jetbrainsmono_regular.ttf")
}

/** Kiểu chữ dùng font nhúng của kit. Câu văn (`serif`) cũng dùng Inter: kit không nhúng font có chân. */
@Composable
fun kitTypography(): AppTypography {
    val sans = FontFamily(
        Font(Res.font.inter_regular, FontWeight.Normal), Font(Res.font.inter_medium, FontWeight.Medium),
        Font(Res.font.inter_semibold, FontWeight.SemiBold), Font(Res.font.inter_bold, FontWeight.Bold),
    )
    val mono = FontFamily(Font(Res.font.jetbrainsmono_regular, FontWeight.Normal), Font(Res.font.jetbrainsmono_bold, FontWeight.Bold))
    return remember(sans, mono) { AppTypography(sans = sans, mono = mono, serif = sans) }
}

/** Kiểu chữ Material 3 đổi họ chữ sang [AppTypography.sans] (cỡ chữ giữ như mặc định của Material). */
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

/** Chỉ AppTheme ngoài cùng chạy kiểm chữ (AppTheme lồng nhau không ghi log hai lần). */
internal val LocalTextCheckRunning = staticCompositionLocalOf { false }

/** Đo câu mẫu bằng font của theme và font hệ thống; ghi log mỗi lần [KitFonts.check] được gọi (và lúc mở app). */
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
 * Cắt font (fonttools): U="U+0000-024F,U+0300-036F,U+1E00-1EFF,U+2000-206F,U+20A0-20CF,U+2100-215F,U+2190-21FF,U+2200-22FF,U+2300-23FF,U+25A0-25FF,U+2700-27BF"
 *   pyftsubset Inter-Regular.ttf --unicodes="$U" --layout-features='kern,liga,calt,tnum,case,ccmp,locl,mark,mkmk' --output-file=inter_regular.ttf
 *   pyftsubset JetBrainsMono-Regular.ttf --unicodes="$U" --layout-features='*' --output-file=jetbrainsmono_regular.ttf
 */
