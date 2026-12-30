---
title: Dự án, sprint, lịch họp và mail giao việc cho Theo dõi công việc
status: completed
priority: P1
branch: agile-cho-duyet
created: 2026-12-28
---

# Dự án, sprint, lịch họp, mail giao việc

Yêu cầu (góp ý của Scrum Master): xem tiến độ theo sprint; lưu điều lệ dự án + ai là PO / Scrum Master để phân quyền;
giao việc có gửi mail; đặt lịch daily / review tự gửi mail và thấy lịch khi bấm vào.
Không làm: Dashboard theo format riêng (chưa có mẫu).

**KHÔNG commit, KHÔNG push.** Code để nguyên chưa commit trong worktree này cho tới khi chủ dự án bảo.

| Phase | Việc | Model | Effort | Review |
|---|---|---|---|---|
| 01 | [Bảng dữ liệu V28 + luật quyền theo dự án](phase-01-du-lieu-va-quyen-du-an.md) | Opus | medium | Opus, high (gộp với 04) |
| 02 | [Mail khi giao việc](phase-02-mail-giao-viec.md) | Sonnet | medium | — (gộp review cuối) |
| 03 | [Trang Dự án: điều lệ, thành viên](phase-03-trang-du-an.md) | Sonnet | medium | Sonnet, medium (giao diện) |
| 04 | [Sprint: kế hoạch, lọc, tiến độ](phase-04-sprint.md) | Opus | medium | Opus, high |
| 05 | [Lịch họp + mail mời / nhắc](phase-05-lich-hop.md) | Opus | medium | Opus, high |
| 06 | Test toàn luồng bằng trình duyệt, changelog, đóng gói (xong) | Chính | — | — |
| 07 | [Ghi chép daily](phase-07-ghi-chep-daily.md) | Sonnet | medium | Opus, high (gộp với 08) |
| 08 | [Biên bản cuối sprint](phase-08-bien-ban-sprint.md) | Sonnet | medium | Opus, high |
| 09 | Test trình duyệt phần 07–08, chạy lại toàn bộ test, changelog | Chính | — | — |
| 10 | Đưa trang Dự án vào chung khung, chung hàng tab với Bảng / Danh sách (góp ý sau khi xem thử) | Chính | — | Sonnet, medium |
| 11 | Thêm việc ngay trong thẻ sprint, nói rõ khi chưa có biểu đồ, câu tóm tắt trên biểu đồ | Chính | — | — |

Thứ tự: 01 → 02 → 03 → 04 → 05 → 06 (máy ít RAM: mỗi lúc một lần Maven).

## Quyết định thiết kế (mặc định, chủ dự án đổi được)

- Dự án nối với công việc bằng **tên** (`work_reports.project_name`, không phân biệt hoa thường) như hiện nay. Việc cũ không phải chuyển đổi.
- Vai trò trong dự án: `PO`, `SCRUM_MASTER`, `MEMBER`. Dự án mở là tự nguyện: chưa lập dự án thì luật xem cũ giữ nguyên.

| Quyền | PO | Scrum Master | Thành viên |
|---|---|---|---|
| Xem mọi việc của dự án, điều lệ, sprint, lịch họp | ✓ | ✓ | ✓ |
| Sửa / giao lại việc, xếp việc vào sprint | ✓ | ✓ | chỉ việc của mình |
| Lập, bắt đầu, đóng sprint; đặt lịch họp | ✓ | ✓ | – |
| Sửa điều lệ, thành viên; đổi tên, đóng dự án | ✓ | – | – |

- Xoá việc, chốt hoàn thành, đổi hạn đã khoá: giữ luật cũ (người tạo).
- Admin hệ thống sửa được cấu hình mọi dự án nhưng không tự thấy việc của người khác (giữ luật "áp cho cả Admin").
- **Chống tự nâng quyền**: tên dự án đã có việc của người khác thì chỉ Admin lập được; đổi tên sang tên đang có việc / dự án khác thì từ chối. "Dự án chung" không lập được.
- Sprint gắn ở **việc cha**, việc con ăn theo. Tiến độ đo bằng số việc cha xong / tổng + % trung bình. Mỗi dự án tối đa một sprint đang chạy.
- Lịch họp gửi mail kèm file `.ics` (bấm là vào lịch Outlook), không cần thêm quyền Microsoft.
- Nhập Excel không gửi mail giao việc (tránh gửi hàng loạt).
- Tắt được mail mới bằng `APP_WORK_MAIL_ENABLED=false` (mặc định true).

## Checklist giao diện (chung cho phase 03–05)

Trang mẫu: `work-reports.html` + `fragments/work-report-*` (cùng phân hệ, người dùng đã duyệt giao diện Kamito).

- Khung trang: `fragments/page-transition-head :: tags`, `fragments/sidebar :: sidebar('work-reports')`, `.main-content#main-content`, `.topbar.wr-topbar` có `.wr-kicker` + `h4` + `.wr-lead`, nút ở `.wr-title-btns`, chuông `.wr-bell`.
- Khối nội dung: `section.wr-panel`; tab `.wr-tabs`; bộ lọc `.wr-fld` / `.wr-dd-btn` / `.wr-dd-menu`.
- Người: `.wr-av` + `wr-c{n}` từ `wrColors`, họ tên từ `wrPeople.name/initial`; JS dùng `WrUi.nameOf/initialOf`. Không bao giờ hiện tài khoản mail.
- Tiến độ `.wr-bar > i` (thêm `is-done`), nhãn `.wr-tag` / `.wr-pri`, trống `.wr-dd-empty` / kiểu `.wr-bl-empty`.
- Nút `btn btn-primary`, `btn btn-outline-secondary`; hộp thoại `modal fade` Bootstrap như `createReportModal`; ngày giờ `flatpickr`.
- Màu chỉ lấy biến `--k-*` của `kamito-theme.css`; không thêm mã màu mới.
- Lỗi: thông báo tiếng Việt nói rõ lý do; xoá / đóng thì `confirm`.
- Mọi ghi dữ liệu là POST; script CSRF chung đã tự gắn mã cho form, `fetch`, `$.ajax`.
- Điện thoại (≤768px) không tràn ngang.

## Câu hỏi còn mở (hỏi Scrum Master, không chặn việc)

1. Mẫu Dashboard và mẫu điều lệ của họ.
2. Đo sprint bằng số việc (đang làm) hay giờ / điểm?
3. Bảng quyền ở trên đã đúng ý chưa?
