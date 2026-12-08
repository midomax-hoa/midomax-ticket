-- Bảng công việc kiểu Trello: cột tự đặt tên theo quy trình (Cần làm / Đang làm / Chờ duyệt / Hoàn thành...).
-- Mỗi cột gắn 1 trạng thái gốc (PLANNING / PROGRESS / COMPLETED) để kéo thẻ vào cột là đổi đúng trạng thái.
CREATE TABLE `work_board_columns` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `position` int NOT NULL DEFAULT 0,
  `created_by` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3 cột mặc định trùng bảng cũ để người dùng không thấy gì thay đổi cho tới khi tự thêm cột
INSERT INTO `work_board_columns` (`name`, `status`, `position`, `created_by`, `created_at`) VALUES
  ('Chưa bắt đầu', 'PLANNING', 0, 'system', NOW(6)),
  ('Đang thực hiện', 'PROGRESS', 1, 'system', NOW(6)),
  ('Hoàn thành', 'COMPLETED', 2, 'system', NOW(6));

-- Thẻ nằm cột nào + thứ tự trong cột. NULL = về cột đầu tiên có cùng trạng thái (việc cũ / đổi trạng thái ở nơi khác).
ALTER TABLE `work_reports`
  ADD COLUMN `board_column_id` bigint DEFAULT NULL,
  ADD COLUMN `board_position` int DEFAULT NULL;
