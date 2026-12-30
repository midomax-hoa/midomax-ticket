# Phase 08 — Biên bản cuối sprint

Trạng thái: xong (28/12/2026), đã review và test. Phụ thuộc: 04, 07. Ưu tiên: P2. Theo checklist giao diện trong plan.md.

## Yêu cầu
- Mỗi sprint **đang chạy hoặc đã đóng** có một biên bản bốn ô, ô nào cũng để trống được: **Kết quả review**, **Điều làm tốt**, **Điều cần cải thiện**, **Việc cần làm ở sprint sau**. Mỗi ô tối đa 5000 ký tự.
- PO / Scrum Master ghi và sửa, kể cả khi sprint đã đóng (họp rút kinh nghiệm thường diễn ra sau khi đóng). Thành viên xem. Người ngoài và Admin ngoài dự án không xem được. Dự án đã đóng: chỉ xem. Sprint chưa bắt đầu: chưa có biên bản.
- Hiện trong thẻ sprint: chưa có thì nút "Ghi biên bản" (chỉ người được ghi); có rồi thì khối mở / thu "Biên bản cuối sprint" chỉ gồm các ô có chữ, kèm người ghi (họ tên) và lúc ghi, nút "Sửa biên bản".
- Sửa số liệu, tên, ngày của sprint đã đóng vẫn bị chặn như cũ.
- Hai người cùng sửa: người lưu sau trên bản cũ bị từ chối kèm câu báo rõ, chữ vừa gõ còn trong hộp thoại (giống `version` của lịch họp).

## Kiến trúc
- Migration MỚI `V30__bien_ban_sprint.sql`: thêm vào `work_sprints` các cột `review_note`, `retro_good`, `retro_improve`, `retro_actions` (text), `notes_by` varchar(255), `notes_at` datetime(6), `notes_version` int NOT NULL DEFAULT 0. KHÔNG sửa V28 / V29.
- `WorkSprintService.saveNotes(...)` (khoá dự án như các hàm khác; tách sang lớp riêng nếu file quá dài), POST `/work-reports/projects/{id}/sprints/{sprintId}/notes`, hộp thoại trong `work-project-sprint-modals.html`.
- Lưu biên bản không được ghi đè trạng thái / số liệu sprint mà người khác vừa đổi, và ngược lại.

## Tiêu chí xong
- Test: quyền từng vai trò, sprint chưa bắt đầu bị từ chối, sprint đã đóng vẫn ghi được và số liệu chốt không đổi, bản cũ bị từ chối, chữ có `<script>` hiện nguyên văn, dự án đóng.
- Test liên quan pass. Không commit.
