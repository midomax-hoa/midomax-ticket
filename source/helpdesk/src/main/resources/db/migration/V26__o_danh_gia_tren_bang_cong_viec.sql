-- Ô đánh giá trên Bảng công việc (nhìn lại sau khi xong: "Tốt", "Cần xem xét"...).
-- review = 1: cột loại đánh giá, luôn mang status COMPLETED; việc kéo vào không đổi trạng thái,
-- nhãn đánh giá của việc = tên ô (work_reports.board_column_id trỏ tới ô này).
ALTER TABLE `work_board_columns`
    ADD COLUMN `review` bit(1) NOT NULL DEFAULT b'0';
