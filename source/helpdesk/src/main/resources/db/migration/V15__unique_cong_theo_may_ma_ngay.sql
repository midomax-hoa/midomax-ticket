-- Bảng công đã chuyển sang mô hình NGƯỜI = (máy, mã) vì các văn phòng dùng trùng
-- dải mã chấm công, nhưng unique key cũ vẫn chỉ là (mã, ngày). Khi một mã còn dòng
-- công cũ gắn máy khác (đổi máy, đồng bộ lại danh sách), tính lại công sẽ chèn dòng
-- mới cho máy hiện tại và vướng key cũ -> lỗi 500. Đổi key thành (mã, ngày, máy).
ALTER TABLE attendance_records DROP INDEX UKacq3e6ox3fskm5e4ebn0lqql9;
ALTER TABLE attendance_records ADD CONSTRAINT uk_att_rec_person_day UNIQUE (employee_code, work_date, device_id);
