# appkit-mqtt — an MQTT client that keeps itself connected

An MQTT 3.1.1 client written in Kotlin for Android, iOS and desktop. Start it once and leave it: network drops, broker restarts and expiring
passwords all reconnect by themselves. Needs only `appkit-core` and Ktor.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-mqtt") }
```

## Connect and receive

<!-- snippet: mqtt-connect -->
```kotlin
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
```
<!-- /snippet -->

| Situation | How |
|---|---|
| Expiring passwords (5-minute device password, single-use session ticket) | `password` is a function, called on every connect |
| Network drop | reconnect after 1s, 2s, 4s… up to 30s, with ±20% jitter so a thousand devices do not reconnect at once |
| After reconnecting | every topic with listeners is subscribed again |
| `publish` QoS 1 | suspends until the broker acknowledges; if the link drops midway it is resent (DUP flag) after reconnecting. Receivers must de-duplicate (`DuplicateFilter` in `appkit-iot`) |
| `publish` QoS 0 while offline | throws `MqttNotConnectedException` (no queue) |
| Several listeners on one topic | one SUBSCRIBE; UNSUBSCRIBE when the last listener stops |
| Silent broker | ping every `keepAlive`; nothing heard for 1.5× → treated as a drop (`MqttError.Kind.Timeout`). The silence watchdog is a separate coroutine, so a stuck send cannot hide a dead link |
| Real network loss | the broker publishes the Last Will (e.g. presence "offline") |
| `stop()` | sends DISCONNECT, so **no** Last Will; cancels pending publishes |

## State

<!-- snippet: mqtt-state -->
```kotlin
val state = client.state.value
val text = when (state) {
    MqttState.Connected -> "connected"
    is MqttState.Waiting -> if (state.lastError.badCredentials) "wrong password" else "retry in ${state.retryIn}"
    is MqttState.Connecting, MqttState.Idle -> "connecting"
    MqttState.Stopped -> "stopped"
}
client.stop()                                           // DISCONNECT: the broker does NOT publish the Last Will
```
<!-- /snippet -->

`MqttError.kind`: `Network`, `Refused` (broker refused, `code` 4 = bad user/password, 5 = not authorized), `Protocol`, `Timeout`.

## Transports

| | Platforms | When |
|---|---|---|
| `WebSocketConnector("wss://…/mqtt")` | Android, iOS, desktop | **Default for apps**: port 443 is rarely blocked, TLS handled by the Ktor engine (OkHttp, Darwin, CIO). Sends the `mqtt` subprotocol |
| `TcpConnector(host, port)` | desktop (JVM) only | tests, tools, servers. No TLS |

For a proxy or custom certificates pass your own `HttpClient` to `WebSocketConnector(url, client)` (it must install the `WebSockets` plugin).

## Limits

- QoS 0 and 1 only (no QoS 2). No session kept between connections: `cleanSession = true` is the tested mode.
- Pending QoS 1 messages live in memory: killing the app loses them. If you need more, store and resend them in the app.

## Verified / not verified

- **JVM, on every change:** the packet codec (spec bytes, length boundaries 127/128/16383/16384, split or merged packets, corrupt data),
  the client against a fake broker over real sockets (wrong password, drops, QoS 1 resend, Last Will, keepalive, a broker that never sends CONNACK, unsubscribe, stuck sends and closes: `StuckLinkTest`),
  WebSocket over a real Ktor server.
- **Run by hand against a real broker** (mochi-mqtt v2.7.9 in the Recam server) over both WebSocket and TCP: `RealBrokerTest` (skipped unless an environment variable is set, see the top of the file).
- **In production on Android/iOS** in the Recam app (OkHttp/Darwin engines, `wss://` over real TLS).
