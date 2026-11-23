# DS03 Ride-Hailing Microservices

Bài tập lớn môn Hệ thống phân tán: xây dựng hệ thống gọi xe mô phỏng Grab/Uber.

## Kiến trúc hiện tại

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
- `src/web-ui/` - giao diện HTML/CSS/JavaScript phục vụ demo, chạy tại `http://localhost:8080`

## Phân công nhóm

| Thành viên | Phụ trách ban đầu |
| --- | --- |
| Thành viên 1 | Identity Service, Driver Service, Docker Compose |
| Thành viên 2 | Trip Service, Matching Service, xử lý đồng thời và Saga |
| Lương Đức Thái | Payment Service, Notification Service, giao diện và hỗ trợ kiểm thử |

Sẽ cập nhật tên và mã số sinh viên trước khi nộp. Mỗi thành viên phải có commit thể hiện phần đóng góp của mình.

## Chạy và kiểm tra

Xem [hướng dẫn triển khai](deploy/README.md) và [ma trận kiểm thử](tests/README.md). Giao diện demo chạy tại `http://localhost:8080`: đăng ký tài khoản hành khách và tài xế riêng, bật trạng thái tài xế, đặt xe, nhận hoặc từ chối chuyến và hoàn thành chuyến. Giao diện cập nhật trạng thái theo chu kỳ 3 giây.

Các service, RabbitMQ, MySQL, giao diện và kịch bản kiểm thử tích hợp đã có mã nguồn. Tài liệu báo cáo, slide và thông tin phân công chính thức của ba thành viên cần hoàn thiện trước khi nộp.
