# Kiến trúc DS03 hiện tại

## Các thành phần

Hệ thống chạy sáu business service Spring Boot, RabbitMQ, MySQL và Nginx bằng Docker Compose. Giao diện trình duyệt gọi backend qua Nginx và không được tính là business microservice.

Mỗi business service có tên định danh ổn định và sở hữu database/schema MySQL riêng. Không service nào được đọc hoặc ghi trực tiếp dữ liệu của service khác.

## Luồng nghiệp vụ chính

1. Hành khách gửi yêu cầu chuyến đi đến `trip-service` qua REST.
2. `trip-service` gửi event `TripRequested` vào RabbitMQ.
3. `matching-service` chọn tài xế sẵn sàng gần điểm đón nhất, giữ chỗ qua `driver-service`, rồi gán vào chuyến. Nếu không còn tài xế, chuyến bị hủy với lý do `NO_DRIVER`.
4. Tài xế chấp nhận hoặc từ chối qua `trip-service` bằng REST.
5. Khi chuyến đi hoàn thành, `trip-service` điều phối thanh toán giả lập qua REST tới `payment-service`.
   - Thanh toán thành công: chuyến chuyển sang `COMPLETED`, tài xế được trả về `AVAILABLE` và event `trip.completed` được phát.
   - Thanh toán thất bại hoặc `payment-service` không phản hồi: chuyến chuyển sang `CANCELLED`, `trip-service` gọi `driver-service` để trả tài xế về `AVAILABLE`, rồi phát event `trip.cancelled`. Đây là hành động bù trừ của Saga.
6. `notification-service` nhận các event vòng đời và gửi thông báo giả lập.

## Cơ chế hệ thống phân tán bắt buộc

- Luồng REST và luồng RabbitMQ bất đồng bộ
- `eventId`/idempotency key và `correlationId` trên message
- Khử trùng lặp ở consumer; `matching-service` và `notification-service` retry tối đa 3 lần rồi chuyển message lỗi vào Dead-Letter Queue (DLQ)
- Kiểm soát đồng thời để một tài xế không bị gán cho hai chuyến
- Saga/compensating action khi thanh toán thất bại đã được thực hiện giữa `trip-service`, `payment-service` và `driver-service`
- Các bước xử lý event ghi loại event, event ID, correlation ID và kết quả vào log container; Spring Boot thêm timestamp/tên service. Các lời gọi REST giữa service có timeout kết nối/đọc.

## Mục tiêu demo

- Hai hành khách cùng lúc gọi cùng một tài xế.
- Dừng một service trong lúc xử lý; chứng minh retry, DLQ hoặc compensation.
- Khởi động lại service và tiếp tục xử lý các message đang chờ.

## Giới hạn hiện tại

- Vị trí tài xế và thanh toán là mô phỏng. Giao diện có bản đồ OpenStreetMap (Leaflet) để chọn điểm đón/đến và vị trí tài xế, nhưng không có định vị GPS, tìm đường thật hay cổng thanh toán thật. Khoảng cách và giá cước vẫn tính theo đường chim bay (Haversine). Bản đồ cần Internet để tải Leaflet và tile; khi offline vẫn nhập được tọa độ thủ công.
- Event của `trip-service` được phát sau khi lưu yêu cầu chuyến; các bước chuyển trạng thái khác chưa dùng transactional outbox. Vì vậy chưa bảo đảm tuyệt đối việc ghi DB và phát RabbitMQ là một thao tác nguyên tử khi tiến trình chết đúng thời điểm đó.
- Bù trừ trả tài xế về `AVAILABLE` được thử qua REST có timeout và ghi log khi thất bại; chưa có bộ đối soát tự động cho lần trả tài xế thất bại.
- Phép đo hiệu năng hiện là tải nhỏ trên health endpoint, dùng để chứng minh cách đo; cần bổ sung số liệu và nhận xét trong báo cáo.
