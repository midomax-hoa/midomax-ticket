# Brainstorm: Tối ưu lag trang Báo Cáo Công Việc (/work-reports)

Date: 2026-09-07 | Status: APPROVED by user

## Problem
- Trang /work-reports lag khi hiển thị, task con show ra nhiều.
- Quy mô: > 500 báo cáo cha (user confirm).

## Root causes (đã xác minh trong code)
File: `source/helpdesk/src/main/java/vn/midomax/helpdesk/WorkReportController.java` (GET handler L118-237)

1. **N+1 + write trong GET** (L195-207): mỗi báo cáo cha → `recalculateParentProgress()` (tính + GHI DB), `getReportById()` (đọc lại), `getSubTasks()` (query riêng). 500 cha ≈ 1500+ query/pageload.
2. **Không phân trang**, dateFilter mặc định ALL → load hết.
3. `appUserRepository.findAll()` gọi 3 lần/request (assignees L179, allUsers L226, filterByGroupScope L291).
4. `filterByGroupScope` chạy 2 lần (rawReports + allReports L135-140).
5. Frontend: template `work-reports.html` 2780 dòng, render toàn bộ task con vào DOM kể cả nhóm đóng → DOM lớn, scroll/paint chậm.

## Approaches evaluated
- A. Chỉ tối ưu query: đủ cho <100 records, không đủ cho >500.
- B. Chỉ lazy load: giảm DOM nhưng backend vẫn nặng.
- C. **Combined 3 phases (CHOSEN)**: query opt → default filter/pagination → lazy load.

## Approved design

### Phase 1 — Query optimization (biggest win, lowest risk)
- Bỏ `recalculateParentProgress()` khỏi GET; chuyển sang gọi tại các endpoint tạo/sửa/xóa subtask + child report. Chạy recalc 1 lần toàn bộ trước khi bỏ (migration).
- Batch load subtasks: `findByParentIdIn(ids)` 1 query, group theo parentId trong Java.
- `appUserRepository.findAll()` 1 lần/request, reuse cho assignees/allUsers/filterByGroupScope (truyền list vào).
- Gộp rawReports/allReports: lọc group scope 1 lần.

### Phase 2 — Default filter + pagination
- Default `dateFilter=WEEK` (hoặc tháng hiện tại) thay ALL.
- Đẩy date filter + quyền xuống WHERE clause; phân trang parent reports (30-50/page) khi chọn ALL.
- Statistics đầu trang dùng COUNT query thay vì stream list.

### Phase 3 — Lazy load subtasks (DOM reduction)
- Render chỉ hàng cha + count con; expand mới gọi `GET /work-reports/{id}/subtasks` (Thymeleaf fragment hoặc JSON), cache client-side.
- Giữ nguyên hành vi tô đỏ quá hạn / filter cho hàng con.

## Risks
- Bỏ recalc khỏi GET → progress cũ nếu có write-path quên gọi recalc. Mitigation: rà tất cả điểm ghi WorkSubTask/child report; recalc migration 1 lần.
- Lazy load phá filter hiện tại nếu filter đang áp lên hàng con client-side — cần kiểm tra template.

## Success metrics
- Pageload /work-reports < 1s với >500 báo cáo (hiện tại: nhiều giây).
- Số query/request giảm từ ~1500 xuống < 10.
- Không thay đổi số liệu progress/thống kê hiển thị.

## Decisions confirmed by user
- Recalc chỉ khi thay đổi subtask: YES.
- Cả 3 hướng đều duyệt, thứ tự 1→2→3.
