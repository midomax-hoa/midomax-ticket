# Phase 03 — Nút "Đã gia hạn" + nối chi phí / ngân sách

## Context Links

- Brainstorm mục 4.2: [../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md](../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md)
- Phụ thuộc: [phase-02-trang-renewals-crud.md](phase-02-trang-renewals-crud.md)
- Mẫu ghi chi phí: `ExpenseController.addExpense()` dòng 329-377

## Overview

- **Priority:** Cao — đây là giá trị lớn nhất của tính năng
- **Status:** ✅ code xong, chờ E2E trên browser
- **Rủi ro cao nhất toàn plan** — động vào tiền và ngân sách thật.

## Key Insights

- `ToolExpense` **bắt buộc có `fundId`** (`@Column(nullable = false)`). Không chọn quỹ thì **không thể** tạo phiếu chi → phải cho phép bỏ qua bước này chứ không được ép.
- `addExpense()` upload ảnh hóa đơn qua `storageService.store(f)`, nhiều ảnh nối bằng dấu phẩy. Tái dùng đúng cách đó.
- `BudgetSpentService.refresh()` (Phase 1) tính lại tổng chi từ đầu, không cộng dồn → gọi sau khi save `ToolExpense` là đủ, gọi lặp cũng không sai.
- `RenewalCycle.ONE_TIME` không đẩy ngày → nút "Đã gia hạn" với loại này chỉ ghi lịch sử + chi phí, ngày hết hạn do người dùng tự nhập.

## Requirements

### Chức năng
- `POST /renewals/renew` — 1 thao tác làm trọn: đẩy ngày, ghi lịch sử, tạo phiếu chi, cập nhật ngân sách, reset `last_alert_date`.
- `GET /renewals/{id}/history` — xem lịch sử gia hạn của 1 khoản.
- Người phụ trách được bấm dù không phải ADMIN/IT/MANAGER.
- Bỏ trống quỹ → vẫn gia hạn + ghi lịch sử, chỉ không tạo phiếu chi.

### Phi chức năng
- Toàn bộ trong **một `@Transactional`** — lỗi giữa chừng không được để ngày đã đẩy mà chi phí chưa ghi.
- `RenewalService` dưới 200 dòng.

## Architecture

```
POST /renewals/renew
  └── RenewalService.renew(licenseId, form, username)   @Transactional
        1. load license, kiểm quyền (canRenew)
        2. base   = expiry >= hôm nay ? expiry : hôm nay
           newExp = form.newExpiry != null ? form.newExpiry : cycle.nextFrom(base)
        3. renewal_history: old_expiry, new_expiry, amount, invoice_number, created_by
        4. nếu fundId != null:
             ToolExpense(fundId, itemName, amount, budgetItemId,
                         category="Gia hạn", invoiceNumber, invoiceDate, invoicePath)
             → save → history.toolExpenseId = expense.id
             → budgetSpentService.refresh(fundId, budgetItemId)
        5. license.expiryDate = newExp; license.lastAlertDate = null; save
```

**Vì sao tính `base` như vậy:** gia hạn sớm (còn 10 ngày) thì cộng từ ngày hết hạn cũ để không mất 10 ngày đã trả tiền. Gia hạn muộn (quá hạn 5 ngày) thì cộng từ hôm nay, vì nhà cung cấp tính lại từ lúc kích hoạt.

## Related Code Files

### Tạo mới
- `src/main/java/vn/midomax/helpdesk/RenewalService.java`
- `src/main/java/vn/midomax/helpdesk/RenewalForm.java` (record/POJO gom tham số, tránh method 12 param)

### Sửa
- `src/main/java/vn/midomax/helpdesk/RenewalController.java` — thêm `renew()` + `history()`
- `src/main/resources/templates/fragments/renewal-modals.html` — modal "Đã gia hạn" + modal lịch sử
- `src/main/resources/templates/renewals.html` — bật nút "Đã gia hạn" + nút "Lịch sử"

## Implementation Steps

1. **`RenewalForm`** — gom: `licenseId`, `renewedAt`, `newExpiry` (cho sửa tay), `amount`, `fundId`, `budgetItemId`, `invoiceNumber`, `invoiceDate`, `note`, `invoiceFiles`.

2. **`RenewalService.renew()`** — `@Transactional`, theo đúng 5 bước trong Architecture. Kiểm tra:
   - License tồn tại, `active`.
   - `amount < 0` → lỗi.
   - `fundId != null` nhưng `amount <= 0` → lỗi ("muốn ghi phiếu chi thì phải có số tiền").
   - `fundId == null` → bỏ qua bước 4, KHÔNG báo lỗi.

3. **Upload ảnh hóa đơn** — copy cách của `addExpense()`: lặp `List<MultipartFile>`, `storageService.store(f)`, nối bằng `,`. Chỉ làm khi có tạo `ToolExpense`.

4. **`RenewalController.renew()`** — nhận form + `@RequestParam List<MultipartFile>`, gọi `canRenew()` (đã khai ở Phase 2), gọi service, flash message:
   - Có phiếu chi: `Đã gia hạn {tên} đến {ngày} và ghi phiếu chi {số tiền} vào quỹ {tên quỹ}.`
   - Không phiếu chi: `Đã gia hạn {tên} đến {ngày}. Chưa ghi phiếu chi (không chọn quỹ).`
   Bắt exception → flash `errorMessage`, redirect về `/renewals`.

5. **Modal "Đã gia hạn"** — prefill:
   - Ngày gia hạn = hôm nay
   - Số tiền = `costAmount`
   - Quỹ = `defaultFundId`, hạng mục = `budgetItemId`
   - Hiện sẵn dòng chữ **"Ngày hết hạn mới: {ngày tính được}"** (JS tính theo chu kỳ) + cho sửa tay.
   - Dòng cảnh báo rõ: **"Sẽ tạo phiếu chi trong quỹ {X}. Bỏ trống quỹ nếu kế toán đã nhập tay bên /expenses."**

6. **Modal lịch sử** — bảng `renewal_history` của khoản đó: ngày gia hạn, từ ngày → đến ngày, số tiền, số hóa đơn, người làm, link sang phiếu chi nếu có `toolExpenseId`.

7. **Test thủ công bắt buộc:**
   - Gia hạn sớm 1 khoản YEARLY → ngày mới = ngày cũ + 1 năm.
   - Gia hạn 1 khoản đã quá hạn → ngày mới = hôm nay + 1 năm.
   - Gia hạn MONTHLY với ngày hết hạn 31/01 → ra 28/02 (hoặc 29/02), không lỗi.
   - Gia hạn có chọn quỹ → mở `/expenses/fund/{id}` thấy phiếu chi, `spentAmount` của hạng mục tăng đúng.
   - Gia hạn không chọn quỹ → không có phiếu chi, lịch sử vẫn có dòng.
   - Đăng nhập bằng tài khoản là owner nhưng không phải IT → bấm được.
   - Đăng nhập bằng tài khoản không liên quan → bị chặn 403.

## Todo List

- [ ] `RenewalForm`
- [ ] `RenewalService.renew()` `@Transactional`
- [ ] Upload ảnh hóa đơn tái dùng `storageService`
- [ ] `RenewalController.renew()` + `history()`
- [ ] Modal "Đã gia hạn" có prefill + cảnh báo quỹ
- [ ] Modal lịch sử gia hạn
- [ ] Bật nút trong `renewals.html`
- [ ] `mvn compile` sạch
- [ ] Chạy hết 7 ca test thủ công ở bước 7
- [ ] Xác nhận `/expenses` không bị regression

## Success Criteria

- Bấm 1 nút → ngày đẩy đúng, lịch sử có dòng, phiếu chi xuất hiện bên `/expenses`, `BudgetItem.spentAmount` tăng đúng.
- Lỗi giữa chừng → rollback sạch, không có trạng thái nửa vời.
- Trả lời được "năm nay tốn bao nhiêu tiền gia hạn" bằng 1 query trên `renewal_history`.

## Risk Assessment

| Rủi ro | Giảm thiểu |
|---|---|
| Ghi trùng chi phí với kế toán | Cho bỏ trống quỹ; modal ghi rõ sẽ tạo phiếu chi ở quỹ nào |
| Ngày 31 gặp tháng 2 | `LocalDate.plusMonths()` — cấm tự tính tay |
| Transaction vỡ giữa chừng | Một `@Transactional` duy nhất bao trọn 5 bước |
| Bấm nhầm 2 lần → gia hạn 2 năm | Disable nút sau submit; sau này nếu cần thì thêm nút "Hủy lần gia hạn cuối" (**ngoài phạm vi**, YAGNI) |
| `ONE_TIME` bị đẩy ngày vô nghĩa | `nextFrom()` trả nguyên `base`; modal ép nhập tay ngày mới với loại này |

## Security Considerations

- `canRenew()` kiểm tra ở **server**, không dựa vào việc ẩn nút.
- File hóa đơn đi qua `storageService` như các luồng hiện có — không tự ghi đĩa.
- Không cho `fundId` tùy ý ghi vào quỹ bất kỳ nếu quỹ đó đã khóa: kiểm tra `ExpenseFund.active` trước khi tạo phiếu chi.

## Next Steps

Phase 4 (scheduler) — sau khi có nút này thì `last_alert_date` mới reset được đúng chu kỳ.
