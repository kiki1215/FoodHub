# FOODHUB – Hệ Thống Thương Mại Điện Tử Đặt Đồ Ăn Trực Tuyến (Microservices)

**FOODHUB** là nền tảng thương mại điện tử đặt đồ ăn trực tuyến được thiết kế và triển khai theo kiến trúc **Microservices** chuẩn mực, tối ưu tài nguyên để vận hành trọn vẹn trên máy tính cá nhân bằng **Docker Compose**.

Hệ thống phục vụ 3 nhóm đối tượng:
- **Khách vãng lai (Guest):** Khám phá trang chủ, lọc danh mục, tìm kiếm thực đơn, xem chi tiết món ăn, nhận gợi ý món theo khung giờ và đăng ký tài khoản.
- **Khách hàng (Customer):** Đăng nhập JWT, quản lý giỏ hàng thời gian thực, áp dụng mã giảm giá, đặt hàng COD (chống tạo đơn trùng bằng `Idempotency-Key`), theo dõi tiến trình đơn hàng, cập nhật hồ sơ & ảnh đại diện, nhận gợi ý món ăn cá nhân hóa từ AI.
- **Quản trị viên (Admin):** Xem Dashboard tổng hợp số liệu thật, quản lý khách hàng, quản lý danh mục & món ăn (kèm upload ảnh), xử lý quy trình trạng thái đơn hàng và thống kê doanh thu theo tháng.

---

## 1. Công nghệ sử dụng

| Phân hệ | Công nghệ & Phiên bản | Vai trò |
|---|---|---|
| **Frontend** | React 18.3, Vite 6, Tailwind CSS 3.4, React Router 6, Axios, Nginx 1.27 Alpine | Giao diện SPA tiếng Việt, responsive, phục vụ tĩnh qua Nginx |
| **API Gateway** | Java 21, Spring Boot 3.3.5, Spring Cloud Gateway 2023.0.3 (WebFlux), JJWT 0.12.6 | Cổng vào duy nhất (`:8080`), xử lý CORS, xác thực JWT, chống giả mạo `X-User-Id` / `X-User-Role` |
| **Core Services (x4)** | Java 21, Spring Boot 3.3.5, Spring Data JPA, Spring Security (BCrypt), RestClient | `user-service`, `menu-service`, `cart-service`, `order-service` |
| **AI Service** | Python 3.11, FastAPI 0.115, Scikit-learn 1.5, SQLAlchemy 2.0 | Gợi ý Hybrid (TF-IDF Cosine + Behavior + Time-slot), không dùng TensorFlow |
| **Cơ sở dữ liệu** | MySQL 8.0 (`utf8mb4_unicode_ci`) | 1 MySQL Server chia thành **5 Database logic độc lập** (Database-per-Service) |
| **Đóng gói & Kiểm thử** | Docker, Docker Compose v2+, Postman | Cô lập mạng nội bộ, giới hạn RAM JVM `-Xms128m -Xmx256m`, Healthcheck tự động |

---

## 2. Kiến trúc hệ thống & Bảo mật mạng Docker

```text
Trình duyệt người dùng / Postman
   │
   ├──► http://localhost:3000  ──► [foodhub-frontend (Nginx :80)]
   │
   └──► http://localhost:8080  ──► [foodhub-api-gateway (:8080)]
                                       │  (Xác thực JWT -> gắn X-User-Id, X-User-Role)
      ┌────────────────────────────────┼────────────────────────────────┬──────────────────────┐
      ▼                                ▼                                ▼                      ▼
[user-service :8081]           [menu-service :8082]             [cart-service :8083]   [order-service :8084]
      │                                │ ▲                              │                      │
      ▼                                ▼ └──────────────┬───────────────┴──────────────────────┤
  (user_db)                        (menu_db)            │                                      ▼
                                                        └──────► [ai-service :8000] ◄──────────┘
                                                                        │
                                                                    (ai_db)
```

### Đặc điểm kiến trúc nổi bật
1. **Cô lập cổng mạng (Network Isolation):** Chỉ **Frontend (`3000`)** và **API Gateway (`8080`)** được mở cổng ra máy host. Toàn bộ `mysql`, `user-service`, `menu-service`, `cart-service`, `order-service` và `ai-service` chỉ giao tiếp nội bộ trong mạng `foodhub-network` qua tên service Docker.
2. **Database-per-Service thực thụ:** `database/init.sql` tạo 5 database (`user_db`, `menu_db`, `cart_db`, `order_db`, `ai_db`) với 5 user MySQL riêng biệt (`user_svc`..`ai_svc`), không cho phép truy vấn SQL chéo giữa các dịch vụ.
3. **Tối ưu bộ nhớ máy cá nhân:** Toàn bộ 5 container Spring Boot được giới hạn bộ nhớ qua `JAVA_TOOL_OPTIONS="-Xms128m -Xmx256m"`.
4. **Chịu lỗi & Fallback AI:** Route `/api/recommendations/**` trên Gateway có timeout ngắn (`< 2s`). Khi `ai-service` dừng hoặc quá tải, Frontend tự động hiển thị món bán chạy từ `menu-service`, đảm bảo luồng xem thực đơn và đặt hàng không bao giờ bị gián đoạn.

---

## 3. Hướng dẫn cài đặt và khởi chạy bằng Docker Compose

### Yêu cầu tiên quyết
- Đã cài đặt **Docker Desktop** (Windows/macOS) hoặc Docker Engine + Docker Compose v2 (Linux).
- Khuyến nghị cấp tối thiểu **4 GB RAM** cho Docker Desktop.
- Đảm bảo 2 cổng **`3000`** và **`8080`** trên máy cá nhân đang trống.

### Bước 1: Tạo file cấu hình `.env`
Tại thư mục gốc của dự án (`FoodHub/`), sao chép file `.env.example` sang `.env`:

- **Windows (PowerShell):**
  ```powershell
  Copy-Item .env.example .env
  ```
- **macOS / Linux (Bash):**
  ```bash
  cp .env.example .env
  ```

> **Lưu ý:** Các biến mật khẩu `*_DB_PASSWORD` trong `.env.example` đã được đồng bộ khớp sẵn với `database/init.sql` để chạy ngay ở môi trường local/demo. Bạn có thể tùy chỉnh `JWT_SECRET` (tối thiểu 32 ký tự) trước khi khởi chạy.

### Bước 2: Build và khởi chạy toàn bộ hệ thống
Chạy lệnh sau tại thư mục gốc dự án:

```powershell
docker compose up --build -d
```
*(Nếu muốn theo dõi trực tiếp log khởi động trên màn hình terminal, chạy `docker compose up --build`).*

Lần chạy đầu tiên sẽ mất khoảng 2–4 phút để tải base image, biên dịch Maven (JDK 21), cài đặt Scikit-learn và đóng gói bản build Vite + Nginx.

### Bước 3: Kiểm tra trạng thái các container
```powershell
docker compose ps
```
Khi hoàn tất, toàn bộ **8 container** (`foodhub-mysql`, `foodhub-user-service`, `foodhub-menu-service`, `foodhub-cart-service`, `foodhub-order-service`, `foodhub-ai-service`, `foodhub-api-gateway`, `foodhub-frontend`) đều ở trạng thái **`Up (healthy)`**.

---

## 4. Địa chỉ truy cập & Tài khoản mẫu

### Địa chỉ truy cập
| Thành phần | URL truy cập trên máy cá nhân | Ghi chú |
|---|---|---|
| **Website FOODHUB (Khách hàng)** | http://localhost:3000 | Giao diện đặt món trực tuyến (Nginx) |
| **Phân hệ Quản trị (Admin)** | http://localhost:3000/admin | Yêu cầu đăng nhập bằng tài khoản `ADMIN` |
| **API Gateway** | http://localhost:8080 | Cổng RESTful API duy nhất cho Frontend & Postman |
| **Health Check Gateway / AI** | http://localhost:8080/health & http://localhost:8080/api/recommendations/health | Kiểm tra trạng thái hệ thống |

### Tài khoản Quản trị viên (Admin) khởi tạo sẵn
- **Email:** `hoangminhkhoi@gmail.com`
- **Mật khẩu:** `123456`
- **Vai trò:** `ADMIN`

### Mã khuyến mãi mẫu (Thử nghiệm tại trang Giỏ hàng / Đặt hàng)
- `FOODHUB10`: Giảm 10% (tối đa 30.000đ) cho mọi đơn hàng.
- `GIAM15K`: Giảm 15.000đ cho đơn từ 80.000đ.
- `GIAM30K`: Giảm 30.000đ cho đơn từ 150.000đ.
- `CHAO2026`: Giảm 20.000đ cho đơn từ 100.000đ.

---

## 5. Tài liệu dự án & Kiểm thử bằng Postman

- **Đặc tả yêu cầu:** [SPEC.md](./SPEC.md)
- **Kiến trúc chi tiết:** [docs/ARCHITECTURE.md](./docs/ARCHITECTURE.md)
- **Đặc tả hợp đồng API:** [docs/API_CONTRACT.md](./docs/API_CONTRACT.md)
- **Kịch bản trình diễn 15 bước:** [docs/DEMO_SCRIPT.md](./docs/DEMO_SCRIPT.md)
- **Postman Collection:** [docs/postman_collection.json](./docs/postman_collection.json)
  1. Mở **Postman** → chọn **Import** → chọn file `docs/postman_collection.json`.
  2. Chạy request **`Đăng nhập Customer (Tự động lưu jwtToken)`** hoặc **`Đăng nhập Admin (Tự động lưu adminToken)`** ở thư mục `02` — script kiểm thử tự động lưu JWT vào Collection Variables để gọi ngay toàn bộ các API còn lại.

---

## 6. Các lệnh vận hành thường dùng

```powershell
# Xem log của một dịch vụ cụ thể (ví dụ api-gateway hoặc ai-service)
docker compose logs -f api-gateway
docker compose logs -f ai-service

# Tắt tạm thời AI Service để kiểm thử cơ chế Fallback
docker compose stop ai-service

# Bật lại AI Service
docker compose start ai-service

# Dừng toàn bộ hệ thống (GIỮ NGUYÊN dữ liệu MySQL và ảnh upload trong Volume)
docker compose down

# Xóa toàn bộ container VÀ làm sạch dữ liệu Volume để khởi tạo lại từ đầu
docker compose down -v
```

---

## 7. Xử lý các lỗi thường gặp (Troubleshooting)

1. **Lỗi `Bind for 0.0.0.0:3000 failed: port is already allocated` (hoặc cổng `8080`):**
   - **Nguyên nhân:** Có ứng dụng khác trên máy đang chiếm cổng `3000` hoặc `8080`.
   - **Cách khắc phục:** Đổi giá trị `FRONTEND_DOCKER_PORT` (ví dụ `3001`) trong file `.env` (đồng thời thêm `http://localhost:3001` vào `CORS_ALLOWED_ORIGINS`), sau đó chạy lại `docker compose up -d --build`.

2. **Lỗi `Access denied for user 'user_svc'@'...'` khi sửa mật khẩu trong `.env`:**
   - **Nguyên nhân:** Script `database/init.sql` chỉ chạy tự động ở lần đầu tiên khi volume `foodhub-mysql-data` còn trống. Nếu đã tạo volume trước đó rồi mới sửa mật khẩu DB, MySQL vẫn giữ mật khẩu cũ.
   - **Cách khắc phục:** Giữ nguyên mật khẩu khớp với `database/init.sql` (như trong `.env.example`), hoặc xóa volume cũ để khởi tạo lại bằng lệnh `docker compose down -v` rồi `docker compose up --build -d`.

3. **Container khởi động lại liên tục hoặc build bị dừng giữa chừng (`Exit 137`):**
   - **Nguyên nhân:** Docker Desktop bị giới hạn RAM quá thấp.
   - **Cách khắc phục:** Mở **Docker Desktop → Settings → Resources** (hoặc file `.wslconfig` trên Windows WSL2) nâng giới hạn RAM lên tối thiểu `4 GB`, sau đó chạy lại `docker compose up -d`.

4. **Trang chủ không hiển thị nhãn `%` của AI mà hiện *"Món bán chạy đề xuất cho bạn"*:**
   - **Nguyên nhân:** `ai-service` đang tắt hoặc vừa khởi động chưa nạp xong danh mục.
   - **Cách khắc phục:** Đây là cơ chế **Fallback chủ động** của hệ thống. Kiểm tra `docker compose ps ai-service` và chạy `docker compose start ai-service` nếu dịch vụ đang dừng.
