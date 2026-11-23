# Kiểm thử tích hợp DS03

Chạy từ thư mục gốc khi tất cả container đã lên. Các script tạo dữ liệu demo riêng và kiểm tra phản hồi thực qua Nginx/API. Một số script tạm đổi trạng thái tài xế rồi khôi phục trong `finally`; tránh chạy song song với demo thật.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke-test.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-no-driver.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-concurrent-matching.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-notification-recovery.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-performance.ps1
```

| Yêu cầu mục 9 | Bằng chứng kiểm thử |
| --- | --- |
| Ít nhất 8 chức năng | `smoke-test.ps1`: đăng ký vai trò, tạo tài xế, bật sẵn sàng, tạo chuyến, ghép tài xế, nhận chuyến, hoàn thành, thanh toán, thông báo, từ chối; `test-no-driver.ps1`: hết tài xế |
| 2 đồng thời/xung đột | `test-concurrent-matching.ps1`: hai khách tranh một tài xế; `smoke-test.ps1`: cập nhật tài xế BUSY và dùng lại idempotency key trái chủ sở hữu trả HTTP 409 |
| 2 lỗi/phục hồi | `smoke-test.ps1`: thanh toán thất bại và trả tài xế; `test-notification-recovery.ps1`: dừng Notification Service, tạo event, khởi động lại và nhận event đã xếp hàng |
| 2 bảo mật/đầu vào | `smoke-test.ps1`: sai vai trò, sai chủ sở hữu, gọi thanh toán trực tiếp đều bị từ chối; tọa độ ngoài khoảng trả 400, idempotency key sai chủ sở hữu trả 409 |
| 1 hiệu năng | `test-performance.ps1`: đo thời gian phản hồi và thông lượng của health endpoint qua Nginx; ghi kết quả thực nghiệm vào báo cáo |

Các script là kiểm thử tích hợp cho bản demo, chưa thay thế cho kiểm thử tải lớn hay đánh giá độ bền dài hạn. Ghi ngày, cấu hình máy và kết quả đo thực tế vào báo cáo nhóm.
