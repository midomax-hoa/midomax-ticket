# Phase 02 — Mail khi giao việc

Trạng thái: xong (28/12/2026), đã review và test. Phụ thuộc: 01.

- `WorkMailService`: dựng mail HTML gọn theo màu `EmailService.buildEmailTemplate` nhưng cho công việc; MỌI chữ người dùng nhập phải escape HTML; tiêu đề bỏ xuống dòng. Gửi qua `MailDispatcher.submitTicketMail` (làn mail lẻ), địa chỉ qua `EmailService.resolveEmail`. Không ra địa chỉ thì bỏ qua, vẫn có chuông.
- Cờ `app.work-mail.enabled=${APP_WORK_MAIL_ENABLED:true}`.
- Phần khung mail (header / footer / nút) tách riêng để phase 05 dùng lại; `GraphEmailService` sẽ thêm tệp đính kèm ở phase 05.
- Gửi khi: tạo việc giao người khác (`/create`), chuyển người phụ trách (`notifyReportChanges`), tạo việc con (`/api/create-subtask`), checklist có người (`/subtasks/add`), tạo nhanh (`/api/quick-create`, hiện chưa có cả chuông → thêm chuông + mail). Tự giao cho mình: không gửi.
- Không gửi khi: đổi trạng thái, bình luận, thêm người theo dõi, nhập Excel (chỉ chuông như cũ).
- Nội dung: tên việc, dự án, người giao (họ tên), hạn chót, ưu tiên, việc cha nếu có, nút "Mở công việc" → `{app.base-url}/work-reports/open/{id}`.
- Gửi mail lỗi không được làm hỏng việc lưu.

Test (thay `GraphEmailService` bằng bean giả như `TicketMailBackgroundTest`): từng đường giao việc gửi đúng 1 mail đúng người; tự giao không gửi; tên việc chứa `<script>` được escape; tắt cờ thì không gửi.
