# KỊCH BẢN TRÌNH DIỄN HỆ THỐNG (DEMO SCRIPT – 15 BƯỚC)

Tài liệu này hướng dẫn kịch bản trình diễn (Demo) xuyên suốt 15 bước cho hệ thống **FOODHUB** chạy trên Docker Compose, bao quát đầy đủ nghiệp vụ của **Khách vãng lai (Guest)**, **Khách hàng (Customer)**, **Quản trị viên (Admin)**, **Gợi ý thông minh AI (Scikit-learn)**, **Cơ chế Fallback chịu lỗi** và **Lưu trữ bền vững dữ liệu MySQL**.

## Chuẩn bị trước buổi Demo
1. Khởi chạy toàn bộ hệ thống: `docker compose up --build -d`
2. Xác nhận cả 8 container đều `Up (healthy)`: `docker compose ps`
3. Mở trình duyệt tại: **http://localhost:3000** (và chuẩn bị sẵn Postman đã import `docs/postman_collection.json` nếu cần minh họa JSON trực tiếp).

---

## Chi tiết 15 bước Demo

### Bước 1: Kiểm tra kiến trúc đóng gói & cô lập mạng Docker
- **Hành động:** Mở terminal chạy `docker compose ps` và mở trình duyệt truy cập http://localhost:3000 cùng http://localhost:8080/health. Thử truy cập trực tiếp `http://localhost:8081` hoặc `http://localhost:8000`.
- **Kết quả mong đợi:**
  - Tất cả 8 container đều `Up (healthy)`.
  - `http://localhost:3000` hiển thị giao diện trang chủ FOODHUB; `http://localhost:8080/health` trả JSON `status: "UP"`.
  - Truy cập trực tiếp cổng `8081` hay `8000` từ máy host bị từ chối kết nối (chứng minh các service con được cô lập an toàn bên trong `foodhub-network`).
- **API & Microservice xử lý:** `frontend` (Nginx `:80`) và `api-gateway` (`GET /health`).

---

### Bước 2: Khách vãng lai (Guest) khám phá Trang chủ & Gợi ý theo khung giờ
- **Hành động:** Khi chưa đăng nhập, quan sát tại **Trang chủ (`/`)**: Hero Banner, thanh Danh mục, khu vực **✨ GỢI Ý MÓN ĂN**, **🔥 MÓN BÁN CHẠY NHẤT** và danh sách món ăn bên dưới.
- **Kết quả mong đợi:**
  - Khu vực **✨ GỢI Ý MÓN ĂN** hiển thị 4 món ăn phù hợp với khung giờ hiện tại (Sáng / Trưa / Chiều / Tối), kèm điểm phù hợp `%`, lý do gợi ý tiếng Việt và giá bán VNĐ thực tế.
- **API & Microservice xử lý:**
  - `GET /api/recommendations/time-based` → `api-gateway` → `ai-service` (chỉ trả `productId`, `score`, `reason`).
  - `GET /api/products/by-ids`, `GET /api/categories`, `GET /api/products/best-sellers` → `menu-service` (`menu_db`).

---

### Bước 3: Tìm kiếm, lọc món ăn & kiểm tra chặn quyền giỏ hàng với Guest
- **Hành động:** Chọn một danh mục (ví dụ **Cơm**), gõ từ khóa tìm kiếm (ví dụ *"Gà"*), bấm vào xem chi tiết một món ăn (`/products/1`), sau đó bấm nút **Thêm vào giỏ**.
- **Kết quả mong đợi:**
  - Danh sách món ăn lọc chính xác theo danh mục và tên món, có phân trang.
  - Trang chi tiết hiển thị đầy đủ ảnh, mô tả, lượt bán, giá VNĐ và mục **Món ăn kèm gợi ý cho bạn** (4 thẻ nhỏ bên dưới nút Đặt hàng).
  - Khi Guest bấm **Thêm vào giỏ**, hệ thống thông báo yêu cầu đăng nhập và điều hướng tới `/login`.
- **API & Microservice xử lý:**
  - `GET /api/products?keyword=...&categoryId=...`, `GET /api/products/{id}` → `menu-service`.
  - `GET /api/recommendations/similar/{id}` → `ai-service` (TF-IDF Cosine Similarity).

---

### Bước 4: Đăng ký tài khoản Khách hàng mới
- **Hành động:** Tại trang `/register`, nhập họ tên, email mới (ví dụ `minh.khach@foodhub.local`), số điện thoại Việt Nam hợp lệ (`0912345678`), địa chỉ nhận hàng và mật khẩu, bấm **Đăng ký**.
- **Kết quả mong đợi:**
  - Tạo tài khoản vai trò `CUSTOMER` thành công (mật khẩu được băm bằng BCrypt trong `user_db`, tuyệt đối không trả về mật khẩu trong JSON).
  - Thông báo đăng ký thành công và chuyển sang màn hình đăng nhập.
- **API & Microservice xử lý:** `POST /api/auth/register` → `api-gateway` → `user-service` (`user_db`).

---

### Bước 5: Đăng nhập Customer & Kiểm tra Cold-Start cho tài khoản mới
- **Hành động:** Đăng nhập bằng tài khoản vừa đăng ký tại `/login`. Quan sát lại mục **✨ GỢI Ý MÓN ĂN** ở Trang chủ (`/`).
- **Kết quả mong đợi:**
  - Nhận JWT Token, Header hiển thị menu tài khoản khách hàng.
  - Vì tài khoản mới chưa có lịch sử trong `ai_db`, AI Service tự động kích hoạt chế độ **Cold-Start (`COLD_START_TIME_BASED`)**, đề xuất các món bán chạy phù hợp với khung giờ hiện tại.
- **API & Microservice xử lý:**
  - `POST /api/auth/login` → `user-service` (cấp JWT).
  - `GET /api/recommendations/me` → `api-gateway` (xác thực JWT, gắn `X-User-Id`) → `ai-service` → `menu-service`.

---

### Bước 6: Xem chi tiết món, thu thập tương tác tự động & gợi ý món tương tự
- **Hành động:** Bấm vào 2 món thuộc nhóm **Cơm** (ví dụ *Cơm gà xối mỡ* và *Cơm tấm sườn bì chả*) để xem trang chi tiết `/products/:id`. Quan sát khu vực **Món ăn kèm gợi ý cho bạn**.
- **Kết quả mong đợi:**
  - Hệ thống ngầm ghi nhận các sự kiện `CLICK_PRODUCT` và `VIEW_PRODUCT` vào `ai_db` gắn với đúng `X-User-Id` từ Gateway.
  - Khu vực **Món ăn kèm gợi ý cho bạn** hiển thị 4 món tương đồng về nội dung/danh mục do Scikit-learn `TfidfVectorizer` + `cosine_similarity` tính toán.
- **API & Microservice xử lý:**
  - `POST /api/recommendations/interactions` → `api-gateway` → `ai-service` (`ai_db`).
  - `GET /api/recommendations/similar/{id}` → `ai-service`.

---

### Bước 7: Quản lý Giỏ hàng thời gian thực
- **Hành động:** Bấm **Thêm vào giỏ** cho 2 món ăn, sau đó mở trang **Giỏ hàng (`/cart`)**. Thử tăng số lượng (`+`), giảm số lượng (`-`) và kiểm tra tổng tạm tính.
- **Kết quả mong đợi:**
  - Badge số lượng trên thanh Header cập nhật ngay lập tức; sự kiện `ADD_TO_CART` được lưu vào `ai_db`.
  - Cart Service đối chiếu trạng thái `AVAILABLE` và giá bán mới nhất từ Menu Service trước khi lưu vào `cart_db`.
- **API & Microservice xử lý:**
  - `POST /api/cart/items`, `PATCH /api/cart/items/{productId}/increase`, `GET /api/cart` → `cart-service` (`cart_db`) ↔ `menu-service` (`/internal/products/{id}/check`).

---

### Bước 8: Áp dụng mã khuyến mãi & Đặt hàng COD (Chống trùng đơn)
- **Hành động:** Nhập mã giảm giá **`FOODHUB10`**, bấm **Áp dụng**, sau đó sang trang **Thanh toán (`/checkout`)**, kiểm tra thông tin người nhận và bấm **Xác nhận đặt hàng (COD)**.
- **Kết quả mong đợi:**
  - Hệ thống tính giảm giá 10% tại Backend, đối chiếu lại giá thực tế của từng món với Menu Service, tạo đơn hàng mã `FH-YYYYMMDD-XXXXXX` ở trạng thái `PENDING`.
  - Header `Idempotency-Key` ngăn chặn tạo 2 đơn trùng nếu người dùng bấm đúp chuột.
  - Giỏ hàng tự động được làm trống, lượt bán (`soldCount`) của món ăn tăng lên và sự kiện `PURCHASE` được đồng bộ sang `ai-service`.
- **API & Microservice xử lý:**
  - `POST /api/orders/validate-voucher`, `POST /api/orders` → `order-service` (`order_db`) → gọi nội bộ `cart-service` (xóa giỏ), `menu-service` (tăng lượt bán) và `ai-service` (`POST /internal/ai/interactions/batch`).

---

### Bước 9: Kiểm chứng AI chuyển sang gợi ý Cá nhân hóa Hybrid
- **Hành động:** Quay trở lại **Trang chủ (`/`)** ngay sau khi đã xem món, thêm giỏ và đặt mua đơn hàng ở Bước 6–8.
- **Kết quả mong đợi:**
  - Nhãn góc phải của khu vực gợi ý chuyển thành **`AI Cá nhân hóa theo khẩu vị của bạn`** (`strategy: "HYBRID_PERSONALIZED"`).
  - Các món từng mua và các món cùng nhóm khẩu vị được xếp hạng cao kèm lý do minh bạch (*"Món quen bạn từng đặt và yêu thích"*, *"Tương đồng khẩu vị nhóm Cơm"*).
- **API & Microservice xử lý:** `GET /api/recommendations/me` → `ai-service` (kết hợp `0.45 * Content + 0.35 * Behavior + 0.20 * Time`).

---

### Bước 10: Khách hàng theo dõi đơn hàng & quản lý Hồ sơ cá nhân
- **Hành động:** Bấm vào biểu tượng tài khoản trên Header → chọn **Theo dõi đơn hàng** (`/profile?tab=tracking`), sau đó chuyển sang tab **Lịch sử đặt hàng** và **Thông tin cá nhân** (cập nhật địa chỉ / ảnh đại diện).
- **Kết quả mong đợi:**
  - Hiển thị tiến trình trạng thái đơn hàng vừa đặt (`PENDING - Chờ xác nhận`), danh sách món và tổng thanh toán sau giảm giá.
  - Cập nhật hồ sơ thành công (hệ thống bảo vệ không cho tự ý đổi số điện thoại đã đăng ký).
- **API & Microservice xử lý:** `GET /api/orders/my`, `GET /api/orders/{id}` (`order-service`); `GET /api/users/me`, `PUT /api/users/me` (`user-service`).

---

### Bước 11: Kiểm tra phân quyền Route/API & Đăng nhập Quản trị viên (Admin)
- **Hành động:** Khi đang là `CUSTOMER`, thử gõ đường dẫn `http://localhost:3000/admin` (hoặc gọi `GET /api/admin/users` trên Postman bằng `jwtToken`). Sau đó đăng xuất và đăng nhập bằng tài khoản Admin: **`hoangminhkhoi@gmail.com` / `123456`**.
- **Kết quả mong đợi:**
  - Tài khoản `CUSTOMER` bị chặn hoàn toàn khỏi `/admin` ở cả Route Frontend lẫn API Gateway (`403 Forbidden`).
  - Đăng nhập `ADMIN` thành công, truy cập giao diện Quản trị với Sidebar xanh đậm chuẩn thiết kế và **Dashboard (`/admin`)** hiển thị tổng khách hàng, tổng món ăn, tổng đơn hàng, doanh thu thực tế và danh sách đơn mới nhất.
- **API & Microservice xử lý:**
  - `GET /api/admin/stats/users` (`user-service`), `GET /api/admin/stats/menu` (`menu-service`), `GET /api/admin/stats/orders` & `GET /api/admin/orders` (`order-service`).

---

### Bước 12: Quản trị Danh mục, Món ăn & Kiểm chứng Cold-Start món mới
- **Hành động:**
  1. Vào **Quản lý danh mục (`/admin/categories`)**, thử xóa một danh mục đang có món ăn → quan sát thông báo chặn xóa `409 Conflict`.
  2. Vào **Quản lý món ăn (`/admin/products`)**, bấm **Thêm món mới** (ví dụ *"Cơm Sườn Nướng Mật Ong"*, nhóm *Cơm*, giá `55.000đ`, trạng thái *Đang bán*).
- **Kết quả mong đợi:**
  - Hệ thống chặn xóa danh mục đang chứa sản phẩm bằng thông báo tiếng Việt rõ ràng.
  - Món ăn mới xuất hiện ngay ngoài cửa hàng và có thể được AI gợi ý ở mục món tương tự nhờ Content-Based Filtering dù `soldCount = 0`.
- **API & Microservice xử lý:** `DELETE /api/admin/categories/{id}`, `POST /api/admin/products` → `menu-service` (`menu_db`).

---

### Bước 13: Quản trị Người dùng & Xử lý quy trình trạng thái Đơn hàng
- **Hành động:**
  1. Vào **Quản lý người dùng (`/admin/users`)**, tìm kiếm khách hàng theo mã, thử xóa khách hàng đang có đơn `PENDING` (bị chặn an toàn).
  2. Vào **Quản lý đơn hàng (`/admin/orders`)**, mở đơn hàng vừa đặt ở Bước 8 và lần lượt chuyển trạng thái hợp lệ: `PENDING` → `CONFIRMED` → `PREPARING` → `SHIPPING` → `COMPLETED`.
- **Kết quả mong đợi:**
  - Chặn xóa người dùng còn đơn chưa hoàn tất (gọi nội bộ sang `order-service` để kiểm tra).
  - Đơn hàng chuyển sang `COMPLETED`; quay lại **Dashboard (`/admin`)** và **Doanh số (`/admin/revenue`)** thấy tổng doanh thu hoàn thành tăng lên tương ứng với giá trị đơn hàng thật.
- **API & Microservice xử lý:**
  - `DELETE /api/admin/users/{id}` (`user-service` → `order-service`).
  - `PATCH /api/admin/orders/{id}/status` (`order-service`).

---

### Bước 14: Tắt AI Service để trình diễn cơ chế Fallback & Đặt hàng không gián đoạn
- **Hành động:**
  1. Chạy lệnh tắt dịch vụ AI trên terminal: `docker compose stop ai-service`.
  2. Đăng nhập lại tài khoản Khách hàng, tải lại **Trang chủ (`/`)**, mở **Chi tiết món (`/products/1`)**, thêm món vào giỏ và thực hiện **Đặt hàng COD** mới.
  3. Sau khi kiểm chứng xong, bật lại dịch vụ AI: `docker compose start ai-service`.
- **Kết quả mong đợi:**
  - API Gateway ngắt lỗi nhanh trong `< 2 giây` (không treo trang).
  - Frontend tự động chuyển sang chế độ **Fallback**, lấy danh sách món bán chạy / cùng danh mục từ `menu-service` (hiển thị nhãn *"Món bán chạy đề xuất cho bạn"* / *"Đề xuất phổ biến"*).
  - Khách hàng vẫn tìm món, thêm giỏ và **đặt hàng COD thành công 100%** khi `ai-service` đang tắt. Khi bật lại `ai-service`, tính năng gợi ý cá nhân hóa tự động hoạt động trở lại.
- **API & Microservice xử lý:** `api-gateway` (timeout `< 2s`) → Frontend Fallback sang `GET /api/products/best-sellers` (`menu-service`); `POST /api/orders` (`order-service` bắt lỗi `AiClient` an toàn).

---

### Bước 15: Khởi động lại Container & Xác nhận tính bền vững dữ liệu (Persistence)
- **Hành động:** Chạy lệnh khởi động lại toàn bộ container (bao gồm cả MySQL):
  ```powershell
  docker compose restart
  ```
  Đợi các container `Up (healthy)`, tải lại trang Lịch sử đơn hàng của khách và Dashboard Admin.
- **Kết quả mong đợi:**
  - Toàn bộ tài khoản đã đăng ký, món ăn mới thêm, lịch sử tương tác AI và các đơn hàng đã đặt vẫn còn nguyên vẹn 100% nhờ Docker Named Volumes (`foodhub-mysql-data`, `foodhub-menu-uploads`, `foodhub-user-uploads`).
- **API & Microservice xử lý:** MySQL 8.0 (`foodhub-mysql-data`) + toàn bộ hệ sinh thái Microservices FOODHUB.
