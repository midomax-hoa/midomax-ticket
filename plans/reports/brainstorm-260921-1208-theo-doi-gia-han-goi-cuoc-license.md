# Brainstorm: Theo dõi ngày gia hạn gói cước / license / hợp đồng

- Ngày: 2026-09-21
- Nhánh: main
- Trạng thái: ĐÃ CHỐT THIẾT KẾ — chờ lập kế hoạch

## 1. Vấn đề

Các khoản có ngày hết hạn nằm rải rác hoặc không được lưu:

- `SoftwareLicense` có `expiryDate` + `getStatus()` (EXPIRED/EXPIRING 30 ngày) nhưng thiếu chu kỳ, chi phí, người phụ trách.
- `License365` sync từ Microsoft, không có ngày hết hạn.
- Gói cước mạng/viễn thông, domain, hosting, SSL, cloud: **chưa có chỗ nào lưu**.
- `Asset` chỉ có `purchaseDate`, **không có trường bảo hành**.
- Không có cảnh báo tự động — quên gia hạn thì đứt dịch vụ.
- Chi phí gia hạn không nối được với ngân sách, dù `BudgetItem.costType` đã có sẵn giá trị "GIA HẠN" và `ToolExpense.budgetItemId` đã khấu trừ ngân sách.

## 2. Hạ tầng sẵn có (tận dụng, không làm lại)

| Thành phần | Dùng để |
|---|---|
| `EmailService.notifyBell(recipient, title, msg, type, linkUrl)` | Chuông thông báo |
| `Notification` entity + `NotificationRepository` | Lưu thông báo |
| `TicketAutoCloseScheduler` | Mẫu `@Scheduled` cron |
| `ToolExpense` (fundId, budgetItemId, invoiceNumber, invoicePath) | Ghi phiếu chi |
| `BudgetItem.costType` giá trị "GIA HẠN" + `spentAmount` | Khấu trừ ngân sách |
| `ExpenseController.refreshBudgetItemSpent()` (đang private) | Cập nhật đã chi — cần rút ra service |
| `ModuleAccessInterceptor` | Phân quyền theo phòng ban |
| `SoftwareLicenseController.canEdit()` | Luật quyền ADMIN/IT/MANAGER |

## 3. Các hướng đã cân nhắc

| Hướng | Ưu | Nhược | Kết luận |
|---|---|---|---|
| Bảng mới `renewal_item`, để `SoftwareLicense` yên | Nhanh, không đụng dữ liệu cũ | 2 bảng gần giống hệt, 2 scheduler, 2 trang — nợ kỹ thuật ngay ngày đầu | Loại |
| Gộp tất cả vào bảng chung mới, migrate `SoftwareLicense` vào | Sạch nhất về khái niệm | Tốn migrate dữ liệu cũ, rủi ro | Loại |
| **Mở rộng chính `SoftwareLicense` (thêm type + chu kỳ)** | Không tạo bảng mới, không mất dữ liệu, một chỗ duy nhất | Tên bảng `software_license` lệch nghĩa (đổi tên được, tốn 1 migration tùy chọn) | **CHỌN** |

## 4. Giải pháp chốt

### 4.1 Mô hình dữ liệu

Mở rộng `software_license` — cột thêm đều nullable hoặc có default, không xóa cột nào:

| Cột | Kiểu | Mục đích |
|---|---|---|
| `type` | String | MANG / DOMAIN_HOSTING / SSL_CLOUD / PHAN_MEM / BAO_TRI |
| `renew_cycle` | String | MONTHLY / QUARTERLY / YEARLY / ONE_TIME |
| `cost_amount` | long | Tiền mỗi kỳ (VND) |
| `owner_username` | String | Người phụ trách (FK mềm sang `AppUser.username`, chỉ chọn user active) |
| `budget_item_id` | Long | Hạng mục ngân sách mặc định |
| `default_fund_id` | Long | Quỹ mặc định (`ToolExpense` bắt buộc có fundId) |
| `alert_days` | Integer | Nhắc trước N ngày, mặc định 30 |
| `active` | Boolean | Ngừng dùng thì tắt, không xóa (giữ lịch sử) |
| `last_alert_date` | LocalDate | Chống bắn chuông lặp |

`purchasedQty` / `assignedQty` giữ nguyên — chỉ hiện khi `type=PHAN_MEM`, loại khác để 0 và ẩn cột.

Bảng mới `renewal_history` (chỉ append):
`id, license_id, renewed_at, old_expiry, new_expiry, amount, invoice_number, tool_expense_id, created_by`

`Asset` thêm `warranty_expiry` (LocalDate) + `getWarrantyStatus()` tô màu trang tài sản. **Tách hẳn, không đưa bảo hành vào bảng gia hạn** — 200 laptop = 200 dòng rác, mà hết bảo hành thì không ai đi "gia hạn".

Đổi tên bảng `software_license` thành `renewal_item`: **tùy chọn**, tách riêng 1 migration, làm sau cùng.

### 4.2 Luồng "Đã gia hạn" (1 click)

```
Bấm "Đã gia hạn"
  -> modal: ngày gia hạn (mặc định hôm nay), số tiền (prefill cost_amount),
            quỹ + hạng mục ngân sách (prefill), số hóa đơn, ảnh hóa đơn
  -> @Transactional trong RenewalService:
       1. expiry_date += renew_cycle (LocalDate.plusMonths — Java tự kẹp ngày 31)
          Nếu đã quá hạn thì tính từ hôm nay
       2. INSERT renewal_history
       3. INSERT ToolExpense (fundId, budgetItemId, itemName, amount, invoiceNumber...)
       4. refreshBudgetItemSpent(fundId, budgetItemId)
       5. last_alert_date = null (reset chu kỳ cảnh báo)
```

- Bỏ trống quỹ thì bỏ qua bước 3-4, vẫn ghi lịch sử (kế toán nhập tay sau).
- **Bắt buộc**: rút `refreshBudgetItemSpent` từ `ExpenseController` (đang private) ra service dùng chung. KHÔNG copy logic (DRY).

### 4.3 Cảnh báo — CHỈ CHUÔNG, KHÔNG TẠO TICKET

`RenewalAlertScheduler`, cron `0 0 8 * * *` (8h sáng hằng ngày), theo mẫu `TicketAutoCloseScheduler`:

| Mốc | Hành động |
|---|---|
| `alert_days` (mặc định 30), 7, 1 ngày trước hạn | `notifyBell(ownerUsername, ...)` |
| Đã quá hạn | Chuông cho owner, **1 lần/tuần** (không mỗi ngày) |

`last_alert_date` đảm bảo mỗi mốc chỉ bắn 1 lần mỗi chu kỳ. Không đụng module ticket.

> Quyết định của user: **không tạo ticket tự động**. Lý do hợp lý — vài chục khoản gia hạn thì auto-ticket chỉ làm loãng hàng đợi ticket thật.

### 4.4 UI — trang `/renewals` "Gia hạn & Hợp đồng"

- Sidebar: mục mới, cùng cấp Công cụ dụng cụ. `/network` thêm card link sang (phân hệ Mạng giữ lại cho sơ đồ mạng sau này).
- `/assets/software-licenses` chuyển hướng sang `/renewals?type=PHAN_MEM` (link cũ không chết).
- Header 4 ô: Quá hạn (đỏ) / Sắp hết hạn dưới 30 ngày (vàng) / Chi ước tính tháng / Chi ước tính năm.
- Tab lọc theo `type`, sort mặc định `expiry_date` tăng dần — gấp nhất nằm trên cùng.
- Mỗi dòng: tên, vendor, loại, người phụ trách, ngày hết hạn + "còn N ngày", chi phí mỗi kỳ, nút **Đã gia hạn** / Sửa / Lịch sử.
- Quyền: giữ luật `SoftwareLicenseController` (xem = có phân hệ; sửa = ADMIN/IT/MANAGER). **Thêm**: người phụ trách được bấm "Đã gia hạn" cho khoản của mình dù không phải IT.

## 5. Phân đoạn triển khai

| Phase | Nội dung | Ghi chú |
|---|---|---|
| 1 | Migration cột + entity `RenewalHistory` + rút `RenewalService` | Nền, làm trước |
| 2 | Trang `/renewals` + CRUD + tab lọc + redirect trang cũ | Dùng được ngay |
| 3 | Nút "Đã gia hạn" + nối `ToolExpense` / `BudgetItem` | Rủi ro nhất (transaction + tiền) |
| 4 | `RenewalAlertScheduler` chuông + `last_alert_date` | ~60 dòng, không đụng ticket |
| 5 | `Asset.warrantyExpiry` + tô màu trang tài sản | Độc lập, chạy song song được |
| 6 (tùy chọn) | Đổi tên bảng `software_license` thành `renewal_item` | Làm sau cùng, migration riêng |

## 6. Rủi ro và giảm thiểu

| Rủi ro | Giảm thiểu |
|---|---|
| Chuông lặp mỗi ngày | `last_alert_date`, bắt buộc có ở Phase 4 |
| Ghi trùng chi phí (kế toán đã nhập tay bên `/expenses`) | Modal ghi rõ "sẽ tạo phiếu chi trong quỹ X"; cho bỏ trống quỹ |
| Migration hỏng dữ liệu license cũ | Cột mới nullable/có default; Phase 1 không xóa cột nào |
| Chu kỳ tháng gặp ngày 31 | Dùng `LocalDate.plusMonths()`, không tự tính tay |
| Owner nghỉ việc, không ai thấy chuông | Chỉ cho chọn `AppUser` active; trang có bộ lọc "chưa gán người phụ trách" |
| File `SoftwareLicense` phình quá 200 dòng | Tách entity/service/controller theo rule dưới 200 dòng mỗi file |

## 7. Tiêu chí thành công

- Không dịch vụ nào đứt vì quên gia hạn.
- Mở 1 trang thấy toàn bộ khoản sắp hết hạn trong 30 ngày tới.
- Trả lời được "năm nay tốn bao nhiêu tiền gói cước/license" từ `renewal_history`.
- Mỗi khoản có đúng 1 người chịu trách nhiệm.
- Không dòng nào thiếu `owner_username` sau 1 tháng vận hành.

## 8. Câu hỏi chưa giải quyết

- Đổi tên bảng `software_license` thành `renewal_item` có làm không? (Phase 6, tùy chọn — chưa chốt)
- Gói cước trả tự động hằng tháng (ví dụ Internet trừ tiền mỗi tháng) có cần bấm "Đã gia hạn" mỗi tháng, hay chỉ theo dõi ngày kết thúc hợp đồng? Tạm đề xuất dùng ONE_TIME + ngày kết thúc hợp đồng, thống nhất lại ở Phase 2.
- Có cần xuất Excel danh sách gia hạn cho kế toán không? (`ExcelService` đã có sẵn) — chưa hỏi.
