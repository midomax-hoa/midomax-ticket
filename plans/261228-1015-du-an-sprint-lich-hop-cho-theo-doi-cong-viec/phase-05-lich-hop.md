# Phase 05 — Lịch họp daily / review + mail mời, nhắc

Trạng thái: xong (28/12/2026), đã review và test. Phụ thuộc: 02, 03, 04.

## Nghiệp vụ (`WorkMeetingService`)

- PO / Scrum Master đặt, sửa, huỷ; mọi thành viên dự án là người dự.
- Loại: Daily, Lập kế hoạch sprint, Review, Retro, Khác. Lặp: không / thứ 2–6 / hằng tuần, bắt buộc "lặp đến ngày" (tối đa 6 tháng). Gắn sprint tuỳ chọn. Địa điểm hoặc link Teams. Nội dung họp. Nhắc trước: không / 10 / 15 / 30 / 60 phút.
- `WorkMeetingOccurrences` (hàm thuần): liệt kê các buổi trong một khoảng ngày; test ranh giới tuần, cuối tuần, ngày cuối.

## Mail

- `GraphEmailService.sendEmail` thêm bản có tệp đính kèm (FileAttachment). Bản cũ giữ nguyên chữ ký.
- `WorkMeetingIcs`: sinh `.ics` chuẩn RFC 5545 (CRLF, gập dòng 75 octet, escape `, ; \` và xuống dòng, UID cố định theo cuộc họp, SEQUENCE = version, giờ UTC hoặc VTIMEZONE Asia/Ho_Chi_Minh, RRULE khớp kiểu lặp). METHOD:PUBLISH; huỷ thì STATUS:CANCELLED.
- Gửi: mời khi tạo, "đã đổi lịch" khi sửa giờ / địa điểm / lặp, "đã huỷ" khi huỷ; người được thêm vào dự án sau thì nhận lời mời các cuộc họp còn tới. Kèm chuông. Mỗi người một mail riêng (không lộ danh sách), đi làn hàng loạt để không chặn mail ticket.
- Nhắc: job mỗi phút tìm buổi bắt đầu trong khoảng nhắc, chèn dòng `work_meeting_reminders` (unique) TRƯỚC khi gửi → không gửi trùng khi chạy lại / hai máy chủ. Buổi đã bắt đầu thì không nhắc bù. Job lỗi một cuộc họp không ảnh hưởng cuộc khác. Tắt cờ mail thì chỉ chuông.
- Mail đẩy vào hàng phải là chuỗi dựng sẵn, không mang entity sang thread khác.

## Giao diện

- Tab **Lịch họp** ở trang dự án: các buổi sắp tới, nút "Đặt lịch họp", sửa, huỷ, nút tham gia nếu địa điểm là link http/https.
- Tab **Lịch** của Theo dõi công việc: hiện buổi họp của các dự án mình tham gia (có giờ, màu riêng + chú thích), không kéo được; bấm mở khung chi tiết (giờ, nơi họp / nút tham gia, nội dung, người dự, link Bảng của sprint).
- Link trong mail: `/work-reports/meetings/{id}` → mở tab Lịch và khung chi tiết; người ngoài dự án bị từ chối có thông báo.
- Theo bộ lọc dự án / sprint đang chọn; bộ lọc người không ẩn cuộc họp.

Test: quyền, ics, lặp, nhắc đúng 1 lần, huỷ thì không nhắc, escape HTML, tắt cờ.
