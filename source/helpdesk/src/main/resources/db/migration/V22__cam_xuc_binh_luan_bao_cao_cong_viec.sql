-- Thả cảm xúc (Thích / Tim) cho bình luận ở modal chi tiết Báo cáo công việc.
-- Mỗi người chỉ có tối đa 1 lượt cho mỗi loại trên 1 bình luận; xoá bình luận thì xoá luôn cảm xúc.
CREATE TABLE `work_comment_reactions` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `comment_id` bigint NOT NULL,
  `username` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `reaction` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_work_comment_reaction` (`comment_id`, `username`, `reaction`),
  CONSTRAINT `fk_work_comment_reaction_comment` FOREIGN KEY (`comment_id`) REFERENCES `work_comments` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
