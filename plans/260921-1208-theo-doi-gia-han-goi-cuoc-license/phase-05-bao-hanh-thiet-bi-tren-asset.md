# Phase 05 — Bảo hành thiết bị trên Asset

## Context Links

- Brainstorm mục 4.1: [../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md](../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md)
- Phụ thuộc: **không** — chạy song song với Phase 1-4
- File liên quan: `Asset.java`, `AssetController.java`, `asset-management.html`

## Overview

- **Priority:** Thấp hơn 1-3, nhưng độc lập nên chen vào lúc nào cũng được
- **Status:** ✅ code xong, chờ E2E trên browser
- Thêm ngày hết bảo hành vào tài sản, tô màu cảnh báo. **Không đưa vào bảng gia hạn.**

## Key Insights

- `Asset` hiện chỉ có `purchaseDate`, **không có trường bảo hành nào**.
- Quyết định kiến trúc đã chốt: 200 laptop mà nhét vào bảng gia hạn = 200 dòng rác, mà hết bảo hành thì không ai đi "gia hạn" cả. Đây là **thuộc tính của tài sản**, không phải khoản phải trả tiền định kỳ.
- Hợp đồng bảo trì định kỳ **có trả tiền** (server, camera, máy lạnh) thì vào `/renewals` với `type=BAO_TRI` — ranh giới rõ: **có trả tiền định kỳ = khoản gia hạn; không = thuộc tính tài sản.**
- Migration mới nhất sau Phase 1 là `V19` → phase này dùng `V20`. Nếu làm trước Phase 1 thì dùng `V19` và Phase 1 đổi thành `V20`. **Thống nhất số trước khi viết.**

## Requirements

### Chức năng
- `Asset.warrantyExpiry` (LocalDate, nullable).
- Trang tài sản hiện cột "Hết bảo hành" + tô màu: quá hạn đỏ, còn dưới 30 ngày vàng.
- Form thêm/sửa tài sản có ô nhập ngày hết bảo hành.
- Lọc "sắp hết bảo hành" trên trang tài sản.

### Phi chức năng
- Không chuông, không scheduler — chỉ hiển thị. (Nếu sau này cần nhắc thì mở rộng sau, YAGNI.)
- Tài sản cũ `warranty_expiry = NULL` → cột hiện "—", không tô màu.

## Architecture

```
V20__bao_hanh_tai_san.sql
   └── ALTER TABLE assets ADD COLUMN warranty_expiry DATE NULL

Asset.java
   ├── + warrantyExpiry + getter/setter
   ├── + getWarrantyExpiryStr()   (theo mẫu fmt() đã có trong Asset)
   └── + getWarrantyStatus()      → NONE | EXPIRED | EXPIRING | OK

asset-management.html
   ├── cột "Hết bảo hành" + badge màu
   ├── ô nhập trong modal thêm/sửa
   └── nút lọc "Sắp hết bảo hành"
```

## Related Code Files

### Tạo mới
- `src/main/resources/db/migration/V20__bao_hanh_tai_san.sql`

### Sửa
- `src/main/java/vn/midomax/helpdesk/Asset.java`
- `src/main/java/vn/midomax/helpdesk/AssetController.java` — nhận param `warrantyExpiry` khi save; thêm filter
- `src/main/resources/templates/asset-management.html`

## Implementation Steps

1. **Chốt số migration** — kiểm tra `ls src/main/resources/db/migration` trước khi đặt tên. Không được trùng số với Phase 1.

2. **`V20__bao_hanh_tai_san.sql`:**
   ```sql
   -- Ngày hết bảo hành của tài sản. NULL = không theo dõi bảo hành.
   ALTER TABLE `assets` ADD COLUMN `warranty_expiry` DATE NULL;
   ```

3. **`Asset.java`** — thêm field + getter/setter. `Asset` đã có `D_FMT` và hàm `fmt(LocalDate)` ở cuối file (dòng ~194), tái dùng cho `getWarrantyExpiryStr()`.

   `getWarrantyStatus()`:
   ```java
   public String getWarrantyStatus() {
       if (warrantyExpiry == null) return "NONE";
       LocalDate today = LocalDate.now();
       if (warrantyExpiry.isBefore(today)) return "EXPIRED";
       if (!warrantyExpiry.isAfter(today.plusDays(30))) return "EXPIRING";
       return "OK";
   }
   ```
   **Kiểm tra độ dài `Asset.java` sau khi sửa** — nếu vượt 200 dòng thì tách phần format/trạng thái ra helper riêng.

4. **`AssetController`** — thêm `@RequestParam(required=false) String warrantyExpiry` vào endpoint save, parse an toàn (chuỗi rỗng → null, parse lỗi → báo lỗi chứ không nuốt).

5. **`asset-management.html`** — cột mới + badge theo `warrantyStatus`, ô nhập `type="date"` trong modal, nút lọc "Sắp hết bảo hành".

6. **Test thủ công:** tạo tài sản với ngày bảo hành quá khứ → đỏ; còn 15 ngày → vàng; còn 1 năm → bình thường; để trống → hiện "—".

## Todo List

- [ ] Chốt số migration (không trùng Phase 1)
- [ ] `V20__bao_hanh_tai_san.sql`
- [ ] `Asset.warrantyExpiry` + `getWarrantyExpiryStr()` + `getWarrantyStatus()`
- [ ] Kiểm tra `Asset.java` không vượt 200 dòng
- [ ] `AssetController` nhận + parse `warrantyExpiry`
- [ ] Cột + badge + ô nhập trong `asset-management.html`
- [ ] Nút lọc "Sắp hết bảo hành"
- [ ] `mvn compile` sạch + app khởi động (Hibernate validate)
- [ ] Test 4 ca hiển thị ở bước 6

## Success Criteria

- Mở trang tài sản thấy ngay máy nào sắp/đã hết bảo hành.
- Tài sản cũ không có dữ liệu bảo hành vẫn hiển thị bình thường, không lỗi.
- Không dòng bảo hành nào lọt vào `/renewals`.

## Risk Assessment

| Rủi ro | Giảm thiểu |
|---|---|
| Trùng số migration với Phase 1 → Flyway lỗi | Bước 1 kiểm tra trước khi đặt tên |
| `Asset.java` vượt 200 dòng | Tách helper format/trạng thái |
| Parse ngày lỗi khi form gửi chuỗi rỗng | Xử lý rỗng → null tường minh |
| `ddl-auto=validate` fail | Migration trước, entity sau |

## Security Considerations

- Không thêm dữ liệu nhạy cảm. Quyền xem/sửa tài sản giữ nguyên luật hiện có của `AssetController`.

## Next Steps

Không mở khóa phase nào. Sau khi xong, tính năng theo dõi hạn coi như đủ bộ.
