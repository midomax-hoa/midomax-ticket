-- Chữ ký điện tử cho đơn nghỉ phép / bổ sung công:
--   - Người xin ký khi gửi đơn, trưởng phòng ký khi duyệt cấp 1, nhân sự ký khi chốt.
--   - Lưu ảnh chữ ký dạng data URL (PNG base64) để chèn vào phiếu Word đúng ô.
--   - app_users.signature_png: chữ ký gần nhất của mỗi người, lần sau khỏi vẽ lại.
-- MySQL không hỗ trợ ADD COLUMN IF NOT EXISTS nên thêm thẳng (DB mới chưa có cột này).

ALTER TABLE leave_requests
    ADD COLUMN requester_signature MEDIUMTEXT NULL,
    ADD COLUMN head_signature MEDIUMTEXT NULL,
    ADD COLUMN hr_signature MEDIUMTEXT NULL;

ALTER TABLE app_users
    ADD COLUMN signature_png MEDIUMTEXT NULL;
