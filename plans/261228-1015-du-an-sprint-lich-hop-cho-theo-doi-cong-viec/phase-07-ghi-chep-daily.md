# Phase 07 — Ghi chép daily

Trạng thái: xong (28/12/2026), đã review và test. Phụ thuộc: 01, 03, 05. Ưu tiên: P2. Theo checklist giao diện trong plan.md.

## Yêu cầu
- Tab **Daily** ở trang dự án (`?tab=daily&date=YYYY-MM-DD`, mặc định hôm nay; ngày sai / tương lai → hôm nay). Đặt sau tab Sprint.
- Mỗi người trong dự án (PO, Scrum Master, thành viên) ghi cho chính mình ba ô: **Hôm qua đã làm**, **Hôm nay sẽ làm**, **Đang vướng gì** (để trống nếu không). Ít nhất một ô có chữ; mỗi ô tối đa 2000 ký tự.
- Chỉ ghi / sửa được ghi chép của **hôm nay**, của **chính mình**. Ngày cũ chỉ xem. Dự án đã đóng: chỉ xem.
- Chưa ghi hôm nay thì ô "Hôm qua đã làm" điền sẵn chữ "Hôm nay sẽ làm" của lần ghi gần nhất trước đó (người dùng sửa được, chưa lưu gì).
- Danh sách cả nhóm trong ngày: người đang vướng lên đầu và phần vướng nổi bật; cuối danh sách ghi tên những người chưa ghi (chỉ khi đang xem hôm nay và dự án còn mở). Có nút ngày trước / ngày sau (không quá hôm nay).
- Ô "Đang vướng" mà cả ô chỉ là câu trả lời "không có gì" (không, khong, không có, không có gì, không vướng, ko, k, no, none, chưa, -, . và tương tự; bỏ qua hoa thường, khoảng trắng, dấu câu cuối) thì coi như để trống.
- Khi ô "Đang vướng" từ trống thành có chữ: báo **chuông** cho PO và Scrum Master của dự án (trừ chính người ghi). Sửa chữ khi đã vướng sẵn thì không báo lại. Không gửi mail.
- Hộp chi tiết buổi họp loại DAILY trên Lịch có thêm link "Ghi daily" tới tab này.

## Kiến trúc
- Migration MỚI `V29__ghi_chep_daily.sql` (KHÔNG sửa V28 — bản chạy thử đã áp V28): `work_daily_notes` (id, project_id, handle varchar(255) utf8mb4_bin, note_date date, done text, plan text, blocker text, updated_at datetime(6)); unique (project_id, handle, note_date).
- `WorkDailyNote`, `WorkDailyNoteRepository`, `WorkDailyNoteService` (luật + quyền), `WorkDailyNotePageViewBuilder`, `WorkDailyNoteController` (POST `/work-reports/projects/{id}/daily`), fragment `work-project-daily-tab.html`.
- Theo đúng mẫu của WorkSprint*/WorkMeeting*: khoá dòng dự án rồi mới đọc, `IllegalStateException` = câu báo cho người dùng, ngoài dự án = 404, giữ chữ đã gõ khi lưu lỗi (flash).
- Người đã rời dự án: ghi chép cũ vẫn hiện ở ngày cũ, không nằm trong "chưa ghi".
- Hai tab trình duyệt của cùng một người: bản lưu sau thắng, không được 500 vì khoá duy nhất.

## Tiêu chí xong
- Test: quyền (người ngoài, Admin ngoài dự án không xem / ghi được nội dung), chỉ hôm nay, điền sẵn, chuông một lần, dự án đóng, chữ có `<script>` hiện nguyên văn, lưu hai lần liên tiếp.
- Test liên quan pass. Không commit.
