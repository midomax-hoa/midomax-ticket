# Review module Báo cáo công việc (work-reports) — 07/12/2026

Phạm vi: WorkReport*.java, work-reports.html, fragments/work-report-subtask-rows.html, phần liên quan SecurityConfig/ModuleAccessInterceptor.
Kết luận: chạy được, nhiều điểm tốt, **chưa nên coi là hoàn chỉnh** — 2 Critical bảo mật + 7 High.

## Critical
- **C1 Stored XSS** — work-reports.html ghép dữ liệu người dùng vào `innerHTML`: bình luận (~2142-2148, `c.content`/`c.author`), việc con trong modal chi tiết (~2091-2110), watchers (~2047), menu Tribute (~1165, ~2414). Comment `<img src=x onerror=...>` chạy JS dưới session admin. Fix: `textContent`/hàm `escapeHtml()`; server validate assignee/watchers thuộc app_users.
- **C2 CSRF tắt toàn app** — SecurityConfig.java:34. Mọi POST (xoá, sửa, comment) giả mạo được từ trang ngoài. Fix: `CookieCsrfTokenRepository.withHttpOnlyFalse()` + thêm header `X-XSRF-TOKEN` cho các `fetch()`.

## High
- **H1** Hai luật xem lệch nhau: `getVisibleReports` (ServiceImpl ~561-624) mở rộng (việc cha/anh em/checklist được giao) nhưng `filterByGroupScope` (Controller ~342-386) lọc mất → người được giao việc con dưới việc cha người khác không thấy gì, mở chi tiết bị 403. Test hiện tại chỉ test tầng service nên không bắt được.
- **H2** Lấy danh tính không thống nhất: `filterByGroupScope` dùng `auth.getName().split("@")[0]` (tài khoản M365 trả về TÊN HIỂN THỊ); `quickCreateReport` ~805 ghi đè `createdBy` sai; `addComment` ~737 lưu `getName()` thô. Dùng chung `currentHandle()`.
- **H3** IDOR qua `parentId` ở `/create` và `/api/quick-create`: gắn việc con vào báo cáo người khác/đã chốt, kéo báo cáo 100% về PROGRESS.
- **H4** Quyền sửa quá rộng: watcher/cùng nhóm sửa được mọi trường qua `/update`, `/update-inline` (UI ẩn nút nhưng server vẫn cho).
- **H5** Lọc mặc định 7 ngày theo `startDate` (= lúc tạo) → việc đang làm/quá hạn tạo >7 ngày biến mất khỏi màn hình mặc định (từ commit ccb9e57).
- **H6** Hiệu năng tầng DB: mỗi GET nạp cả bảng work_reports; `appUserRepository.findAll()` (EAGER, 1+2N query) gọi trong MỖI `assertCanAccessReport`; phân trang in-memory; thiếu index `parent_id`, `work_subtasks.work_report_id`, `work_comments.work_report_id`; `show-sql=true`.
- **H7** Mở lại việc đã xong không thực sự mở lại: bỏ tick/chọn PROGRESS chỉ đổi status, tiến độ vẫn 100% → `isDone()` vẫn true, `completedAt` giữ nguyên, việc cha vẫn tính là xong. (Kéo thẻ ra khỏi cột Hoàn thành ở chế độ Bảng cũng dính lỗi này — cần chốt luật: mở lại thì tiến độ về bao nhiêu.)

## Medium
- M1 `/update` chọn COMPLETED khi còn việc con → exception không bắt → trang lỗi 500; UI lại ghi "người tạo được tự chốt" — mâu thuẫn luật.
- M2 `update-inline` gọi 2 hàm service = 2 transaction; recalc việc cha không có `@Version` → mất cập nhật khi nhiều người tick cùng lúc.
- M3 Server không validate: status chuỗi tự do, progress -5/500 vẫn nhận, assignee/watchers không kiểm, title >255 ký tự → 500, assignee mặc định hardcode "tin".
- M4 UI/server lệch quyền: nút xoá hiện cho ADMIN/IT/MANAGER nhưng server chỉ cho người tạo; hàng thiếu ô Actions làm lệch lưới 8 cột; so `currentUser == 'admin'` thay vì role.
- M5 Xoá chỉ xoá 1 cấp con → việc cháu mồ côi.
- M6 Trả `e.getMessage()` ra client; dùng `System.out`/`printStackTrace` thay logger.
- M7 Tribute gắn 2 lần vào ô watchers → popup/tên trùng.
- M8 Sau khi tạo/sửa redirect về `/work-reports` → mất bộ lọc, trang, chế độ xem.
- M9 Thêm/tick/xoá checklist reload trang mà không kiểm tra response → lỗi bị nuốt.

## Low
- L1 4 template backup không dùng: work-reports_clean/_original_utf8/_repaired/_restored.html → xoá được.
- L2 Dead code: JS `quickAddTask`, `triggerGlobalAdd`, `handleQuickCreateKeydown` (gọi hàm không tồn tại)…; service `getReportsByAssignee`, `getReportsByProject`, `getVisibleReportsFiltered`; model attrs thống kê không hiển thị.
- L3 File quá lớn: controller 861, service 648, template 2743 dòng.
- L4 Chế độ "Lịch" cũ chỉ là lưới thẻ, ghi cứng "Tháng 07/2026" → **đã thay bằng FullCalendar**.
- L5 Script CDN không có SRI.
- L6 Hạn chót chỉ có ngày: chỗ thành 00:00, chỗ 23:59.
- L7 Regex watcher `\b` khớp nhầm "tin" vào "tin.nt".
- L8 `/detail/{id}` trả `{}` + 200 khi không có quyền.

## Điểm tốt
Hầu hết endpoint có `assertCanAccessReport`; xoá đã chuyển POST; server render dùng `th:text`; nạp checklist theo batch; lazy-load chống fetch trùng; mốc hoàn thành đóng dấu ở lifecycle; luật "dừng 90% chờ người tạo chốt" hợp lý.

## Thứ tự nên sửa
1. C1 + C2 → 2. H1 + H2 (gom 1 luật xem + 1 cách lấy danh tính, thêm test ROLE_USER) → 3. H3 + H4 → 4. H7, H5 → 5. H6 → 6. dọn L1/L2, tách file.

## Câu hỏi chưa chốt
- H7: kéo/bỏ tick khỏi "Hoàn thành" thì tiến độ quay về mấy %?
- M1: người tạo có được chốt hoàn thành khi việc con chưa xong không?
- H4: watcher chỉ được xem + bình luận, hay được sửa trạng thái?
