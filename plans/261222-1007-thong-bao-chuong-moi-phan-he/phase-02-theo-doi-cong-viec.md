# Phase 02 — Theo dõi công việc

**Model/Effort:** Sonnet high · **Review:** Sonnet medium · **Trạng thái:** chưa làm · **Cần:** phase 01

Người liên quan: `assignee`, `createdBy`, `watchers` (prefix email). linkUrl `/work-reports`.

| Sự kiện | Chỗ | Báo cho |
|---|---|---|
| Tạo việc (form) | `WorkReportController` /create :545 | thêm watchers (assignee đã có) |
| Tạo nhanh | /api/quick-create :945 | assignee |
| Tạo việc con | /api/create-subtask :1019 | assignee + watchers việc con |
| Tự lên 90% "chờ xác nhận" | `WorkReportServiceImpl` :364 | người tạo: "cần xác nhận hoàn thành" |
| Xác nhận hoàn thành | /api/{id}/confirm-complete :1003 | assignee + watchers |
| Xoá việc | /delete/{id} :778 | assignee + watchers |

Bỏ qua: toggle subtask, react comment, kéo thả board, cột board, import.

## Xong khi
- Test MockMvc mỗi sự kiện: đúng người nhận, không báo người thao tác.
