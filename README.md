# DS03 Ride-Hailing Microservices

Bài tập lớn môn **Các hệ thống phân tán** – đề tài DS03: xây dựng hệ thống gọi xe theo kiến trúc microservices, mô phỏng Grab/Uber.

Báo cáo: [docs/report.pdf](docs/report.pdf) · Kiến trúc chi tiết: [docs/architecture.md](docs/architecture.md) · Ma trận kiểm thử: [tests/README.md](tests/README.md)

## 1. Mô tả dự án

**RideLink** cho phép hành khách đặt xe, hệ thống tự ghép tài xế rảnh gần nhất, tài xế nhận hoặc từ chối chuyến, hoàn thành chuyến và thanh toán giả lập; hành khách và tài xế nhận thông báo theo từng bước.

Hệ thống gồm **6 business microservice** Spring Boot chạy độc lập, mỗi service có database MySQL và tài khoản MySQL riêng, giao tiếp qua **REST** (đồng bộ) và **RabbitMQ** (bất đồng bộ).

Các cơ chế phân tán đã hiện thực:

- **Kiểm soát đồng thời:** một tài xế không bao giờ bị gán cho hai chuyến (reserve có điều kiện AVAILABLE→BUSY + khóa lạc quan `@Version` tại `driver-service`).
- **Saga + bù trừ:** `trip-service` điều phối; thanh toán thất bại hoặc `payment-service` không phản hồi → hủy chuyến và trả tài xế về AVAILABLE.
- **Thông điệp tin cậy:** `eventId`, header `Idempotency-Key`, `X-Correlation-Id`, khử trùng lặp ở consumer, retry 3 lần có backoff, Dead-Letter Queue.
- **Chịu lỗi:** queue bền vững, timeout cho lời gọi REST (2 s kết nối / 3 s đọc); dừng một service rồi khởi động lại vẫn xử lý tiếp message tồn đọng.
- **Bảo mật:** JWT, BCrypt, phân quyền theo vai trò và chủ sở hữu, khóa nội bộ giữa các service, bí mật lấy từ `.env`.

## 2. Kiến trúc

```
                     Trình duyệt (hành khách / tài xế / dashboard)
                                       │ HTTP + JWT
                          Nginx web-ui :8080 (reverse proxy)
        ┌──────────────┬───────────────┼───────────────┬──────────────────┐
 identity :8081   driver :8082     trip :8083      payment :8085   notification :8086
                       ▲  ▲        (Saga) │  ▲  ──REST──▶ payment
                       │  └── REST ───────┘  │
                       └──REST── matching :8084 ──REST──┘
                                       │
              RabbitMQ: exchange ds03.events (topic) + ds03.dlx (dead-letter)
              MySQL: identity_db, driver_db, trip_db, matching_db, payment_db, notification_db
```

| Service | Cổng | Trách nhiệm | Database |
| --- | --- | --- | --- |
| `identity-service` | 8081 | Đăng ký, đăng nhập, phát JWT, vai trò PASSENGER/DRIVER | `identity_db` |
| `driver-service` | 8082 | Hồ sơ tài xế, trạng thái, vị trí; reserve/release tài xế | `driver_db` |
| `trip-service` | 8083 | Vòng đời chuyến, tính cước, idempotency key, điều phối Saga | `trip_db` |
| `matching-service` | 8084 | Nhận `trip.requested`, chọn tài xế gần nhất, gán chuyến | `matching_db` |
| `payment-service` | 8085 | Thanh toán giả lập, idempotent theo `tripId` | `payment_db` |
| `notification-service` | 8086 | Nhận event vòng đời, lưu thông báo | `notification_db` |
| `web-ui` (Nginx) | 8080 | Giao diện + reverse proxy (không tính là business service) | — |
| RabbitMQ | 5672 / 15672 | Message broker, trang quản trị | volume `rabbitmq_data` |
| MySQL 8.4 | 3306 | 6 database tách biệt | volume `mysql_data` |

**Luồng chính:** hành khách `POST /trips` → `trip-service` lưu chuyến REQUESTED và phát `trip.requested` → `matching-service` lấy tài xế AVAILABLE, reserve qua `driver-service`, gán vào chuyến → tài xế accept → complete → `trip-service` gọi `payment-service` → COMPLETED (hoặc bù trừ: CANCELLED + release tài xế) → `notification-service` lưu thông báo từ các event `trip.#`, `payment.*`, `driver.*`.

Queue và DLQ: `matching.trip-requested.v2` → `matching.trip-requested.dlq`; `notification.lifecycle-events` → `notification.lifecycle-events.dlq`.

## 3. Yêu cầu môi trường

| Thành phần | Phiên bản | Ghi chú |
| --- | --- | --- |
| Docker Desktop (kèm Docker Compose v2) | 4.x trở lên | Trên Windows cần bật WSL2 |
| RAM trống | ≥ 6 GB | Tổng giới hạn bộ nhớ các container khoảng 4,5 GB |
| PowerShell | 5.1 trở lên | Để chạy các script kiểm thử trong `scripts/` |
| Trình duyệt | Chrome / Edge / Firefox | Cần Internet để tải bản đồ OpenStreetMap (offline vẫn nhập tọa độ tay được) |
| Cổng trống | 8080–8086, 3306, 5672, 15672 | |

Không cần cài Java hay Maven trên máy: mã nguồn được build bên trong Docker (Java 21, Spring Boot 3.5).

## 4. Cài đặt

```powershell
git clone https://github.com/longnm05/ds03-ride-hailing-microservices.git
cd ds03-ride-hailing-microservices
copy .env.example .env
```

Mở `.env` và **đổi toàn bộ mật khẩu/khóa** thành giá trị riêng. `JWT_SECRET` phải dài ít nhất 32 ký tự. Tệp `.env` đã nằm trong `.gitignore`, không được commit.

## 5. Chạy hệ thống

Chạy từ thư mục gốc repository:

```powershell
# Build và khởi động toàn bộ (lần đầu mất vài phút)
docker compose --env-file .env -f deploy/docker-compose.yml up -d --build

# Kiểm tra các container
docker compose --env-file .env -f deploy/docker-compose.yml ps
```

| Địa chỉ | Nội dung |
| --- | --- |
| http://localhost:8080 | Giao diện: đăng nhập, hành khách, tài xế, dashboard |
| http://localhost:15672 | RabbitMQ Management (tài khoản trong `.env`) |
| http://localhost:8080/trip/actuator/health | Health check (tương tự cho `/identity`, `/driver`, `/matching`, `/payment`, `/notification`) |

Lệnh thường dùng:

```powershell
# Xem log một service
docker compose --env-file .env -f deploy/docker-compose.yml logs -f trip-service

# Dừng / chạy lại toàn bộ (giữ nguyên dữ liệu)
docker compose --env-file .env -f deploy/docker-compose.yml stop
docker compose --env-file .env -f deploy/docker-compose.yml start

# Build lại một service sau khi sửa code, rồi làm mới Nginx
docker compose --env-file .env -f deploy/docker-compose.yml up -d --build trip-service
docker compose --env-file .env -f deploy/docker-compose.yml up -d --force-recreate web-ui
```

Không dùng `down -v` nếu muốn giữ database và hàng đợi. Nếu Maven trong Docker không tải được thư viện, xem cách build bằng cache có sẵn trong [deploy/README.md](deploy/README.md).

### Kiểm thử tự động

Khi tất cả container đã chạy:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke-test.ps1                 # luồng chính, phân quyền, bù trừ
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-no-driver.ps1             # hết tài xế
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-concurrent-matching.ps1   # hai khách tranh một tài xế
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-notification-recovery.ps1 # dừng/khởi động lại service
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-performance.ps1 -Requests 200 -Concurrency 20
```

Mỗi script in `PASS: ...` khi thành công. Chi tiết xem [tests/README.md](tests/README.md).

## 6. Kịch bản demo

| # | Kịch bản | Cách thực hiện | Kết quả quan sát |
| --- | --- | --- | --- |
| 1 | Khởi động các service độc lập | `docker compose ... ps`; mở trang Dashboard | 9 container chạy, 6 service báo UP |
| 2 | Tài xế sẵn sàng | Đăng ký tài khoản DRIVER, tạo hồ sơ, chọn vị trí, bật **Sẵn sàng** | Trạng thái AVAILABLE, event `driver.status.changed` |
| 3 | Hành khách đặt xe | Đăng ký PASSENGER (trình duyệt/tab ẩn danh khác), chọn điểm đón/đến trên bản đồ, đặt xe | REQUESTED → DRIVER_ASSIGNED trong vài giây |
| 4 | Matching chọn tài xế | `docker compose ... logs matching-service` | Log `event=trip.requested ... result=assigned` |
| 5 | Tài xế nhận và hoàn thành chuyến | Trang tài xế: **Chấp nhận** → **Hoàn tất & thanh toán trả sau** | COMPLETED, tài xế về AVAILABLE, thông báo ở cả hai phía |
| 6 | Hai hành khách cùng gọi một tài xế | `scripts/test-concurrent-matching.ps1` | 1 chuyến DRIVER_ASSIGNED, 1 chuyến CANCELLED/NO_DRIVER |
| 7 | Thanh toán thất bại → bù trừ | `docker compose ... stop payment-service`, rồi tài xế bấm **Hoàn tất & thanh toán trả sau** (hoặc gọi API `POST /trips/{id}/complete?simulatePaymentFailure=true`, có sẵn trong `smoke-test.ps1`) | CANCELLED/PAYMENT_FAILED, tài xế về AVAILABLE, log `event=payment.charge ... result=failed` |
| 8 | Dừng service giữa luồng, khởi động lại | `stop notification-service` (hoặc `matching-service`) → đặt xe → xem queue trên RabbitMQ Management → `start` lại | Message chờ trong queue, sau khi khởi động lại được xử lý tiếp |
| 9 | Retry và DLQ | Trên RabbitMQ Management, publish vào `ds03.events` routing key `trip.requested` một message có `eventId` sai định dạng | Matching thử 3 lần, message chuyển vào `matching.trip-requested.dlq` |

Dùng cùng `correlationId` trong log của `trip-service`, `matching-service`, `notification-service` để chỉ ra một yêu cầu đi qua nhiều service.

## 7. Cấu trúc repository

```
src/        mã nguồn 6 microservice và web-ui
deploy/     docker-compose.yml, khởi tạo MySQL, migration
tests/      ma trận kiểm thử và kịch bản
scripts/    build, smoke test, test đồng thời, gây lỗi, đo hiệu năng
docs/       tài liệu kiến trúc, báo cáo, slide
.env.example  cấu hình mẫu (không chứa bí mật thật)
```

## 8. Phân công nhóm

| Thành viên | MSSV | GitHub | Phụ trách |
| --- | --- | --- | --- |
| Nguyễn Mạnh Long | B23DCCE062 | longnm05 | Identity Service, Driver Service, Docker Compose |
| Ngô Phạm Duy Anh | B23DCCN030 | maycuademtrang | Trip Service, Matching Service, xử lý đồng thời và Saga |
| Lương Đức Thái | B23DCVT387 | Thaild057 | Payment Service, Notification Service, giao diện và kiểm thử |
