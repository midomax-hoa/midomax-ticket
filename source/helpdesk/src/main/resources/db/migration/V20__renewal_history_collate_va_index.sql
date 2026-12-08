-- Hai chỉnh sửa nhỏ cho bảng renewal_history vừa tạo ở V19. Tách ra file riêng vì
-- V19 đã chạy — sửa file đã áp dụng sẽ làm lệch checksum và app không khởi động được.

-- V1 và V12 dùng utf8mb4_unicode_ci; renewal_history để trống nên nhận collation mặc
-- định của server (MySQL 8 là utf8mb4_0900_ai_ci). Lệch collation sẽ gây lỗi
-- "Illegal mix of collations" khi sau này so sánh created_by với app_users.username.
ALTER TABLE `renewal_history` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- Thống kê "năm nay tốn bao nhiêu tiền gia hạn" lọc theo khoảng renewed_at;
-- không có index thì quét toàn bảng.
CREATE INDEX `idx_renewal_history_renewed_at` ON `renewal_history` (`renewed_at`);
