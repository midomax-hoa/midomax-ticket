-- Ghi chép daily của từng người trong dự án: mỗi người mỗi dự án mỗi ngày một dòng.
-- handle = phần trước @ của email, viết thường; _bin để "tín" không khớp lẫn "tin" (như work_project_members).
CREATE TABLE `work_daily_notes` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `project_id` bigint NOT NULL,
  `handle` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `note_date` date NOT NULL,
  `done` text COLLATE utf8mb4_unicode_ci,
  `plan` text COLLATE utf8mb4_unicode_ci,
  `blocker` text COLLATE utf8mb4_unicode_ci,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_work_daily_notes` (`project_id`, `handle`, `note_date`),
  KEY `idx_work_daily_notes_day` (`project_id`, `note_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
