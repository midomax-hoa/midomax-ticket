# Phase 06 — Đổi tên bảng (TÙY CHỌN, chờ user chốt)

## Context Links

- Brainstorm mục 4.1 + mục 8 (câu hỏi chưa giải quyết): [../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md](../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md)
- Phụ thuộc: Phase 1-5 xong và chạy ổn định

## Overview

- **Priority:** Thấp nhất — thuần dọn dẹp tên gọi, **không thêm giá trị nghiệp vụ nào**
- **Status:** ⬜ optional — **CHƯA ĐƯỢC USER CHỐT, KHÔNG TỰ LÀM**
- Đổi `software_license` → `renewal_item`, `SoftwareLicense` → `RenewalItem`.

## Vì sao tách riêng

Sau Phase 1-5, bảng `software_license` chứa gói cước Internet, domain, SSL, hợp đồng bảo trì — tên bảng lệch hẳn nghĩa. Người đọc code 6 tháng sau sẽ bối rối.

**Nhưng:** đây là thay đổi thuần cosmetic, rủi ro không nhỏ (rename bảng + đổi tên class chạm mọi file liên quan), và **không sửa được bug nào, không thêm chức năng nào**. Vì vậy tách ra làm sau cùng, chỉ làm khi hệ thống đã chạy ổn.

**Phương án thay thế rẻ hơn:** giữ tên bảng, chỉ đổi tên class Java + comment, dùng `@Table(name = "software_license")`. Mất 15 phút, rủi ro gần bằng 0, giải quyết 80% vấn đề dễ đọc. **Khuyến nghị làm phương án này trước, chỉ rename bảng nếu user thực sự muốn sạch.**

## Requirements

- Không mất dữ liệu.
- Không có endpoint nào chết.
- App khởi động, Hibernate `validate` pass.

## Implementation Steps

### Phương án A — chỉ đổi tên class (KHUYẾN NGHỊ)

1. Rename `SoftwareLicense.java` → `RenewalItem.java`, giữ `@Table(name = "software_license")`.
2. Rename `SoftwareLicenseRepository` → `RenewalItemRepository`.
3. Cập nhật import ở `RenewalController`, `RenewalService`, `RenewalSummaryService`, `RenewalAlertScheduler`.
4. Sửa Javadoc đầu class cho khớp nghĩa mới.
5. `mvn compile` + khởi động.

### Phương án B — đổi cả tên bảng

1. `V21__doi_ten_bang_gia_han.sql`:
   ```sql
   RENAME TABLE `software_license` TO `renewal_item`;
   ```
   (MySQL `RENAME TABLE` giữ nguyên dữ liệu + index.)
2. Đổi `@Table(name = "renewal_item")` trong entity.
3. Kiểm tra `renewal_history.license_id` — **không có FK cứng** nên không vỡ, nhưng đổi tên cột thành `renewal_item_id` cho nhất quán thì cần thêm `ALTER TABLE ... CHANGE COLUMN`. **Cân nhắc bỏ qua** — đổi tên cột là thêm rủi ro cho 0 lợi ích.
4. Grep toàn repo tìm chuỗi `software_license` (native query, SQL thô trong `ExcelService`, script...) — **bắt buộc**, bỏ sót là vỡ lúc runtime chứ không phải lúc compile.
5. Làm tiếp bước 1-5 của Phương án A.
6. `mvn compile` + khởi động + test lại toàn bộ luồng `/renewals`.

## Todo List

- [ ] **Hỏi user chốt: làm Phương án A, B, hay bỏ qua hẳn**
- [ ] (Nếu B) Grep toàn repo chuỗi `software_license`
- [ ] (Nếu B) Viết migration rename
- [ ] Rename class + repository
- [ ] Cập nhật import mọi nơi
- [ ] Sửa Javadoc
- [ ] `mvn compile` sạch
- [ ] Khởi động app, Hibernate validate pass
- [ ] Test lại luồng `/renewals` đầy đủ (list, save, renew, history)

## Success Criteria

- Dữ liệu nguyên vẹn (đếm số dòng trước/sau).
- Mọi endpoint `/renewals` hoạt động y như trước.
- Không còn chỗ nào trong code gọi tên cũ.

## Risk Assessment

| Rủi ro | Giảm thiểu |
|---|---|
| Native query/SQL thô còn tên cũ → vỡ lúc runtime | Grep toàn repo, không tin compiler |
| Rename bảng trên production đang chạy | Backup DB trước; làm ngoài giờ |
| Đổi tên nhưng không thêm giá trị gì | Cân nhắc bỏ hẳn phase này — **hoàn toàn chấp nhận được** |

## Security Considerations

Không có. Thay đổi thuần cấu trúc tên.

## Next Steps

Hết plan. Sau khi xong (hoặc quyết định bỏ), chạy `/ck:journal` và cập nhật `docs/project-changelog.md`.
