-- Chỉ mục cho các truy vấn chạy thường xuyên (chuông thông báo, danh sách ticket, việc con,
-- bình luận, cây công việc).
--
-- CỐ Ý là migration lặp lại (R__), không đánh số phiên bản: V25-V27 đang nằm chưa commit ở nơi
-- khác, nếu deploy một phiên bản cao hơn trước thì Flyway sẽ từ chối V25-V27 khi chúng tới sau.
--
-- Chạy lại nhiều lần vẫn an toàn (Flyway chạy lại mỗi khi nội dung file đổi): chỉ tạo khi bảng
-- chưa có chỉ mục cùng tên, hoặc chỉ mục khác đã bắt đầu bằng đúng các cột đó.
-- Độ dài khoá: utf8mb4 varchar(255) = 1020 byte, khoá lớn nhất (assignee, status) = 2040 byte,
-- dưới giới hạn 3072 của InnoDB.

SET @s = (SELECT IF(
  (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'notifications'
    GROUP BY index_name
    HAVING index_name = 'idx_notifications_recipient_read_created'
        OR LOCATE('recipient,read_status,created_at,', CONCAT(GROUP_CONCAT(column_name ORDER BY seq_in_index), ',')) = 1
  ) AS da_co) > 0,
  'SELECT 1',
  'CREATE INDEX `idx_notifications_recipient_read_created` ON `notifications` (recipient, read_status, created_at)'
));
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @s = (SELECT IF(
  (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'tickets'
    GROUP BY index_name
    HAVING index_name = 'idx_tickets_reporter_name'
        OR LOCATE('reporter_name,', CONCAT(GROUP_CONCAT(column_name ORDER BY seq_in_index), ',')) = 1
  ) AS da_co) > 0,
  'SELECT 1',
  'CREATE INDEX `idx_tickets_reporter_name` ON `tickets` (reporter_name)'
));
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @s = (SELECT IF(
  (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'tickets'
    GROUP BY index_name
    HAVING index_name = 'idx_tickets_assignee_status'
        OR LOCATE('assignee,status,', CONCAT(GROUP_CONCAT(column_name ORDER BY seq_in_index), ',')) = 1
  ) AS da_co) > 0,
  'SELECT 1',
  'CREATE INDEX `idx_tickets_assignee_status` ON `tickets` (assignee, status)'
));
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @s = (SELECT IF(
  (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'tickets'
    GROUP BY index_name
    HAVING index_name = 'idx_tickets_status'
        OR LOCATE('status,', CONCAT(GROUP_CONCAT(column_name ORDER BY seq_in_index), ',')) = 1
  ) AS da_co) > 0,
  'SELECT 1',
  'CREATE INDEX `idx_tickets_status` ON `tickets` (status)'
));
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @s = (SELECT IF(
  (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'work_subtasks'
    GROUP BY index_name
    HAVING index_name = 'idx_work_subtasks_work_report_id'
        OR LOCATE('work_report_id,', CONCAT(GROUP_CONCAT(column_name ORDER BY seq_in_index), ',')) = 1
  ) AS da_co) > 0,
  'SELECT 1',
  'CREATE INDEX `idx_work_subtasks_work_report_id` ON `work_subtasks` (work_report_id)'
));
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @s = (SELECT IF(
  (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'work_comments'
    GROUP BY index_name
    HAVING index_name = 'idx_work_comments_work_report_id'
        OR LOCATE('work_report_id,', CONCAT(GROUP_CONCAT(column_name ORDER BY seq_in_index), ',')) = 1
  ) AS da_co) > 0,
  'SELECT 1',
  'CREATE INDEX `idx_work_comments_work_report_id` ON `work_comments` (work_report_id)'
));
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @s = (SELECT IF(
  (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'work_reports'
    GROUP BY index_name
    HAVING index_name = 'idx_work_reports_parent_id'
        OR LOCATE('parent_id,', CONCAT(GROUP_CONCAT(column_name ORDER BY seq_in_index), ',')) = 1
  ) AS da_co) > 0,
  'SELECT 1',
  'CREATE INDEX `idx_work_reports_parent_id` ON `work_reports` (parent_id)'
));
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;
