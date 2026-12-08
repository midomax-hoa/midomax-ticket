-- Theo dõi ngày gia hạn của mọi khoản có thời hạn: gói cước mạng, tên miền/hosting,
-- SSL/cloud, license phần mềm, hợp đồng bảo trì.
--
-- Bảng software_license vốn chỉ dùng cho license phần mềm, nay mở rộng thành
-- "khoản phải gia hạn" nói chung — không tạo bảng mới để khỏi có 2 chỗ cùng lưu
-- ngày hết hạn. Dữ liệu cũ mặc định type = 'PHAN_MEM', đúng bản chất của nó.

ALTER TABLE `software_license`
  ADD COLUMN `type`            VARCHAR(30)  NOT NULL DEFAULT 'PHAN_MEM',
  ADD COLUMN `renew_cycle`     VARCHAR(20)  NOT NULL DEFAULT 'YEARLY',
  ADD COLUMN `cost_amount`     BIGINT       NOT NULL DEFAULT 0,
  ADD COLUMN `owner_username`  VARCHAR(150) NULL,
  ADD COLUMN `budget_item_id`  BIGINT       NULL,
  ADD COLUMN `default_fund_id` BIGINT       NULL,
  ADD COLUMN `alert_days`      INT          NOT NULL DEFAULT 30,
  ADD COLUMN `active`          TINYINT(1)   NOT NULL DEFAULT 1,
  ADD COLUMN `last_alert_date` DATE         NULL;

-- Trang danh sách và scheduler đều lọc theo active rồi sắp theo ngày hết hạn.
CREATE INDEX `idx_software_license_expiry` ON `software_license` (`active`, `expiry_date`);

-- Mỗi lần bấm "Đã gia hạn" ghi một dòng — để tra cứu lần trước gia hạn bao nhiêu
-- tiền, ngày nào, ai làm, và nối sang phiếu chi tương ứng bên module tài chính.
CREATE TABLE `renewal_history` (
  `id`              BIGINT AUTO_INCREMENT PRIMARY KEY,
  `license_id`      BIGINT       NOT NULL,
  `renewed_at`      DATE         NOT NULL,
  `old_expiry`      DATE         NULL,
  `new_expiry`      DATE         NULL,
  `amount`          BIGINT       NOT NULL DEFAULT 0,
  `invoice_number`  VARCHAR(100) NULL,
  `tool_expense_id` BIGINT       NULL,
  `created_by`      VARCHAR(150) NULL,
  `created_at`      DATETIME     NULL,
  INDEX `idx_renewal_history_license` (`license_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
