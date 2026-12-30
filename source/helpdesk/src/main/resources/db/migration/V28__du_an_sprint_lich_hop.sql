-- Dự án (điều lệ + thành viên), sprint và lịch họp cho Theo dõi công việc.
-- Dự án nối với công việc bằng TÊN (work_reports.project_name). Collation unicode_ci bỏ qua dấu tiếng Việt
-- ("Bán hàng" = "Ban hang") nên KHÔNG so tên bằng SQL: name_key là tên đã chuẩn hoá ở WorkProject.keyOf
-- (bỏ khoảng trắng hai đầu, chữ thường, giữ dấu), kiểu _bin để DB và Java so giống hệt nhau.
CREATE TABLE `work_projects` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `name_key` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `goal` text COLLATE utf8mb4_unicode_ci,
  `scope` text COLLATE utf8mb4_unicode_ci,
  `success_criteria` text COLLATE utf8mb4_unicode_ci,
  `risks` text COLLATE utf8mb4_unicode_ci,
  `charter_url` varchar(1000) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `start_date` date DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `closed` bit(1) NOT NULL DEFAULT b'0',
  `created_by` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_work_projects_name_key` (`name_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- handle = phần trước @ của email, viết thường; _bin để "tín" không khớp lẫn "tin". role: PO / SCRUM_MASTER / MEMBER
CREATE TABLE `work_project_members` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `project_id` bigint NOT NULL,
  `handle` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `role` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_work_project_members` (`project_id`, `handle`),
  KEY `idx_work_project_members_handle` (`handle`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- status: PLANNED / ACTIVE / CLOSED. closed_done / closed_total: số liệu chụp lại lúc đóng sprint.
CREATE TABLE `work_sprints` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `project_id` bigint NOT NULL,
  `name` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `goal` varchar(1000) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `start_date` date DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `created_by` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `started_at` datetime(6) DEFAULT NULL,
  `closed_at` datetime(6) DEFAULT NULL,
  `closed_done` int DEFAULT NULL,
  `closed_total` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_work_sprints_project` (`project_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Sprint gắn ở việc cha, việc con ăn theo. NULL = chưa xếp sprint.
ALTER TABLE `work_reports`
  ADD COLUMN `sprint_id` bigint DEFAULT NULL,
  ADD KEY `idx_work_reports_sprint` (`sprint_id`);

-- type: DAILY / PLANNING / REVIEW / RETRO / OTHER. repeat_rule: NONE / WEEKDAYS / WEEKLY.
-- version = SEQUENCE của file .ics, tăng mỗi lần đổi lịch để Outlook cập nhật đúng cuộc họp cũ.
CREATE TABLE `work_meetings` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `project_id` bigint NOT NULL,
  `sprint_id` bigint DEFAULT NULL,
  `type` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `title` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL,
  `start_at` datetime(6) NOT NULL,
  `duration_minutes` int NOT NULL,
  `repeat_rule` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NONE',
  `repeat_until` date DEFAULT NULL,
  `location` varchar(1000) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `agenda` text COLLATE utf8mb4_unicode_ci,
  `remind_minutes` int DEFAULT NULL,
  `version` int NOT NULL DEFAULT 0,
  `cancelled` bit(1) NOT NULL DEFAULT b'0',
  `created_by` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_work_meetings_project` (`project_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Mỗi buổi họp chỉ nhắc một lần: khoá duy nhất theo cuộc họp + giờ của buổi đó
CREATE TABLE `work_meeting_reminders` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `meeting_id` bigint NOT NULL,
  `occurrence_at` datetime(6) NOT NULL,
  `sent_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_work_meeting_reminders` (`meeting_id`, `occurrence_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
