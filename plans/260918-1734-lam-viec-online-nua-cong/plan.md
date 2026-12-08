# Làm việc online — loại đơn thứ 3, tính 0,5 công/ngày

**Ngày bắt đầu:** 2026-09-18 · **Hoàn tất code + test:** 2026-09-21 · **Branch:** main
**Trạng thái:** ✅ Code + test xong. ⏳ Còn bước E2E Playwright trên browser thật (chờ tài khoản đăng nhập local).

## Yêu cầu (đã chốt với user)

1. "Làm việc online" là **loại đơn thứ 3** (`ONLINE`), đứng cạnh `LEAVE` (Phiếu đăng ký nghỉ) và `SUPPLEMENT` (Bổ sung công) — có nút riêng trong modal, badge riêng, mẫu phiếu riêng.
2. Ngày online đã duyệt = **0,5 công cố định**, bỏ qua dữ liệu máy chấm công, xoá phạt trễ/về sớm.
3. Duyệt **2 cấp giống đơn nghỉ**: PENDING → HEAD_APPROVED → APPROVED, có chữ ký, tải file .docx.

## Đã làm xong

### Backend
| File | Thay đổi |
|---|---|
| `LeaveRequest.java` | `TYPE_ONLINE`, hằng `ONLINE_WORK_DAYS = 0.5`, `isOnline()`, `getTypeLabel()`, `getDetailLabel()` (gom nhãn phụ dùng chung cho 3 template) |
| `AttendanceRecord.java` | `ST_ONLINE = "ONLINE"` |
| `AttendanceService.java` | `applyApprovedRequest()`: đơn online → `ST_ONLINE`, 0,5 công, late/early = 0. Đổi sang package-private cho test gọi trực tiếp |
| `AttendanceController.java` | `resolveRequestType()` nhận 3 loại; `perDay` theo loại đơn; tổng kết tháng `double[2]` → `double[3]`; model attr `isOnline` cho trang xem phiếu |
| `LeaveRequestDocService.java` | `writeOnlineBody()`, tiêu đề "ĐƠN ĐĂNG KÝ LÀM VIỆC ONLINE", file `DonLamViecOnline_*.docx` |

### Giao diện
| File | Thay đổi |
|---|---|
| `attendance-user.html` | Nút thứ 3 `💻 Làm việc online`; `REQ_TYPE_INFO` thay chuỗi `isLeave ? ... : ...`; `updateTotalDays()` tính 0,5/ngày; badge `@` + CSS `.st-online`; option ONLINE trong select sửa tay; `data-req-detail` dùng `detailLabel` |
| `attendance.html` | Badge `@`, option ONLINE, `data-req-detail` dùng `detailLabel` |
| `attendance-requests.html` | CSS `.b-online`, badge 3 nhánh ở 2 bảng, **cột "Công làm việc online"** trong tổng kết tháng (`colspan` 3 → 4) |
| `attendance-request-view.html` | Thân phiếu online riêng; khối bổ sung công đổi thành `th:unless="${isLeave or isOnline}"` |

### Kết luận kỹ thuật
- **Không cần migration**: `leave_requests.type` = `varchar(12)` (đủ cho "ONLINE"), `attendance_records.status` = `varchar(255)`.
- Ngày lễ vẫn ưu tiên 1 công (`applyHoliday` chạy trước), đơn online trong ngày lễ không bị hạ xuống 0,5.

## Kiểm thử

- `mvnw compile` — sạch.
- **`AttendanceOnlineRequestTest` mới: 8/8 pass**
  - 1 ngày online → 0,5 công; 4 ngày → 2,0 công
  - Đơn online đã duyệt phủ lên bản ghi máy chấm công (1,0 công + trễ 25' → 0,5 công, trễ 0)
  - Đơn nghỉ phép vẫn giữ 1 công (không bị nhánh mới làm hỏng)
  - Render `/attendance/my`, `/attendance/requests`, `/attendance/requests/{id}/view`
  - Tải `.docx` đúng tên `DonLamViecOnline`
- **Full suite: 54 test, 4 lỗi CÓ SẴN TỪ TRƯỚC, không liên quan:**
  - `AdminHomeTest` ×2 — chờ widget `dino-jump`, chuỗi này không tồn tại trong bất kỳ template nào
  - `InvoiceLedgerTest.userThuongKhongVaoDuocSoHoaDon` — 403 vs 302, phân quyền sổ hóa đơn
  - `ItdBudgetImportTest.parseItdBudgetFile` — lệch tổng OPEX
  - *Lưu ý:* không đối chiếu được với HEAD vì cây làm việc đang có nhiều thay đổi chưa commit khác và HEAD gốc không compile được (thiếu `DocRow` trong `AssetHandoverService`).
- `docs/project-changelog.md` — đã cập nhật.

## Còn lại

1. **E2E Playwright trên browser thật** — BỊ CHẶN: cần username/password một tài khoản local. DB chỉ có hash, không đọc/sửa được (và không nên). Kịch bản cần chạy: gửi đơn online → trưởng BP duyệt → NSHT chốt → rebuild bảng công → ngày đó hiện `@` 0,5 công → xem phiếu + tải .docx.
2. `code-reviewer` agent review.

## Câu hỏi chưa giải quyết

- Bảng công tháng (`attendance-timesheet`) / export Excel: ngày online đang gộp vào "ngày đi làm". Có cần cột riêng không?
- Ngày online rơi vào T7/CN: hiện không có bản ghi công nên đơn không áp được. Có cần xử lý không?
- Có giới hạn số ngày online mỗi tháng không?
