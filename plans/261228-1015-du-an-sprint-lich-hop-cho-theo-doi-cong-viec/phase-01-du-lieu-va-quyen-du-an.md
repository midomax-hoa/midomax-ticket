# Phase 01 — Dữ liệu và luật quyền theo dự án

Trạng thái: xong (28/12/2026), đã review và test. Không làm giao diện ở phase này.

## Dữ liệu — một migration `V28__du_an_sprint_lich_hop.sql` cho cả 3 phần

Kiểu bảng như V23 (InnoDB, utf8mb4_unicode_ci). Entity phải khớp vì Hibernate validate.

- `work_projects`: id, name varchar(255) unique, goal TEXT, scope TEXT, success_criteria TEXT, risks TEXT, charter_url varchar(1000), start_date date, end_date date, closed bit default 0, created_by, created_at, updated_at.
- `work_project_members`: id, project_id, handle varchar(255), role varchar(20); unique(project_id, handle), index(handle).
- `work_sprints`: id, project_id, name varchar(120), goal varchar(1000), start_date date, end_date date, status varchar(20) (PLANNED/ACTIVE/CLOSED), created_by, created_at, started_at, closed_at, closed_done int null, closed_total int null (chụp số liệu lúc đóng); index(project_id).
- `work_reports.sprint_id` bigint null + index.
- `work_meetings`: id, project_id, sprint_id null, type varchar(20) (DAILY/PLANNING/REVIEW/RETRO/OTHER), title varchar(200), start_at datetime(6), duration_minutes int, repeat_rule varchar(20) (NONE/WEEKDAYS/WEEKLY), repeat_until date null, location varchar(1000), agenda TEXT, remind_minutes int null, version int default 0 (SEQUENCE của ics), cancelled bit default 0, created_by, created_at; index(project_id).
- `work_meeting_reminders`: id, meeting_id, occurrence_at datetime(6), sent_at; unique(meeting_id, occurrence_at).

`project_name` trong `work_reports` xem collation thật trước khi nối bằng SQL.

## Quyền

- `WorkProject`, `WorkProjectMember`, `WorkProjectRole` (enum, nhãn tiếng Việt: "Product Owner", "Scrum Master", "Thành viên"), repository tương ứng, entity `WorkSprint` + repository, field `WorkReport.sprintId`.
- `WorkProjectAccess` (service): từ handle → `Scope(Set<String> viewNames, Set<String> manageNames)` tên dự án chữ thường, trim. Dự án đã đóng vẫn xem được, không sửa cấu hình.
- `WorkReportVisibility`: thêm bản quá tải nhận Scope. Luật: việc có tên dự án nằm trong `viewNames` → thấy; trong `manageNames` → sửa được. Giữ nguyên bản cũ cho người không ở dự án nào. Việc con lấy dự án theo việc cha gốc (project_name của con có thể lệch).
- Thay mọi chỗ gọi: `WorkReportController` (visibleOnly, allVisible, editableIds), `DashboardController`, và rà các controller khác dùng quyền xem việc (bình luận, cảm xúc, việc con, export, gợi ý, board/move).
- PO / Scrum Master được giao lại việc cha (hai chỗ `isCreator && isAdmin` trong `/update` và `/update-inline`); gom luật vào một hàm.
- `ModuleAccessService.reportsAllowed`: là thành viên một dự án thì vào được phân hệ.
- `WorkProjectService`: tạo, sửa điều lệ, đổi tên (cập nhật `work_reports.project_name` cùng transaction), đóng / mở lại, thêm / đổi vai trò / gỡ thành viên. Luôn còn ít nhất 1 PO. Người lập là PO. Chống tự nâng quyền đúng như plan.md. Lỗi nghiệp vụ: `IllegalStateException` tiếng Việt.
- Đổi tên dự án của MỘT việc (`/update` có projectName, tạo việc, tạo nhanh, nhập Excel) sang dự án đã lập: cho phép với mọi người (việc của mình đưa vào dự án là tự nguyện), không làm lộ gì thêm cho người đưa.

## Hiệu năng

Trang này đã được tối ưu: mỗi request nạp danh sách dự án của người dùng tối đa một lần, không query theo từng việc.

## Test

Luật xem / sửa (PO, SM, thành viên, người ngoài, Admin, việc con lệch tên dự án), chống tự nâng quyền, đổi tên, PO cuối cùng, vào phân hệ, API `/detail` + `/update-inline` + `/comments` với từng vai trò.

## Xong khi

Test mới + `WorkReport*,WorkBoard*,Dashboard*` xanh; Flyway chạy từ DB trống.
