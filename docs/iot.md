# appkit-iot — a Tuya-style device protocol

The parts **every IoT app shares**: device-signed requests, the device MQTT password, the `header` + `msg` message envelope, readable pairing codes,
typed data points. Needs only `appkit-core` and does no networking: the app sends with `appkit-network` / MQTT / DataChannel.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-iot") }
```

What belongs to **the app** stays in the app: MQTT topic names, the concrete DP list, API paths, message kinds (`type`).

## Devices sign requests

After activation a device keeps `devid` + `seckey` and signs every request instead of holding a JWT:

```
X-Sign = hex(HMAC-SHA256(seckey, METHOD + "\n" + PATH + "\n" + X-Time + "\n" + hex(SHA-256(body))))
X-Time = Unix milliseconds; more than 5 minutes of skew is rejected (replay protection)
MQTT password = ts + ":" + hex(HMAC-SHA256(seckey, devid + ":" + ts)), ts in Unix SECONDS, valid for 300 seconds
```

Byte-for-byte identical to Recam's Go server: the tests use vectors generated from the Go code, and the server locks the same vectors.

<!-- snippet: iot-sign -->
```kotlin
// devid + seckey come from activation; keep them in AppStorage.secrets, NEVER in prefs.
val signer = DeviceSigner(seckey)
val headers = signer.headers("dev123", "PUT", "/v1/devices/dev123/info", body.encodeToByteArray())
// → X-Devid, X-Time, X-Sign: add to the request (path without the query string)
val mqttPassword = MqttDeviceAuth.password(seckey, "dev123")   // MQTT username is the devid; make a new one for every connect
```
<!-- /snippet -->

`DeviceSigner.verify` (and `MqttDeviceAuth.verify`) return `SignCheck.Ok | BadSignature | ClockSkew | Malformed`, using a constant-time comparison.

## Message envelope

```json
{"header":{"v":1,"id":"m1","from":"api","to":"dev123","sessionid":"s1","type":"offer","ts":1763280000000},"msg":{...}}
```

Field names match the Go server (`sessionid`, `trace_id`, `security_level`); empty fields are omitted (like `omitempty`). `decode` checks the version,
`from`/`to`/`type`/`ts`, a 64 KB limit, and **never throws** on unknown data.

<!-- snippet: iot-envelope -->
```kotlin
val dedupe = DuplicateFilter()                                  // QoS 1 may deliver a message twice
when (val r = EnvelopeCodec.decode(received)) {                 // never throws on unknown data
    is EnvelopeResult.Ok -> if (dedupe.firstSeen(r.envelope.header.id)) handle(r.envelope)
    is EnvelopeResult.Invalid -> println("drop: ${r.reason}")  // English reason, for logs
}
val reply = Envelope.of(type = "dp.report", from = "dev123", to = "api", msg = buildJsonObject { put("ok", true) })
val text = EnvelopeCodec.encode(reply)                          // send over MQTT / DataChannel
```
<!-- /snippet -->

## Pairing codes

8 characters from a 32-character alphabet without `0 O 1 I`, shown as two groups. The server makes the code and tracks its expiry; the app only shows and validates the format.

<!-- snippet: iot-pairing -->
```kotlin
val shown = PairingCode.Default.format("K7Q2M9XA")               // "K7Q2 M9XA" to show large on screen
val typed = PairingCode.Default.normalize(" k7q2-m9xa ")        // "K7Q2M9XA"; null if malformed → tell the user at once, skip the server
```
<!-- /snippet -->

## LAN tickets (`LanAuth`)

Lets the app and a device talk directly on the home network when the cloud is unreachable (like Tuya's LAN path, using `localkey`): ticket key
`HMAC(localkey, "lan-v1|devid|uid|role|exp")`, a two-way nonce handshake (`proof`), a connection key and a per-frame MAC (`frameMac`, with direction
and sequence number). Vectors match Recam's Go server (`recam.LanKey`). Keep tickets in `AppStorage.secrets`, never in prefs.

## Data points

<!-- snippet: iot-dps -->
```kotlin
val schema = DpSchema(listOf(                                   // the DP list belongs to the app
    DpSpec("101", "torch", DpType.Bool),
    DpSpec("103", "max_viewers", DpType.Integer(1, 10)),
    DpSpec("104", "battery", DpType.Integer(0, 100), writable = false),
))
val state = schema.validate(report)                             // reports: unknown DPs are ignored, wrong types are errors
val command = schema.command("torch" to true, "max_viewers" to 3)   // commands: type, range and read-only checks → {"101":true,"103":3}
```
<!-- /snippet -->

| Type | Check |
|---|---|
| `DpType.Bool` | real `true`/`false` (the string `"true"` is rejected) |
| `DpType.Integer(min, max, step)` | an integer in range, a multiple of the step from `min` |
| `DpType.Enum(values)` | a string from the list |
| `DpType.Text(maxLength)` | a string no longer than the limit |

Reports from devices: unknown DPs are ignored (a newer device still works with an older app). Outgoing commands: unknown or read-only DPs are errors.

## Verified / not verified

Everything is `commonMain` with tests on the JVM (`./gradlew -PdesktopOnly=true :appkit-iot:desktopTest`). There is no platform-specific code.
