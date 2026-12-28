-- Ai bấm báo hoàn thành ticket (email đăng nhập). Người này — cũng như người đang đứng tên xử lý —
-- không được tự xác nhận hoàn thành, kể cả khi chính họ là người gửi ticket.
-- Ticket cũ để NULL: chỉ xét người đang đứng tên xử lý.
ALTER TABLE `tickets`
    ADD COLUMN `resolved_by` varchar(255) DEFAULT NULL;
