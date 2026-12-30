-- Biên bản cuối sprint (review + họp rút kinh nghiệm): bốn ô chữ, ô nào cũng để trống được.
-- notes_at NULL = sprint chưa có biên bản. notes_version tăng mỗi lần lưu, để từ chối người lưu trên bản cũ.
ALTER TABLE `work_sprints`
  ADD COLUMN `review_note` text COLLATE utf8mb4_unicode_ci,
  ADD COLUMN `retro_good` text COLLATE utf8mb4_unicode_ci,
  ADD COLUMN `retro_improve` text COLLATE utf8mb4_unicode_ci,
  ADD COLUMN `retro_actions` text COLLATE utf8mb4_unicode_ci,
  ADD COLUMN `notes_by` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  ADD COLUMN `notes_at` datetime(6) DEFAULT NULL,
  ADD COLUMN `notes_version` int NOT NULL DEFAULT 0;
