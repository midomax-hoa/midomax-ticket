---
title: Cá nhân hóa trang Lịch trình cho IT
status: in-progress
created: 2026-09-08
mode: fast
blockedBy: []
blocks: []
---

# Plan: Cá nhân hóa trang /schedule cho IT

**Brainstorm:** [../reports/brainstorm-260908-schedule-it-personal-view.md](../reports/brainstorm-260908-schedule-it-personal-view.md)

## Goal
IT đăng nhập vào `/schedule` → dropdown tự chọn sẵn chính mình, lịch busy-dates lọc theo mình, modal ngày hiện chi tiết ticket (SLA deadline, thời gian dự kiến hoàn thành, link mở ticket). User thường giữ nguyên trải nghiệm hiện tại.

## Phases

| # | Phase | File | Status |
|---|-------|------|--------|
| 1 | Backend: nhận diện IT + enrich API | [phase-01-backend-identify-it-and-enrich-api.md](phase-01-backend-identify-it-and-enrich-api.md) | completed |
| 2 | Frontend: auto-select + modal chi tiết | [phase-02-frontend-autoselect-and-modal-detail.md](phase-02-frontend-autoselect-and-modal-detail.md) | completed |
| 3 | Tóm lược số việc ngay trên ô lịch (bổ sung theo yêu cầu) | API `/api/dashboard/busy-summary` (map ngày→số ticket) + nhãn "N việc" trong ô ngày, ẩn chấm đỏ khi có nhãn | completed |

## Key Facts (đã xác minh trong code)
- `ReporterIdentity.emailOf(auth)` trả email từ claim 365 (mail/userPrincipalName/email/preferred_username) — dùng để khớp với `itWorkload[].email`.
- `getItScheduleForDate` (TicketServiceImpl.java:414-422) đã trả `priority` trong ticketSummary → chỉ cần thêm `slaDeadline`, `estimatedCompletionTime`.
- Dropdown `#itStaffDropdown` (schedule.html:201) option value = email; `onItDropdownChange()` đã re-render lịch + info box.

## Dependencies
Không có. Plan `260907-1000-work-reports-performance-optimization` không đụng file nào chung.

## Success Criteria
- IT login → dropdown pre-selected bản thân, info box hiện, lịch highlight ngày bận của mình.
- Modal ngày (viewer IT/Admin): mỗi ticket có SLA deadline, ETA, link `/ticket-management`.
- User thường: không đổi gì so với hiện tại.
- `mvn compile` OK.
