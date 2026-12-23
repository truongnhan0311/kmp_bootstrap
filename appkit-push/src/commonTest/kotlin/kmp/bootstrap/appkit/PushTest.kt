package kmp.bootstrap.appkit

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kmp.bootstrap.appkit.push.DeviceInfo
import kmp.bootstrap.appkit.push.DevicesPushContract
import kmp.bootstrap.appkit.push.PostPushContract
import kmp.bootstrap.appkit.push.PushMessage
import kmp.bootstrap.appkit.push.PushManager
import kmp.bootstrap.appkit.push.PushPermission
import kmp.bootstrap.appkit.push.PushPermissionRequester
import kmp.bootstrap.appkit.push.PushTokenSource
import kmp.bootstrap.appkit.push.PushTokens
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PushTest {
    private val device = { DeviceInfo("Pixel", "Pixel 8", "Android 15", "android") }
    @AfterTest fun reset() { PushTokens.set(null); PushPermission.requester = null }

    private class Calls { val seen = mutableListOf<Triple<HttpMethod, String, String>>() }

    private fun manager(calls: Calls, prefs: KeyValueStore = MemoryKeyValueStore(), token: String? = "fcm1", status: HttpStatusCode = HttpStatusCode.OK, contract: kmp.bootstrap.appkit.push.PushContract = DevicesPushContract(Endpoints.taper())): PushManager {
        val engine = MockEngine { req -> calls.seen += Triple(req.method, req.url.encodedPath, req.body.toByteArray().decodeToString()); respond("{}", status) }
        val client = AuthedClient("https://x.test", MemoryTokenStore("a", "r"), PlainJsonContract(Endpoints.taper()), "app", engine, refreshMarginSeconds = 0)
        return PushManager(client, prefs, contract, appVersion = "1.0", tokenSource = PushTokenSource { token }, device = device)
    }

    @Test fun registersOnceAndNotAgainUntilSomethingChanges() = runTest {
        val calls = Calls(); val m = manager(calls)
        assertTrue(m.registerIfNeeded("u1")); assertTrue(m.registerIfNeeded("u1"))
        assertEquals(1, calls.seen.size, "the second launch does not call the server again")
        assertEquals(HttpMethod.Put, calls.seen[0].first); assertEquals("/api/v2/me/devices", calls.seen[0].second)
        assertTrue(calls.seen[0].third.contains("\"device_id\"") && calls.seen[0].third.contains("fcm1") && calls.seen[0].third.contains("android"))
        m.registerIfNeeded("u2")
        assertEquals(2, calls.seen.size, "a different user registers again")
        PushTokens.set("fcm2"); m.registerIfNeeded("u2")
        assertEquals(3, calls.seen.size, "a new FCM token registers again")
    }

    @Test fun aNewBuildRegistersAgainOnce() = runTest {
        val calls = Calls(); val prefs = MemoryKeyValueStore()
        var build = "99"
        val engine = MockEngine { req -> calls.seen += Triple(req.method, req.url.encodedPath, req.body.toByteArray().decodeToString()); respond("{}", HttpStatusCode.OK) }
        val client = AuthedClient("https://x.test", MemoryTokenStore("a", "r"), PlainJsonContract(Endpoints.taper()), "app", engine, refreshMarginSeconds = 0)
        val m = PushManager(client, prefs, DevicesPushContract(Endpoints.taper()), appVersion = "1.0", tokenSource = PushTokenSource { "fcm1" },
            device = device, buildNumber = { build })
        m.registerIfNeeded("u1"); m.registerIfNeeded("u1")
        assertEquals(1, calls.seen.size)
        build = "104"   // new build installed: same token, same user, same appVersion
        m.registerIfNeeded("u1"); m.registerIfNeeded("u1")
        assertEquals(2, calls.seen.size, "a new build registers again exactly once")
    }

    @Test fun permissionIsRequestedBeforeFirstRegistrationOnly() = runTest {
        var asked = 0
        PushPermission.requester = object : PushPermissionRequester { override fun request() { asked++ } }
        val m = manager(Calls())
        assertTrue(m.registerIfNeeded("u1"))
        assertEquals(1, asked, "asks for permission the first time")
        m.registerIfNeeded("u1")
        assertEquals(1, asked, "does not ask again once registered")
        m.unregister(); m.registerIfNeeded("u1")
        assertEquals(2, asked, "asks again after unregistering (sign-out) and signing in — the OS ignores it if already decided")
    }

    @Test fun aFailingPermissionRequesterNeverBreaksRegistration() = runTest {
        PushPermission.requester = object : PushPermissionRequester { override fun request() = error("boom") }
        assertTrue(manager(Calls()).registerIfNeeded("u1"))
    }

    @Test fun noTokenMeansNoCall() = runTest {
        val calls = Calls()
        assertFalse(manager(calls, token = null).registerIfNeeded())
        assertTrue(calls.seen.isEmpty())
    }

    @Test fun serverRejectionIsRetriedNextTime() = runTest {
        val calls = Calls(); val prefs = MemoryKeyValueStore()
        assertFalse(manager(calls, prefs, status = HttpStatusCode.InternalServerError).registerIfNeeded())
        assertNull(prefs.get("push.registered"), "not remembered as registered when the server refused")
        assertTrue(manager(calls, prefs).registerIfNeeded())
        assertEquals(2, calls.seen.size)
    }

    @Test fun deviceIdSurvivesAndUnregisterUsesIt() = runTest {
        val prefs = MemoryKeyValueStore(); val calls = Calls(); val m = manager(calls, prefs)
        val id = m.deviceId()
        assertEquals(32, id.length); assertEquals(id, manager(Calls(), prefs).deviceId(), "same device, same id")
        m.registerIfNeeded(); m.unregister()
        assertEquals(HttpMethod.Delete, calls.seen.last().first); assertEquals("/api/v2/me/devices/$id", calls.seen.last().second)
        assertNull(prefs.get("push.registered"))
        assertNotEquals(id, manager(Calls(), MemoryKeyValueStore()).deviceId(), "another device, another id")
    }

    @Test fun postContractSendsOneRegistrationAndHasNoUnregisterCall() = runTest {
        val calls = Calls(); val c = PostPushContract(Endpoints.flat(), appKey = "my-app", appName = "My App", buildNumber = "7")
        val m = manager(calls, contract = c)
        m.registerIfNeeded(); m.unregister()
        assertEquals(1, calls.seen.size, "this backend unregisters via /logout, no separate endpoint")
        assertEquals("/push", calls.seen[0].second)
        listOf("\"app\":\"my-app\"", "\"app_name\":\"My App\"", "\"build_number\":\"7\"", "\"device_id\"").forEach { assertTrue(calls.seen[0].third.contains(it), it) }
    }

    @Test fun payloadParsingAcceptsUuidAndSilent() {
        val m = PushMessage.fromData(mapOf("type" to "email", "uuid" to "abc", "silent" to "1", "title" to "T"))
        assertEquals("email", m.type); assertEquals("abc", m.id); assertTrue(m.silent); assertEquals("T", m.title)
        assertTrue(!m.quiet && PushMessage.fromData(mapOf("type" to "event", "quiet" to "1")).quiet)   // shown but silent
        assertEquals("x", PushMessage.fromData(mapOf("id" to "x", "uuid" to "y")).id, "id wins over uuid")
        assertNull(PushMessage.fromData(mapOf("type" to "")).type)
    }
}
