## Project Overview

History Social là một nền tảng mạng xã hội được xây dựng dành cho cộng đồng yêu thích và tìm hiểu lịch sử. Người dùng có thể chia sẻ kiến thức lịch sử thông qua bài viết, cung cấp tài liệu tham khảo, tương tác với nội dung của người khác và theo dõi những người dùng có cùng sở thích.

Mục tiêu của dự án:

- Xây dựng môi trường chia sẻ kiến thức lịch sử.
- Hỗ trợ người dùng tạo và quản lý nội dung.
- Xây dựng các chức năng tương tác giữa người dùng.
- Quản lý nội dung và người dùng thông qua hệ thống quản trị.
- Thiết kế Backend có cấu trúc module rõ ràng, dễ bảo trì và mở rộng.

## Tech Stack

- Spring boot, Next.js (App Router), PostgreSQL, Cloudinary

## Backend Structure

Dự án sử dụng kiến trúc Modular Monolith: toàn bộ Backend được triển khai trong một ứng dụng Spring Boot nhưng được chia thành nhiều module theo từng nhóm nghiệp vụ.

Các module có trách nhiệm riêng biệt, giúp tổ chức source code rõ ràng và thuận tiện cho việc phát triển, bảo trì.

```text
src/main/java/com/example/history_social_backend
├── common
│   ├── constant
│   ├── domain
│   ├── response
│   └── utils
├── core
│   ├── configuration
│   ├── exception
│   └── security
└── modules
    ├── ai
    ├── auth
    ├── bookmark
    ├── comment
    ├── dashboard
    ├── follow
    ├── media
    ├── notification
    ├── onthisday
    ├── post
    ├── reaction
    ├── report
    └── user
```

### Core

- SecurityConfig: Cấu hình Spring Security.
- CustomJwtDecoder: Xử lý giải mã JWT.
- JwtAuthenticationEntryPoint: Xử lý trường hợp chưa được xác thực.
- GlobalExceptionHandler: Xử lý exception tập trung.
- AppException và ErrorCode: Quản lý lỗi nghiệp vụ.
- SecurityUtils: Các tiện ích liên quan đến thông tin xác thực người dùng.

### module

- Controller: Tiếp nhận HTTP request và trả về HTTP response
- Service: Xử lý business logic
- Repository: Truy vấn và thao tác dữ liệu thông qua JPA
- Domain: Đại diện cho các đối tượng và bảng trong database
- DTO: Định nghĩa dữ liệu đầu vào và đầu ra của API
- Mapper: Chuyển đổi giữa Entity và DTO


## Related Repositories
- Frontend: https://github.com/ViLan026/history-social-frontend



