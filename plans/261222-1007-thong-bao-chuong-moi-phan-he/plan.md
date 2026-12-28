# Plan: Chuông thông báo cho mọi phân hệ

Mục tiêu: mọi thao tác của người này liên quan tới người khác đều báo chuông trong app (không gửi mail). Ticket đã xong (commit `8f8d65d`). Nguyên tắc chung: không báo cho chính người thao tác, không báo việc CRUD dữ liệu gốc (danh mục, thiết bị, ngân sách…).

Nguồn: báo cáo scout (map endpoint từng phân hệ) trong phiên 22/12/2026.

## Bảng phase

| Phase | Việc | Model | Effort | Review | Trạng thái |
|---|---|---|---|---|---|
| 01 | `BellNotifier` dùng chung (chuẩn hoá về prefix email, bỏ người thao tác, bỏ trùng, nuốt lỗi) + thay các vòng lặp cũ | Sonnet | medium | Sonnet low | chưa làm |
| 02 | Theo dõi công việc: quick-create, tạo việc con, chờ xác nhận 90%, xác nhận hoàn thành, xoá, watcher lúc tạo | Sonnet | high | Sonnet medium | chưa làm |
| 03 | Chấm công: đơn không có trưởng phòng → HR, báo trưởng phòng khi HR duyệt/từ chối, HR sửa ngày công, gán ca, quyền GPS | Sonnet | high | Sonnet medium | chưa làm |
| 04 | Tài sản: biên bản chờ ký → người ký, đã ký → quản lý + IT, quản lý xác nhận → người ký + IT | Sonnet | medium | Sonnet medium | chưa làm |
| 05 | Gia hạn: đổi người phụ trách, người khác gia hạn hộ | Haiku | medium | Sonnet low | chưa làm |
| 06 | Phân quyền: admin đổi quyền → báo user đó | Haiku | low | Sonnet low | chưa làm |
| 07 | Icon chuông cho loại mới, test toàn bộ, E2E chuông, changelog | Haiku | medium | — | chưa làm |

Phụ thuộc: 01 trước; 02–06 chạy song song được (mỗi phase sở hữu controller riêng); 07 cuối.

## Không làm (không có luồng giữa hai người)
Chi phí, Hoá đơn, License 365, Nhân viên, thiết bị/ca/ngày lễ chấm công, cột bảng công việc, CRUD tài sản.

## Phase files
- [phase-01-bell-notifier-dung-chung.md](phase-01-bell-notifier-dung-chung.md)
- [phase-02-theo-doi-cong-viec.md](phase-02-theo-doi-cong-viec.md)
- [phase-03-cham-cong.md](phase-03-cham-cong.md)
- [phase-04-tai-san-ky-bien-ban.md](phase-04-tai-san-ky-bien-ban.md)
- [phase-05-gia-han.md](phase-05-gia-han.md)
- [phase-06-phan-quyen.md](phase-06-phan-quyen.md)
- [phase-07-icon-test-changelog.md](phase-07-icon-test-changelog.md)

## Câu hỏi còn mở
1. Đơn chấm công của phòng chưa có trưởng phòng → gửi thẳng HR (NSHC)? (đề xuất: có)
2. HR sửa/reset ngày công tay → báo nhân viên? (đề xuất: có)
