package kmp.bootstrap.appkit.ui

import kmp.bootstrap.appkit.Language
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PasswordResetFlowTest {
    @BeforeTest fun en() { Language.current = "en" }
    @AfterTest fun reset() { Language.reset() }

    @Test fun emailThenCodeThenDone() = runBlocking {
        val sent = mutableListOf<String>()
        var resetWith: Triple<String, String, String>? = null
        val flow = PasswordResetFlow(sendCode = { sent += it; null }, reset = { e, c, p -> resetWith = Triple(e, c, p); null })
        flow.email = "  a@b.test "
        flow.send()
        assertEquals(listOf("a@b.test"), sent)
        assertEquals(PasswordResetFlow.Step.Code, flow.step)
        flow.code = " 123456 "; flow.password = "new-password-1"
        flow.submit()
        assertEquals(Triple("a@b.test", "123456", "new-password-1"), resetWith)
        assertEquals(PasswordResetFlow.Step.Done, flow.step)
        assertEquals("", flow.password, "password is not kept in memory after the reset")
    }

    @Test fun shortPasswordIsRefusedWithoutCallingTheServer() = runBlocking {
        var calls = 0
        val flow = PasswordResetFlow(sendCode = { null }, reset = { _, _, _ -> calls++; null }, minLength = 10)
        flow.email = "a@b.test"; flow.send()
        flow.code = "123456"; flow.password = "short"
        flow.submit()
        assertEquals(0, calls)
        assertEquals("Use at least 10 characters.", flow.error)
        assertEquals(PasswordResetFlow.Step.Code, flow.step)
    }

    @Test fun serverErrorsStayOnTheStepAndShowTheMessage() = runBlocking {
        val flow = PasswordResetFlow(sendCode = { null }, reset = { _, _, _ -> "Wrong or expired code." })
        flow.email = "a@b.test"; flow.send()
        flow.code = "000000"; flow.password = "new-password-1"
        flow.submit()
        assertEquals("Wrong or expired code.", flow.error)
        assertEquals(PasswordResetFlow.Step.Code, flow.step)
        // Resend the code: clears the error and the old code, stays on the code step.
        flow.send()
        assertNull(flow.error); assertEquals("", flow.code); assertEquals(PasswordResetFlow.Step.Code, flow.step)
    }

    @Test fun exceptionsBecomeAMessageAndBusyIsCleared() = runBlocking {
        val flow = PasswordResetFlow(sendCode = { throw IllegalStateException("offline") }, reset = { _, _, _ -> null })
        flow.email = "a@b.test"; flow.send()
        assertEquals("offline", flow.error)
        assertTrue(!flow.busy)
        assertEquals(PasswordResetFlow.Step.Email, flow.step)
    }

    @Test fun cannotSendWithoutAnEmail() = runBlocking {
        var calls = 0
        val flow = PasswordResetFlow(sendCode = { calls++; null }, reset = { _, _, _ -> null })
        flow.email = "not-an-email"; flow.send()
        assertEquals(0, calls)
    }
}
