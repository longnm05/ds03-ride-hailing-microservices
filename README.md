# DS03 Ride-Hailing Microservices

Bài tập lớn môn Hệ thống phân tán: xây dựng hệ thống gọi xe mô phỏng Grab/Uber.

## Kiến trúc dự kiến

Sáu business service Spring Boot được triển khai độc lập, giao tiếp qua REST API và RabbitMQ. Mỗi service sở hữu database/schema MySQL riêng.

- `identity-service`: đăng ký, đăng nhập, vai trò hành khách/tài xế
- `driver-service`: trạng thái sẵn sàng và vị trí giả lập của tài xế
- `trip-service`: vòng đời chuyến đi và điều phối Saga
- `matching-service`: chọn và giữ chỗ tài xế
- `payment-service`: tính giá và thanh toán giả lập
- `notification-service`: thông báo cho hành khách/tài xế

## Cấu trúc repository

- `src/` - mã nguồn các microservice
- `deploy/` - Docker Compose và cấu hình triển khai
- `tests/` - mã kiểm thử và kịch bản demo/kiểm thử
- `scripts/` - script khởi động, tạo tải và gây lỗi chủ động
- `docs/` - kiến trúc, báo cáo và tài liệu thuyết trình

## Phân công nhóm

| Thành viên | Phụ trách ban đầu |
| --- | --- |
| Thành viên 1 | Identity Service, Driver Service, Docker Compose |
| Thành viên 2 | Trip Service, Matching Service, xử lý đồng thời và Saga |
| Thành viên 3 | Payment Service, Notification Service, giao diện và hỗ trợ kiểm thử |

Sẽ cập nhật tên và mã số sinh viên trước khi nộp. Mỗi thành viên phải có commit thể hiện phần đóng góp của mình.

## Trạng thái

Đã tạo khung dự án. Hạ tầng và phần cài đặt các service đang chờ triển khai.
