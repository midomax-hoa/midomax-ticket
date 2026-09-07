# Phase 03: Lazy Load Subtasks

## Overview
- Priority: MEDIUM | Status: done
- Giảm DOM: chỉ render hàng cha + badge số lượng con; task con tải khi bấm mở nhóm.

## Context
- `templates/work-reports.html` (2780 dòng) — xác định fragment render hàng subtask/child report.
- `WorkReportController.java` — thêm endpoint fragment.

## Implementation steps
1. **Tách fragment Thymeleaf**: đưa phần render các hàng task con + báo cáo con vào `th:fragment="subtaskRows(report, subtasks, childReports)"` (có thể để ngay trong work-reports.html hoặc file fragments riêng — ưu tiên file fragments riêng vì work-reports.html đã quá dài).
2. **Endpoint mới**: `GET /work-reports/{id}/subtasks-fragment` trả về fragment đã render (kiểm tra quyền xem report đó bằng cùng luật filterByGroupScope/visible trước khi trả).
3. **Client JS**: khi bấm expand nhóm lần đầu → fetch fragment, chèn vào tbody; đánh dấu `data-loaded` để không fetch lại (cache client). Collapse chỉ ẩn/hiện.
4. **Giữ hành vi hiện có**: tô đỏ quá hạn, nút sửa/xóa, checkbox — fragment dùng lại đúng markup cũ nên hành vi giữ nguyên. Kiểm tra các event handler bind theo delegation (nếu bind trực tiếp lúc DOMContentLoaded phải chuyển sang delegation trên container).
5. **Nhóm đang mở sẵn** (nếu có logic auto-expand): với nhóm mặc định mở, có thể render server-side như cũ để tránh nháy — chỉ lazy các nhóm đóng.

## Todo
- [x] Tách fragment subtask rows
- [x] Endpoint /{id}/subtasks-fragment + kiểm tra quyền
- [x] JS fetch-on-expand + cache
- [x] Chuyển event handler sang delegation nếu cần
- [x] Compile + test: mở/đóng nhóm, sửa/xóa subtask sau khi lazy load, quá hạn tô đỏ

## Implementation notes

- **Fragment file**: Created `templates/fragments/work-report-subtask-rows.html` with `th:fragment="subtaskRows(report, subtasks, childReports)"` reusing existing markup.
- **Endpoint**: `WorkReportController.subtasksFragment(id)` at `GET /work-reports/{id}/subtasks-fragment`; enforces access check via `assertCanAccessReport()` and `filterByGroupScope()`.
- **Client JS**: Toggle subtask tree lazy-fetches fragment on first expand, caches via `data-loaded` attribute, toggles visibility on collapse. Shared promise prevents duplicate requests.
- **Auto-expand behavior**: Removed intentionally. Trees now start collapsed with count badges in group header. Reduces initial DOM size (critical for optimization goal); users expand explicitly on demand.
- **Tests**: 3/3 WorkReportTest pass; 4 pre-existing unrelated failures noted in code review report.
- **Code review**: 8.5/10; all concerns identified in review have been fixed.

## Success criteria
- Pageload ban đầu không chứa hàng task con của nhóm đóng; DOM giảm rõ rệt.
- Mọi thao tác trên subtask hoạt động như trước sau khi load lazy.

## Risks
- Filter client-side (nếu có) đang áp lên hàng con sẽ không thấy hàng chưa load → kiểm tra template; nếu có, filter phải áp lại sau khi fragment chèn vào.
- Endpoint fragment phải kiểm tra quyền, tránh lộ subtask của report không thuộc phạm vi user.
