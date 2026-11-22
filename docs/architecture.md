# Kiến trúc ban đầu

## Các thành phần

Hệ thống sẽ chạy sáu business service Spring Boot, RabbitMQ và MySQL bằng Docker Compose. Giao diện chạy trên trình duyệt sẽ gọi backend qua HTTP nhưng không được tính là business microservice.

Mỗi business service có tên định danh ổn định và sở hữu database/schema MySQL riêng. Không service nào được đọc hoặc ghi trực tiếp dữ liệu của service khác.

## Luồng nghiệp vụ chính

1. Hành khách gửi yêu cầu chuyến đi đến `trip-service` qua REST.
2. `trip-service` gửi event `TripRequested` vào RabbitMQ.
3. `matching-service` chọn và giữ chỗ một tài xế đang sẵn sàng, sau đó phát kết quả ghép cặp.
4. Tài xế chấp nhận hoặc từ chối qua `trip-service` bằng REST.
5. Khi chuyến đi hoàn thành, `trip-service` điều phối tính giá và thanh toán giả lập.
6. `notification-service` nhận các event vòng đời và gửi thông báo giả lập.

## Cơ chế hệ thống phân tán bắt buộc

- Luồng REST và luồng RabbitMQ bất đồng bộ
- `eventId`/idempotency key và `correlationId` trên message
- Khử trùng lặp ở consumer, retry có giới hạn và dead-letter queue
- Kiểm soát đồng thời để một tài xế không bị gán cho hai chuyến
- Saga/compensating action, ví dụ trả tài xế về trạng thái rảnh khi thanh toán thất bại
- Log có cấu trúc: timestamp, tên service, correlation ID, loại event và kết quả

## Mục tiêu demo

- Hai hành khách cùng lúc gọi cùng một tài xế.
- Dừng một service trong lúc xử lý; chứng minh retry, DLQ hoặc compensation.
- Khởi động lại service và tiếp tục xử lý các message đang chờ.
