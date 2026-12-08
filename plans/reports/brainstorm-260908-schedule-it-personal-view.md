# Brainstorm: Cá nhân hóa trang Lịch trình cho IT

**Date:** 2026-09-08 | **Status:** Approved

## Problem
Trang `/schedule` hiện show lịch busy-dates + dropdown IT + modal ticket theo ngày, giống nhau cho mọi role. Yêu cầu: IT đăng nhập vào lịch phải thấy công việc chi tiết **của chính mình** ngay; user thường giữ nguyên như hiện tại.

## Agreed Scope (từ Q&A)
- Nội dung chi tiết = **ticket được giao** (không gồm work-reports, attendance)
- Cách hiển thị = **nâng cấp modal hiện tại** (không đổi layout lịch)
- Phân quyền = IT xem được tất cả IT, nhưng **mặc định chọn sẵn chính mình**

## Solution
1. **HomeController `/schedule`**: thêm model attrs `isIt` (ROLE_IT) + `currentItEmail` (email user đăng nhập).
2. **schedule.html**: on load, nếu `isIt` và email có trong `itStaffDropdown` → auto-select + gọi `onItDropdownChange()` → busy-dates + modal lọc theo mình. Dropdown vẫn đổi được IT khác.
3. **API `/api/dashboard/it-schedule`**: bổ sung mỗi ticket `priority`, `slaDeadline`, `estimatedCompletionTime` (đã có trong entity Ticket).
4. **Modal**: viewer IT/Admin thấy thêm SLA deadline, priority, link mở ticket. User thường thấy modal gọn như cũ.

## Not Changing
DB, Spring Security config, busy-dates flow.

## Risks
- Khớp email OAuth2 principal ↔ `app_user.email`: tái dùng pattern `isAssigneeMatch` trong TicketServiceImpl.
- Cache `getItWorkloadStatus` 15s: không ảnh hưởng (chỉ đọc).

## Files
- `source/helpdesk/src/main/java/vn/midomax/helpdesk/HomeController.java` (schedule handler ~L95)
- `source/helpdesk/src/main/java/vn/midomax/helpdesk/TicketServiceImpl.java` (getItScheduleForDate ~L364)
- `source/helpdesk/src/main/resources/templates/schedule.html`

## Success Criteria
- IT login → /schedule → dropdown pre-selected bản thân, lịch highlight ngày bận của mình, modal ngày hiện ticket của mình kèm SLA/priority/link.
- User thường → /schedule không đổi so với hiện tại.
- Compile OK, không regression busy-dates.

## Open Questions
None.
