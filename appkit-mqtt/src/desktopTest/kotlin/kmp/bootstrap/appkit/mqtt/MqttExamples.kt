package kmp.bootstrap.appkit.mqtt

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/**
 * RUNNABLE EXAMPLES for appkit-mqtt (with a fake broker in tests). Blocks between `// region` and `// endregion` are copied into docs/mqtt.md.
 */
class MqttExamples {
    @Test fun device() = runBlocking {
        val broker = FakeBroker()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val connector = TcpConnector("127.0.0.1", broker.port)   // trong app: WebSocketConnector("wss://mq.example.com/mqtt")
        suspend fun devicePassword() = "pw"                       // in an app: MqttDeviceAuth.password(seckey, devid) from appkit-iot
        withTimeout(10.seconds) {
            // region: mqtt-connect
            val client = MqttClient(
                MqttOptions(
                    clientId = "dev123", username = "dev123",
                    password = { devicePassword() },                // called on EVERY connect: expiring passwords stay valid after a drop
                    will = MqttWill("cam/presence/dev123", """{"online":false}""".encodeToByteArray()),   // published by the broker when the link drops
                ),
                connector,
            )
            client.start()                                          // reconnects by itself: 1s, 2s, 4s… up to 30s
            val listening = launch {
                client.subscribe("cam/device/in/dev123").collect { msg ->   // subscribed while collecting; resubscribes after reconnect
                    println("command: ${msg.text}")
                }
            }
            client.awaitConnected()
            client.publish("cam/presence/dev123", """{"online":true}""", qos = 1, retain = true)   // suspends until the broker acknowledges
            // endregion
            // region: mqtt-state
            val state = client.state.value
            val text = when (state) {
                MqttState.Connected -> "connected"
                is MqttState.Waiting -> if (state.lastError.badCredentials) "wrong password" else "retry in ${state.retryIn}"
                is MqttState.Connecting, MqttState.Idle -> "connecting"
                MqttState.Stopped -> "stopped"
            }
            client.stop()                                           // DISCONNECT: the broker does NOT publish the Last Will
            // endregion
            listening.cancel()
            assertEquals("connected", text)
            while (broker.publishes().none { it.topic == "cam/presence/dev123" }) delay(10)
            assertEquals(MqttState.Stopped, client.state.first())
        }
        scope.cancel(); broker.close()
    }
}
