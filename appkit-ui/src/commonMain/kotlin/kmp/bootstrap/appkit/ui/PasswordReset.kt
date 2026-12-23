package kmp.bootstrap.appkit.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.Msg
import kotlinx.coroutines.launch

/**
 * Forgotten password, the UI-free part: step 1 asks for an emailed code, step 2 takes the code + a new password.
 * `ui` does not know `network`: the app passes two functions calling the server, returning `null` on success or an error message to show
 * (usually appkit-network's `client.requestPasswordReset(email)` / `client.resetPassword(…)`, then `errorMessageOf`).
 */
class PasswordResetFlow(
    private val sendCode: suspend (email: String) -> String?,
    private val reset: suspend (email: String, code: String, newPassword: String) -> String?,
    private val minLength: Int = 8,
) {
    enum class Step { Email, Code, Done }

    var step by mutableStateOf(Step.Email); private set
    var email by mutableStateOf("")
    var code by mutableStateOf("")
    var password by mutableStateOf("")
    var error by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set

    val canSend get() = !busy && email.trim().contains('@')
    val canReset get() = !busy && code.isNotBlank() && password.isNotEmpty()

    /** Step 1 (and "Resend code"). A well-behaved server never says whether the email has an account, so success moves on to the code step. */
    suspend fun send() {
        if (!canSend) return
        run({ sendCode(email.trim()) }) { step = Step.Code; code = "" }
    }

    /** Step 2. A password that is too short is reported at once, without calling the server. */
    suspend fun submit() {
        if (!canReset) return
        if (password.length < minLength) { error = tooShort(minLength); return }
        run({ reset(email.trim(), code.trim(), password) }) { step = Step.Done; password = "" }
    }

    /** Back to the email step (to fix a typo). */
    fun editEmail() { step = Step.Email; error = null }

    private suspend fun run(call: suspend () -> String?, onOk: () -> Unit) {
        busy = true; error = null
        try {
            val failure = try { call() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { e.message ?: Language.text(Msg.Other) }
            if (failure == null) onOk() else error = failure
        } finally { busy = false }
    }
}

/**
 * The shared "Forgot password" page: email → code + new password → done. Text comes from [Language] (en/vi/zh/es).
 * [onDone] when changed (back to sign-in, or into the app if the server returns tokens), [onBack] to return to sign-in.
 *
 *     PasswordResetPage(
 *         sendCode = { email -> client.requestPasswordReset(email).let { if (it.status in 200..299) null else client.errorMessageOf(it) } },
 *         reset = { email, code, pw -> client.resetPassword(email, code, pw).let { if (it.status in 200..299) null else client.errorMessageOf(it) } },
 *         onDone = { nav.back() }, onBack = { nav.back() },
 *     )
 */
@Composable
fun PasswordResetPage(
    sendCode: suspend (email: String) -> String?,
    reset: suspend (email: String, code: String, newPassword: String) -> String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    initialEmail: String = "",
    minLength: Int = 8,
) = Page {
    val flow = remember { PasswordResetFlow(sendCode, reset, minLength).also { it.email = initialEmail } }
    val scope = rememberCoroutineScope()
    Stack(Modifier.pt(10), gap = 5) {
        HeroBlock(Language.text(Msg.ResetPasswordTitle), Language.text(if (flow.step == PasswordResetFlow.Step.Email) Msg.ResetPasswordIntro else Msg.CodeSent).takeIf { flow.step != PasswordResetFlow.Step.Done })
        when (flow.step) {
            PasswordResetFlow.Step.Email -> {
                AppField("Email", flow.email, { flow.email = it }, keyboard = KeyboardType.Email)
                flow.error?.let { AppAlert(it, destructive = true) }
                AppButton(Language.text(Msg.SendCode), { scope.launch { flow.send() } }, fullWidth = true, busy = flow.busy, enabled = flow.canSend)
            }
            PasswordResetFlow.Step.Code -> {
                Muted(flow.email, A.type.body, Modifier.onTap { flow.editEmail() })
                AppField(Language.text(Msg.ResetCode), flow.code, { flow.code = it.filter(Char::isLetterOrDigit).take(12) }, keyboard = KeyboardType.Number, numeric = true)
                AppField(Language.text(Msg.NewPassword), flow.password, { flow.password = it }, password = true, hint = tooShort(minLength))
                flow.error?.let { AppAlert(it, destructive = true) }
                AppButton(Language.text(Msg.SetNewPassword), { scope.launch { flow.submit() } }, fullWidth = true, busy = flow.busy, enabled = flow.canReset)
                AppButton(Language.text(Msg.ResendCode), { scope.launch { flow.send() } }, fullWidth = true, variant = ButtonVariant.Link, enabled = !flow.busy)
            }
            PasswordResetFlow.Step.Done -> {
                AppAlert(Language.text(Msg.PasswordChanged))
                AppButton(Language.text(Msg.BackToSignIn), onDone, fullWidth = true)
            }
        }
        if (flow.step != PasswordResetFlow.Step.Done) Txt(Language.text(Msg.BackToSignIn), A.type.body, A.colors.primary, Modifier.onTap(onBack))
    }
}

private fun tooShort(n: Int) = Language.text(Msg.PasswordTooShort).replace("{n}", n.toString())
