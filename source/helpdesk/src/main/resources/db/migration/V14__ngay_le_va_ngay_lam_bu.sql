-- Lịch nghỉ lễ nhà nước: nhập tay từng đợt theo thông báo của Chính phủ mỗi năm.
-- Một đợt là MỘT KHOẢNG ngày (Tết nghỉ 5-7 ngày liên tiếp), loại HOLIDAY.
-- Ngày hoán đổi đi làm bù (thường rơi vào thứ 7/CN) khai loại MAKEUP: hôm đó
-- tính như ngày làm việc bình thường dù ca nghỉ cuối tuần.
CREATE TABLE attendance_holidays (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    date_from DATE NOT NULL,
    date_to DATE NOT NULL,
    type VARCHAR(16) NOT NULL DEFAULT 'HOLIDAY',
    INDEX idx_holiday_range (date_from, date_to)
);
