-- Người được giao bấm Nhận việc / Từ chối (kèm lý do). accept_status: PENDING / ACCEPTED / DECLINED.
-- NULL = không cần nhận: việc cũ trước tính năng này, việc tự giao cho mình, việc nhập từ Excel.
ALTER TABLE `work_reports`
    ADD COLUMN `accept_status` VARCHAR(20) NULL,
    ADD COLUMN `decline_reason` VARCHAR(500) NULL,
    ADD COLUMN `assigned_by` VARCHAR(255) NULL;
