package kmp.bootstrap.appkit.iot

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The LAN ticket key matches the Go server (`recam.LanKey`, vecLanOwner/vecLanViewer in server/app/recam/vectors_test.go). The handshake
 * steps and frame MACs are checked with Python's independent `hmac` (values below).
 */
class LanAuthTest {
    private val uid = "01900000-0000-7000-8000-000000000001"
    private val owner = "db60b527f6655c4e1fc9573c837d8165a33aa190d1bf2f48a2e488251e3f0a74"

    @Test fun keyMatchesGoServer() = runTest {
        assertEquals(owner, LanAuth.key("l0c4l-key-0001", "dev123", uid, "owner", 1_763_280_000))
        assertEquals("32db56e40f8b926de4c27348ed59646566e793e374f6b940bc4332619f9a75c5", LanAuth.key("l0c4l-key-0001", "dev123", uid, "viewer", 1_763_280_000))
        assertNotEquals(owner, LanAuth.key("l0c4l-key-0001", "dev123", uid, "owner", 1_763_280_001), "exp is part of the key")
        assertFailsWith<IllegalArgumentException> { LanAuth.key("l0c4l-key-0001", "dev|123", uid, "owner", 1) }
        assertFailsWith<IllegalArgumentException> { LanAuth.key("", "dev123", uid, "owner", 1) }
    }

    @Test fun handshakeAndFrameMacs() = runTest {
        assertEquals("fccb62bbc1d9c51053ed63bd66b71bb1445b8d63e7eb8ee53b0c528a153bacd3", LanAuth.proof(owner, "viewer", "nc", "nv"))
        assertEquals("0986ff8ee79a775a0dd113dea155f5838d801f5727de3155e3af39713dcb50a7", LanAuth.proof(owner, "camera", "nv", "nc"))
        val s = LanAuth.sessionKey(owner, "nc", "nv")
        assertEquals("cb9b33d90e9484ce058d62221f852fae8ac547ae0f4c5659578bb3de06b0d9b2", s)
        assertEquals("1ba02ef4bbacb574300fd77c6de947bced356d77196e72e0dff3456be2ca0117", LanAuth.frameMac(s, "v2c", 0, """{"x":1}"""))
        assertNotEquals(LanAuth.frameMac(s, "v2c", 0, """{"x":1}"""), LanAuth.frameMac(s, "v2c", 1, """{"x":1}"""), "seq is part of the mac")
        assertNotEquals(LanAuth.frameMac(s, "v2c", 0, """{"x":1}"""), LanAuth.frameMac(s, "c2v", 0, """{"x":1}"""), "and the direction")
    }

    @Test fun sameComparesHexSafely() {
        assertTrue(LanAuth.same("ABcd", "abCD"))
        assertFalse(LanAuth.same("abcd", "abce"))
        assertFalse(LanAuth.same("zz", "zz"), "not hex: never equal")
    }
}
