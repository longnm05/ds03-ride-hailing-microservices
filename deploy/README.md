# Triển khai DS03

Chạy lệnh tại thư mục gốc repository. Cần Docker Desktop đang hoạt động và tệp `.env` tạo từ `.env.example`. Nếu `.env` đã có, giữ lại mật khẩu và dữ liệu hiện tại.

```powershell
docker compose --env-file .env -f deploy/docker-compose.yml up -d --build
docker compose --env-file .env -f deploy/docker-compose.yml ps
```

Mở `http://localhost:8080`. Sáu service có cổng 8081–8086; RabbitMQ Management ở `http://localhost:15672` (tài khoản từ `.env`). Mỗi service dùng database và tài khoản MySQL riêng. Hai volume `mysql_data` và `rabbitmq_data` giữ dữ liệu qua lần dừng/khởi động lại.

Nếu Maven trong Docker không tải được dependency nhưng máy đã có cache Maven ở `%USERPROFILE%\.m2\repository`, build bằng cache sẵn có:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-with-local-cache.ps1
```

Script build các JAR trên ổ dự án bằng Maven container và cache host chỉ đọc, tạo image chạy rồi khởi động lại service cùng web UI. Có thể chọn service: `& .\scripts\build-with-local-cache.ps1 -Services @('trip-service','matching-service')`. Identity Service hiện dùng `docker compose build identity-service` khi cần build lại.

Sau khi đổi một backend bằng Compose, khởi động lại `web-ui` để Nginx cập nhật địa chỉ container: `docker compose --env-file .env -f deploy/docker-compose.yml up -d --force-recreate web-ui`.

Để tiết kiệm RAM, dừng toàn bộ khi không làm dự án bằng `docker compose --env-file .env -f deploy/docker-compose.yml stop`; chạy lại bằng `docker compose --env-file .env -f deploy/docker-compose.yml start`. Không dùng `down -v` nếu muốn giữ database và hàng đợi.

Database MySQL được khởi tạo từ `deploy/mysql/init/` trong lần tạo volume đầu. Với volume cũ có cột `notifications.payload` kiểu `TINYTEXT`, áp dụng SQL tại `deploy/mysql/migrations/02-notification-payload.sql` một lần để chứa đủ dữ liệu event.
