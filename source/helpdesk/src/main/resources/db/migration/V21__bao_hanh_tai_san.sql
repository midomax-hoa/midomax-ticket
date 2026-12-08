-- Ngày hết bảo hành của tài sản. NULL = không theo dõi bảo hành.
--
-- Cố tình KHÔNG đưa bảo hành vào bảng gia hạn (software_license): 200 laptop sẽ thành
-- 200 dòng trong danh sách gia hạn, mà hết bảo hành thì không ai đi "gia hạn" cả.
-- Ranh giới: có trả tiền định kỳ = khoản gia hạn; không = thuộc tính của tài sản.
-- Hợp đồng bảo trì định kỳ có trả tiền thì vẫn vào /renewals với type = BAO_TRI.
ALTER TABLE `assets` ADD COLUMN `warranty_expiry` DATE NULL;
