-- Thiết bị kèm theo (chuột, bàn phím, sạc...) của một tài sản: các dòng "Thêm sản phẩm" để TRỐNG
-- mã kiểm kê trong form tài sản. Không tạo dòng tài sản riêng; lưu dạng JSON trên máy chính và
-- tự điền vào mục "Phụ kiện kèm theo" khi lập biên bản bàn giao.
-- Dạng: [{"type":"Chuột","manufacturer":"Logitech","model":"M90","serial":"","quantity":1}]
ALTER TABLE `assets` ADD COLUMN `accessories_json` TEXT NULL;
