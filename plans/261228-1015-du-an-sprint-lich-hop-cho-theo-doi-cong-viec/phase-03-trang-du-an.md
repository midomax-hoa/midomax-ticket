# Phase 03 — Trang Dự án: điều lệ, thành viên

Trạng thái: xong (28/12/2026), đã review và test. Phụ thuộc: 01. Theo checklist giao diện trong plan.md.

- `WorkProjectController` tại `/work-reports/projects` (interceptor phân hệ đã chặn theo tiền tố).
- **Danh sách** `work-projects.html`: thẻ các dự án mình tham gia (tên, PO, Scrum Master, số thành viên, % tiến độ việc cha, sprint đang chạy). Bên dưới: "Dự án chưa lập điều lệ" = tên dự án trong các việc mình thấy mà chưa lập; nút "Lập dự án" chỉ hiện khi được phép, không được phép thì ghi "Nhờ Admin lập". Nút "Tạo dự án".
- **Chi tiết** `/work-reports/projects/{id}` `work-project-detail.html`, tab trong trang: Điều lệ · Thành viên · Sprint · Lịch họp (hai tab sau để khung trống có fragment riêng cho phase 04, 05). Tab nhớ theo `?tab=`.
  - Điều lệ: Mục tiêu, Phạm vi, Tiêu chí hoàn thành, Rủi ro, link file điều lệ, ngày bắt đầu / kết thúc. PO sửa bằng form; người khác chỉ đọc. Link chỉ nhận http/https, mở tab mới `rel="noopener"`.
  - Thành viên: họ tên, phòng ban, vai trò; PO thêm người (ô tìm theo tên, chọn nhiều), đổi vai trò, gỡ. Khối ngắn "Vai trò được làm gì". Chuông cho người vừa được thêm.
  - Nút đi nhanh: "Xem Bảng của dự án" → `/work-reports?view=board&project=<tên>`.
- Người ngoài dự án mở `/{id}` → về danh sách kèm thông báo. Admin mở được để cấu hình.
- Lối vào: nút / tab "Dự án" trong `fragments/work-report-page-header-and-filters.html` (cuối dãy tab, trước nút ghim). Không thêm mục sidebar.
- CSS riêng `work-project-pages.css`, JS riêng từng việc, mỗi file < 200 dòng. Chia fragment theo tab.

Test: MockMvc từng vai trò; escape; link `javascript:` bị từ chối.
