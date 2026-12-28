# Phase 03 — Chấm công

**Model/Effort:** Sonnet high · **Review:** Sonnet medium · **Trạng thái:** chưa làm · **Cần:** phase 01

Đơn: PENDING → HEAD_APPROVED (trưởng phòng) → APPROVED (HR = ADMIN hoặc phòng NSHC).

| Sự kiện | Chỗ | Báo cho | Link |
|---|---|---|---|
| Gửi đơn, phòng không có trưởng phòng | /my/request :697 (:784) | HR | `/attendance/requests` |
| HR duyệt cuối | /requests/{id}/approve :937 | thêm `headBy` | `/attendance/requests` |
| HR từ chối sau khi trưởng phòng đã duyệt | /requests/{id}/reject :1021 | thêm `headBy` | `/attendance/requests` |
| HR sửa / reset ngày công | /record/save :338, /record/reset :355 | nhân viên (AppUser theo employeeCode) | `/attendance/my` |
| Gán ca (lẻ / hàng loạt) | /shifts/assign :566, assign-bulk :597 | từng nhân viên (gộp 1 chuông/người) | `/attendance/my` |
| Cấp / thu quyền GPS | `AttendanceGpsPermissionController` /bulk :54, /assign :86 | user đó | `/attendance/my` |

Bỏ qua: GPS check-in, đồng bộ máy chấm công, thiết bị, ca, ngày lễ, địa điểm.

## Xong khi
- Test: đơn phòng không trưởng phòng tới HR; duyệt cuối báo trưởng phòng; gán ca hàng loạt không tạo trùng.
