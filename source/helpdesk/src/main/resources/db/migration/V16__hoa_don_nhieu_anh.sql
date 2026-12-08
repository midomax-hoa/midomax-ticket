-- Cho phép một khoản chi đính kèm nhiều ảnh hóa đơn:
-- invoice_path lưu nhiều đường dẫn cách nhau dấu phẩy nên nới từ varchar(255) sang TEXT.
ALTER TABLE `tool_expenses`
  MODIFY `invoice_path` text COLLATE utf8mb4_unicode_ci DEFAULT NULL;
