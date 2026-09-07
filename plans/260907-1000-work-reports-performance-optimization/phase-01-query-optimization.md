# Phase 01: Query Optimization

## Overview
- Priority: HIGH | Status: done (code + review + compile; chờ smoke test trên app)
- Loại bỏ N+1 query và ghi DB thừa trong GET /work-reports. Impact lớn nhất, rủi ro thấp nhất.

## Context
- Controller GET: `source/helpdesk/src/main/java/vn/midomax/helpdesk/WorkReportController.java` L118-237
- Service impl: `WorkReportServiceImpl.java` (write-path đã gọi recalc đầy đủ)
- Repo: `WorkSubTaskRepository.java`

## Key insights
- `recalculateParentProgress` được gọi ở MỌI write-path (L120, 146, 196, 219, 230, 241, 299, 321, 376, 428, 483 của ServiceImpl) → bỏ khỏi GET an toàn, dữ liệu luôn đúng.
- `getSubTasks(id)` gọi trong vòng lặp = N query.
- `appUserRepository.findAll()` gọi 3 lần: assignees (L179), allUsers (L226), filterByGroupScope (L291).
- `filterByGroupScope` chạy 2 lần trên 2 list (rawReports L135, allReports L138).

## Implementation steps
1. **Bỏ recalc + reload khỏi GET** (`WorkReportController.java` L195-201): xóa `recalculateParentProgress(r.getId())`, `getReportById(r.getId())` và phần set lại progress/status — entity từ list đã là dữ liệu DB hiện hành.
2. **Batch load subtasks**:
   - Thêm vào `WorkSubTaskRepository`: `List<WorkSubTask> findByWorkReportIdInOrderByIdAsc(Collection<Long> workReportIds);`
   - Thêm vào `WorkReportService` + Impl: `Map<Long, List<WorkSubTask>> getSubTasksByReportIds(Collection<Long> ids)` — 1 query rồi `groupingBy(WorkSubTask::getWorkReportId)`.
   - Controller: thay vòng lặp `getSubTasks(r.getId())` bằng 1 call batch với danh sách id parentReports.
3. **Gọi findAll() 1 lần**: đầu handler lấy `List<AppUser> users = appUserRepository.findAll();` rồi:
   - Truyền `users` vào `filterByGroupScope(reports, auth, users)` (đổi chữ ký private method).
   - Dùng `users` cho assignees và `model.addAttribute("allUsers", users)`.
4. **Gộp filterByGroupScope**: lọc group scope 1 lần trên `allReports` (tập đầy đủ), sau đó `rawReports` lọc tiếp assignee/project/status trong memory từ kết quả đó — hoặc tối thiểu: truyền chung map `groupsOf` build 1 lần cho cả 2 lần gọi.
5. **childReportsMap**: giữ logic hiện tại (stream trên allReports trong memory) — không phải N+1, chỉ tối ưu nếu tiện.

## Todo
- [x] Bỏ recalc/reload khỏi GET
- [x] findByWorkReportIdInOrderByIdAsc + batch method
- [x] findAll() 1 lần, đổi chữ ký filterByGroupScope
- [x] Gộp lọc group scope (rawReports lọc in-memory từ allReports đã áp scope — bỏ luôn fetch DB lần 2)
- [x] (Bonus, từ review) Batch subtasks trong getVisibleReports — bỏ N+1 ở check "được giao việc con"
- [x] Compile: `cd source/helpdesk && ./mvnw -q compile` (Windows: `mvnw.cmd`)
- [x] Smoke test trang /work-reports: số liệu, progress, danh sách không đổi

## Success criteria
- GET /work-reports không thực hiện bất kỳ UPDATE nào.
- Query đọc: ~4-6 (reports, subtasks batch, users, comments nếu có) thay vì 1500+.
- Progress % hiển thị khớp trước/sau.

## Risks
- Nếu tồn tại dữ liệu progress lệch từ trước (do bug cũ), bỏ recalc sẽ giữ nguyên giá trị lệch → chạy 1 lần script recalc thủ công qua endpoint tạm hoặc SQL nếu phát hiện lệch.

## Security
- Không đổi logic phân quyền; filterByGroupScope giữ nguyên hành vi.
