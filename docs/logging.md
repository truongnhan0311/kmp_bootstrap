# logging.md — chuẩn log và số đo chung cho app và server

Chuẩn này áp dụng cho **mọi app dùng kit** (Kotlin, `appkit-core`) và **server của app đó** (Go hoặc ngôn ngữ khác). Mục tiêu:
log của app và server gộp được vào một chỗ (Loki/Grafana, `jq`, `grep`), lọc được theo cùng khoá, và số đo theo quy tắc của Prometheus.

## 1. Dòng log

Một dòng = **một đối tượng JSON** (NDJSON), UTF-8, kết thúc bằng `\n`. Khoá theo đúng thứ tự:

| # | Khoá | Bắt buộc | Giá trị |
|---|---|---|---|
| 1 | `ts` | có | Thời điểm UTC, **luôn 3 chữ số mili-giây**: `2026-12-04T03:00:00.120Z` |
| 2 | `level` | có | `debug`, `info`, `warn`, `error` |
| 3 | `src` | có | Nguồn: `app` hoặc `server` (tiền tố bắt buộc để tách log hai bên) |
| 4 | `comp` | có | Thành phần, lấy từ **danh sách cố định của app** (ví dụ `http, auth, mqtt, webrtc, ui`) |
| 5 | `msg` | có | Câu **tiếng Anh cố định**, không ghép biến: `"session ended"`, không phải `"session s1 ended after 310s"` |
| 6 | trường chung | | Đặt một lần cho cả tiến trình. App: `plat` (`android/ios/desktop`), `ver`, `mode`… Server: `role`, `node`, `ver` |
| 7 | trường sự kiện | | Biến của sự kiện này: `sid`, `dur_ms`, `status`… |
| 8 | `err` | | `"Kiểu: thông điệp"` của lỗi đi kèm, luôn ở cuối |

```json
{"ts":"2025-12-04T03:00:00.120Z","level":"info","src":"app","comp":"webrtc","msg":"session ended","plat":"android","ver":"0.4.0","mode":"viewer","sid":"s_7f3a","dur_s":310,"relay":true,"reason":"user_ended"}
{"ts":"2025-12-04T03:00:02.500Z","level":"warn","src":"server","comp":"http","msg":"request done","role":"api","node":"api-1","req_id":"8f2c1a","method":"POST","route":"/v1/sessions","status":503,"dur_ms":12,"uid":42}
```

**Tên khoá:** `snake_case`, đơn vị ở đuôi (`dur_ms`, `size_bytes`, `dur_s`). Khoá dành riêng `ts level src comp msg err`
không bị trường khác ghi đè (trường trùng tên bị bỏ). Trường sự kiện trùng tên với trường chung thì trường sự kiện thắng.
Khoá trùng trong cùng danh sách: giữ cái đầu.

**Giá trị:** chuỗi, số nguyên, `true/false`, `null`. Số thực nguyên vẹn in như số nguyên (`1.0` → `1`); dùng số nguyên (ms, kbps,
phần nghìn) để mọi ngôn ngữ in giống nhau. Kiểu khác in thành chuỗi.

**Thoát chuỗi:** chỉ `"` → `\"`, `\` → `\\`, `\n \r \t \b \f`, ký tự điều khiển khác → `\u00xx` (chữ thường). Không thoát `< > &`,
không thoát chữ có dấu hay emoji (giữ UTF-8). Chú ý: `encoding/json` của Go mặc định thoát `<>&`, nên server tự viết bộ mã hoá.

## 2. Che bí mật

1. Theo **tên khoá** (không phân biệt hoa thường): chứa `password`/`passwd` → `"[redacted]"`; chứa `token`, `secret`, `api_key`,
   `authorization` → giữ **20 ký tự cuối** nếu giá trị dài ≥ 40 (`"[redacted…<20 ký tự>]"`), ngắn hơn thì `"[redacted]"`;
   giá trị bắt đầu bằng `Bearer ` giữ chữ `Bearer ` rồi che phần sau. Giá trị `null` giữ `null` (trừ mật khẩu).
2. Mọi chuỗi còn lại (cả `msg`, `err`) qua bộ lọc văn bản tự do (`Redactor.redact`): `password=…`, `token=…`, `secret=…`,
   `api_key=…`, `Authorization: …`, `Bearer …`. Biểu thức chính quy ở `appkit-core/…/Log.kt` (`Redactor`); bên khác chép y hệt.
3. Log gửi đi (`LogExport`) che thêm email và đuôi địa chỉ IP.
4. Không bao giờ ghi hình, tiếng, nội dung file người dùng vào log.

## 3. Vector khoá

`docs/log-vectors.json`: mỗi mục có `event` (đầu vào) và `line` (dòng phải ra, **đúng từng byte**). Dòng mong đợi được sinh bằng một
bản cài đặt tham chiếu độc lập. Kit kiểm bằng `LogVectorsTest`; server **chép file này** vào test của mình và kiểm y như vậy.
Đổi chuẩn = sửa vector trước, rồi sửa cả hai bên.

## 4. Mức log

| Mức | Khi nào |
|---|---|
| `error` | Hỏng việc người dùng đang làm, cần sửa code (không vào xem được, ghi file hỏng) |
| `warn` | Hỏng nhưng tự hồi phục / thử lại được (mất MQTT, request 5xx, relay chậm) |
| `info` | Mốc vòng đời: đăng nhập, phiên bắt đầu/kết thúc, đổi chế độ, đổi chất lượng |
| `debug` | Chi tiết để gỡ lỗi; bản phát hành có thể tắt (`AppLog.minLevel`) |

## 5. Số đo (Prometheus)

- Tên: `<app>_<src>_<tên>_<đơn vị>`, `snake_case`, ví dụ `recam_server_http_requests_total`, `recam_app_session_setup_seconds`.
  `src` là `server` (server tự đo) hoặc `app` (server tính từ báo cáo app gửi về; app không bị Prometheus quét).
- Đơn vị gốc ở đuôi: `_seconds`, `_bytes`, `_ratio`; counter luôn `_total`. Không dùng ms trong tên số đo.
- Nhãn chỉ có **ít giá trị** (nền tảng, phiên bản, vai, đường dẫn mẫu `/v1/cameras/{id}`, mã trạng thái, kết quả).
  **Không bao giờ** dùng mã người dùng, thiết bị, phiên, request làm nhãn: các mã đó chỉ nằm trong dòng log.
- Đẩy log vào Loki chỉ gắn nhãn `{src, role, level}`; mọi thứ khác lọc trong nội dung JSON.

## 6. Dùng trong app (Kotlin)

```kotlin
AppLog.install(ConsoleSink(), RotatingFileSink(platformLogDir("my-app")))   // AppKit.start(...) đã làm sẵn
AppLog.setContext("plat" to "android", "ver" to BuildConfig.VERSION)
AppLog.putContext("mode", "viewer")
AppLog.i("webrtc", "session ended", "sid" to sid, "dur_s" to 310)
AppLog.w("mqtt", "connect failed", "attempt" to 3, error = e)
```

Sink tự viết theo kiểu cũ (`write(level, tag, message, error)`) vẫn chạy: nhận `msg k=v …` dạng chữ.
