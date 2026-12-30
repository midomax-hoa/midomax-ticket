# Phase 04 — Sprint: kế hoạch, lọc, tiến độ

Trạng thái: xong (28/12/2026), đã review và test. Phụ thuộc: 01, 03.

## Nghiệp vụ (`WorkSprintService`)

- PO / Scrum Master: tạo, sửa, bắt đầu, đóng, xoá (chỉ sprint PLANNED; việc bên trong về không sprint).
- Ngày kết thúc ≥ ngày bắt đầu; tối đa 1 sprint ACTIVE mỗi dự án (khoá hàng dự án khi bắt đầu để hai người bấm cùng lúc không tạo hai sprint).
- Xếp việc vào sprint: chỉ việc cha, cùng dự án, sprint chưa đóng; cần quyền sửa việc đó. Việc BACKLOG đưa vào sprint thì chuyển sang PLANNING. Đổi tên dự án của việc sang dự án khác → tự bỏ sprint.
- Đóng sprint: chọn việc chưa xong đi đâu — sprint kế tiếp (PLANNED) / về Backlog / giữ không sprint. Chụp `closed_done`, `closed_total` TRƯỚC khi chuyển. Việc đã về Backlog giữ tiến độ.
- Mở lại sprint đã đóng: không làm.

## Giao diện

- Tab **Sprint** ở trang dự án: từng sprint (tên, mục tiêu, ngày, trạng thái, xong x/y, % trung bình, còn n ngày / trễ n ngày), danh sách việc trong sprint, khối "Việc chưa xếp sprint" tick nhiều rồi "Đưa vào sprint". Nút Bắt đầu / Đóng / Sửa.
- **Biểu đồ việc còn lại (burndown)** cho sprint đang chạy và đã đóng: SVG dựng từ `completedAt` của việc cha, đường thực tế tới hôm nay + đường lý tưởng, có chữ thay thế. Dữ liệu tính ở Java, có test.
- Bộ lọc **Sprint** trên thanh lọc Theo dõi công việc: `?sprint=ID`, áp cho Bảng, Danh sách, Lịch, Timeline, Dashboard, Xuất Excel; giữ khi đổi tab / đổi lọc khác; "Bỏ lọc" xoá. Chỉ hiện khi người dùng ở dự án có sprint. Sprint không thuộc dự án mình thấy → bỏ qua.
- Đang lọc một sprint: dải trên Bảng "Sprint 1 · 05/01–16/01 · Xong 6/10 việc · 72% · còn 3 ngày" + link về trang sprint. Thêm thẻ nhanh lúc đó thì việc vào luôn dự án + sprint đó.
- Thẻ trên Bảng và dòng Danh sách: nhãn `.wr-tag` tên sprint.
- Popup chi tiết việc: ô chọn sprint (chỉ việc cha thuộc dự án đã lập, có quyền sửa).
- Tab Backlog: nút "Đưa vào sprint" bên cạnh "Đưa lên Bảng" nếu dự án của việc có sprint chưa đóng.

## Lưu ý

- Link trong header có nhiều chỗ ghép tham số: thêm `sprint` vào TẤT CẢ, kể cả form ẩn; có test duyệt mọi link giữ `sprint`.
- `currentStatus` và bộ lọc khác giữ nguyên hành vi. Tránh N+1.
