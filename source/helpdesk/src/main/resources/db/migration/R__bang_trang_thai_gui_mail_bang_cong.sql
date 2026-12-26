-- Trạng thái gửi mail bảng công của từng nhân viên theo tháng.
--
-- CỐ Ý là migration lặp lại (R__), không đánh số phiên bản (xem R__chi_muc_tang_toc_truy_van.sql):
-- V25-V27 đang nằm chưa commit ở nơi khác. IF NOT EXISTS nên chạy lại vẫn an toàn; đổi cấu trúc
-- bảng sau này phải thêm lệnh ALTER chạy lại được vào chính file này (hoặc một file R__
-- khác): file V__ chạy TRƯỚC mọi file R__, nên trên DB mới lúc đó bảng chưa có.

CREATE TABLE IF NOT EXISTS `timesheet_mail_status` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `period` varchar(7) COLLATE utf8mb4_unicode_ci NOT NULL,
  `user_id` bigint NOT NULL,
  `email` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `status` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL,
  `content_hash` char(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `error` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `requested_by` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `sender_email` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `requested_at` datetime(6) NOT NULL,
  `sent_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_timesheet_mail_status_period_user` (`period`,`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
