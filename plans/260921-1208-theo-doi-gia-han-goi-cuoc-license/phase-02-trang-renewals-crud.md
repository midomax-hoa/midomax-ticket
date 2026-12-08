# Phase 02 — Trang /renewals + CRUD + lọc theo loại

## Context Links

- Brainstorm mục 4.4: [../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md](../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md)
- Phase 1 (bắt buộc xong trước): [phase-01-migration-entity-service-nen.md](phase-01-migration-entity-service-nen.md)
- Mẫu controller: `SoftwareLicenseController.java`
- Mẫu template: `software-licenses.html` (245 dòng), `fragments/sidebar.html`

## Overview

- **Priority:** Cao — sau phase này hệ thống đã dùng được
- **Status:** ✅ code xong, chờ E2E trên browser
- Trang gom mọi khoản phải gia hạn, lọc theo loại, CRUD đầy đủ.

## Key Insights

- `SoftwareLicenseController` đang ở `/assets/software-licenses` nên tự ăn phân hệ "Công cụ dụng cụ" qua `ModuleAccessInterceptor`. Đổi sang `/renewals` là **đổi phân hệ** → phải đăng ký `/renewals` trong ma trận phân hệ, nếu không interceptor chặn hết.
- Luật quyền hiện tại: xem = có phân hệ; sửa = ADMIN/IT/MANAGER (`canEdit()`).
- `software-licenses.html` đã có sẵn bảng + modal — tái dùng cấu trúc, đừng viết lại từ đầu.

## Requirements

### Chức năng
- `GET /renewals` — danh sách, sort `expiry_date` tăng dần, lọc `?type=`.
- `POST /renewals/save` — tạo/sửa, đủ field mới.
- `POST /renewals/delete` — xóa.
- `POST /renewals/toggle-active` — bật/tắt khoản (thay cho xóa khi ngừng dùng).
- `GET /assets/software-licenses` → redirect `/renewals?type=PHAN_MEM`.
- 4 ô thống kê: Quá hạn / Sắp hết hạn / Chi ước tính tháng / Chi ước tính năm.

### Phi chức năng
- Controller dưới 200 dòng → tách logic tính thống kê sang service.
- Dropdown người phụ trách chỉ liệt kê `AppUser` đang active.

## Architecture

```
RenewalController.java        (/renewals, CRUD, mỏng)
RenewalSummaryService.java    (đếm quá hạn/sắp hết hạn, tính chi ước tính tháng+năm)
renewals.html                 (bảng + tab lọc + modal thêm/sửa)
fragments/renewal-modals.html (modal tách riêng, theo mẫu expense-modals.html)
sidebar.html                  (+ mục "Gia hạn & Hợp đồng")
network.html                  (+ card link sang /renewals)
SoftwareLicenseController     (rút gọn còn redirect)
```

Chi ước tính: quy mọi khoản `active` về đơn vị tháng (`MONTHLY`=x1, `QUARTERLY`=/3, `YEARLY`=/12, `ONE_TIME`=0), cộng lại → chi/tháng; nhân 12 → chi/năm.

## Related Code Files

### Tạo mới
- `src/main/java/vn/midomax/helpdesk/RenewalController.java`
- `src/main/java/vn/midomax/helpdesk/RenewalSummaryService.java`
- `src/main/resources/templates/renewals.html`
- `src/main/resources/templates/fragments/renewal-modals.html`

### Sửa
- `src/main/java/vn/midomax/helpdesk/SoftwareLicenseController.java` — rút gọn còn redirect sang `/renewals?type=PHAN_MEM`
- `src/main/resources/templates/fragments/sidebar.html` — thêm mục menu
- `src/main/resources/templates/network.html` — thêm card link
- `src/main/java/vn/midomax/helpdesk/ModuleAccessService.java` — đăng ký phân hệ cho `/renewals`

## Implementation Steps

1. **Kiểm tra `ModuleAccessService` / `ModuleAccessInterceptor`** xem phân hệ khai báo ở đâu (hằng số, enum hay bảng `department_module_access`). Quyết định: `/renewals` dùng **chung phân hệ với `/assets`** (đơn giản nhất, không phải cấp lại quyền cho phòng ban) hay tạo phân hệ mới. **Mặc định: dùng chung phân hệ assets** — ai đang xem được license thì xem được trang mới, không ai mất quyền.

2. **`RenewalSummaryService`** — nhận `List<SoftwareLicense>`, trả object/record gồm `expiredCount`, `expiringCount`, `monthlyCost`, `yearlyCost`.

3. **`RenewalController`** — copy luật `canEdit()`/`assertCanEdit()` từ `SoftwareLicenseController`, **thêm**:
   ```java
   private boolean canRenew(Authentication auth, SoftwareLicense r) {
       return canEdit(auth)
           || (auth != null && auth.getName().equals(r.getOwnerUsername()));
   }
   ```
   (dùng thật ở Phase 3, khai báo sẵn ở đây).

   `list()` nhận `@RequestParam(required=false) String type`, nạp `rows`, `summary`, `types` (enum values), `activeType`, `users` (AppUser active để chọn owner), `funds`, `budgetItems`, `canEdit`, `activePage="renewals"`.

4. **`save()`** — nhận đủ param mới. Validate:
   - `name` bắt buộc.
   - `type` phải parse được về `RenewalType`, sai thì báo lỗi (đừng im lặng gán mặc định).
   - `alertDays` null hoặc < 0 → 30. Giá trị 0 hợp lệ (chỉ nhắc đúng ngày hết hạn).
   - `costAmount` parse bằng cùng cách `ExpenseController.parseMoney()` — **rút hàm đó ra dùng chung** nếu nó đang private (DRY), hoặc gọi lại qua service.
   - `purchasedQty`/`assignedQty` chỉ đọc khi `type=PHAN_MEM`.

5. **`renewals.html`** — dựng theo `software-licenses.html`:
   - 4 ô thống kê trên đầu.
   - Tab lọc: Tất cả + 5 loại, link `?type=...`.
   - Bảng: Tên | Vendor | Loại | Người phụ trách | Hết hạn (+ badge "còn N ngày" / "Quá hạn N ngày") | Chi phí/kỳ | Chu kỳ | Thao tác.
   - Tô màu dòng theo `getStatus()`: EXPIRED đỏ, EXPIRING vàng, INACTIVE xám.
   - Cột Đã mua / Đã cấp / Còn lại chỉ hiện khi `activeType == 'PHAN_MEM'`.
   - Nút "Đã gia hạn" render sẵn nhưng **disabled + tooltip "Phase 3"** cho tới khi Phase 3 xong (hoặc tạm ẩn — tùy người implement, miễn không để nút chết).

6. **`fragments/renewal-modals.html`** — modal thêm/sửa, theo mẫu `fragments/expense-modals.html`. Dropdown owner từ `users`, dropdown quỹ + hạng mục ngân sách (lọc `costType` ưu tiên "GIA HẠN" nhưng vẫn cho chọn hết).

7. **Sidebar** — thêm mục "Gia hạn & Hợp đồng" (icon lịch/đồng hồ), `activePage='renewals'`. Bỏ hoặc giữ mục license cũ tùy sidebar đang có gì — nếu có thì trỏ về `/renewals?type=PHAN_MEM`.

8. **`network.html`** — thay 1 trong các `placeholder-card` bằng card thật link sang `/renewals?type=MANG`.

9. **Rút gọn `SoftwareLicenseController`** — chỉ còn `@GetMapping` redirect. Xóa `save`/`delete` cũ (đã chuyển sang `RenewalController`), tránh 2 endpoint cùng ghi 1 bảng.

10. `mvn compile` + khởi động, kiểm tra thủ công.

## Todo List

- [ ] Xác định cách đăng ký phân hệ cho `/renewals`
- [ ] `RenewalSummaryService`
- [ ] `RenewalController` (list + save + delete + toggle-active)
- [ ] `renewals.html`
- [ ] `fragments/renewal-modals.html`
- [ ] Sidebar + card trong `network.html`
- [ ] Rút gọn `SoftwareLicenseController` còn redirect
- [ ] `mvn compile` sạch
- [ ] Thử tay: tạo 1 gói cước mạng, 1 domain, 1 license — lọc theo tab đúng
- [ ] Xác nhận link cũ `/assets/software-licenses` vẫn vào được

## Success Criteria

- Mở `/renewals` thấy mọi loại, sắp hết hạn nằm trên cùng.
- Lọc theo từng loại đúng.
- 4 ô thống kê khớp dữ liệu thật.
- Link cũ không chết.
- Người không có quyền sửa vẫn xem được, không thấy nút sửa.
- `RenewalController` dưới 200 dòng.

## Risk Assessment

| Rủi ro | Giảm thiểu |
|---|---|
| `/renewals` chưa đăng ký phân hệ → interceptor chặn hết, tưởng lỗi 403 vô lý | Làm bước 1 trước tiên, test bằng tài khoản non-admin |
| Trùng endpoint ghi `software_license` | Xóa hẳn save/delete ở controller cũ |
| Controller phình quá 200 dòng | Đẩy tính toán sang `RenewalSummaryService` ngay từ đầu |
| Template vỡ do copy nhầm từ file cũ | Copy có chọn lọc, kiểm tra Thymeleaf render trước khi làm tiếp |

## Security Considerations

- `assertCanEdit()` phải gọi ở **mọi** `@PostMapping`, không chỉ UI ẩn nút.
- Owner dropdown chỉ user active — không lộ danh sách user đã nghỉ.
- Không hiện thông tin nhạy cảm (mã license, mật khẩu tài khoản nhà mạng) ở cột `note` cho user không có quyền sửa. Nếu cần lưu credential thì **không lưu ở đây** — ngoài phạm vi phase này.

## Next Steps

Phase 3 bật nút "Đã gia hạn". Phase 4 (scheduler) không phụ thuộc phase này.

---

## Bổ sung sau code review Phase 1

- **Xóa cứng làm mồ côi lịch sử gia hạn.** `license_id` trong `renewal_history` là khóa mềm, không FK. `POST /renewals/delete` phải: nếu khoản đã có dòng trong `renewal_history` thì **chặn xóa và gợi ý tắt `active`** thay vì xóa. Chỉ cho xóa cứng khoản chưa từng gia hạn.
- **Smoke test 2 query `NULLS LAST`.** `findAllForRenewalList()` và `findByTypeForRenewalList()` viết ở Phase 1 nhưng chưa có caller nào nên chưa từng chạy thật. Phase 2 là lần đầu chúng chạy — kiểm tra kết quả sắp xếp có đúng (khoản không thời hạn nằm cuối) ngay khi dựng xong trang.
- **Chưa phân trang.** Danh sách trả toàn bộ. Chấp nhận được vì số khoản gia hạn của công ty ở mức vài chục; nếu vượt ~200 dòng thì thêm phân trang như đã làm ở `/work-reports` (commit `ccb9e57`).
- **Validate `alertDays`:** 0 là hợp lệ (chỉ nhắc đúng ngày hết hạn), chỉ chặn số âm.
