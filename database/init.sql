-- ============================================================================
-- FOODHUB - KHỞI TẠO CƠ SỞ DỮ LIỆU POSTGRESQL 16 (DATABASE-PER-SERVICE)
-- ============================================================================
-- File này được mount vào /docker-entrypoint-initdb.d/init.sql của container
-- PostgreSQL 16 và tự động chạy lần đầu khi volume dữ liệu được khởi tạo.
--
-- Nguyên tắc thiết kế:
--   1. Một PostgreSQL Server duy nhất, chia thành 5 database logic độc lập.
--   2. Mỗi Microservice có một tài khoản (Role) riêng và làm OWNER trực tiếp
--      của database thuộc quyền quản lý của nó (đảm bảo toàn quyền trên schema
--      public của PostgreSQL 15/16+ mà không truy cập chéo sang DB khác).
-- ============================================================================

-- 1. Tạo tài khoản (Role) riêng cho từng Microservice
CREATE USER user_svc WITH PASSWORD 'user_svc_pass_dev';
CREATE USER menu_svc WITH PASSWORD 'menu_svc_pass_dev';
CREATE USER cart_svc WITH PASSWORD 'cart_svc_pass_dev';
CREATE USER order_svc WITH PASSWORD 'order_svc_pass_dev';
CREATE USER ai_svc WITH PASSWORD 'ai_svc_pass_dev';

-- 2. Tạo 5 database logic độc lập với bộ mã UTF-8 và gán OWNER tương ứng
CREATE DATABASE user_db OWNER user_svc ENCODING 'UTF8';
CREATE DATABASE menu_db OWNER menu_svc ENCODING 'UTF8';
CREATE DATABASE cart_db OWNER cart_svc ENCODING 'UTF8';
CREATE DATABASE order_db OWNER order_svc ENCODING 'UTF8';
CREATE DATABASE ai_db OWNER ai_svc ENCODING 'UTF8';

-- 3. Thu hồi quyền kết nối mặc định của PUBLIC để cô lập chặt giữa các service
REVOKE CONNECT ON DATABASE user_db FROM PUBLIC;
REVOKE CONNECT ON DATABASE menu_db FROM PUBLIC;
REVOKE CONNECT ON DATABASE cart_db FROM PUBLIC;
REVOKE CONNECT ON DATABASE order_db FROM PUBLIC;
REVOKE CONNECT ON DATABASE ai_db FROM PUBLIC;

GRANT ALL PRIVILEGES ON DATABASE user_db TO user_svc;
GRANT ALL PRIVILEGES ON DATABASE menu_db TO menu_svc;
GRANT ALL PRIVILEGES ON DATABASE cart_db TO cart_svc;
GRANT ALL PRIVILEGES ON DATABASE order_db TO order_svc;
GRANT ALL PRIVILEGES ON DATABASE ai_db TO ai_svc;
