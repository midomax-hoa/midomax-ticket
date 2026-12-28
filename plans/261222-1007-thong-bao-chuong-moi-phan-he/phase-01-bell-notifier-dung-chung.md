# Phase 01 — BellNotifier dùng chung

**Model/Effort:** Sonnet medium · **Review:** Sonnet low · **Trạng thái:** chưa làm

## Việc
- Tạo `BellNotifier` (@Component, gọi `EmailService.notifyBell`): `toUsers(Collection<String> handlesOrEmails, String actor, title, message, type, linkUrl)`.
  - Chuẩn hoá người nhận về prefix email chữ thường (`a@midomax.vn` → `a`), khớp `NotificationController.getRecipientKeys`.
  - Bỏ actor (so sánh prefix), bỏ null/rỗng, bỏ trùng; try/catch từng bản ghi, log lỗi.
- Thay `WorkReportController.bell()` (:121) và các vòng lặp báo trưởng phòng/HR trong `AttendanceController` (:784, :995) bằng helper. Không đổi hành vi.

## File
- Tạo: `BellNotifier.java`, test `BellNotifierTest.java`
- Sửa: `WorkReportController.java`, `AttendanceController.java`

## Xong khi
- Test: bỏ actor, bỏ trùng giữa email và prefix, rỗng không lỗi. Toàn bộ test cũ pass (trừ 2 lỗi đã biết).
