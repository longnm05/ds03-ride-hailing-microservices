# Script hỗ trợ

- `build-with-local-cache.ps1`: build JAR và image bằng cache Maven sẵn có.
- `smoke-test.ps1`: luồng nghiệp vụ chính, quyền truy cập và bù trừ thanh toán.
- `test-no-driver.ps1`: hết tài xế khả dụng.
- `test-concurrent-matching.ps1`: hai hành khách đặt cùng lúc với một tài xế.
- `test-notification-recovery.ps1`: dừng, khởi động lại Notification Service và xác nhận nhận event.
- `test-performance.ps1`: phép đo tải nhỏ qua Nginx.

Chạy lệnh từ thư mục gốc. Chi tiết và phạm vi từng test ở `tests/README.md`.
