# Phase 01 — Migration + entity + service nền

## Context Links

- Brainstorm: [../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md](../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md) mục 4.1
- Code standards: `docs/` + `.claude/rules/development-rules.md`

## Overview

- **Priority:** Cao nhất — mọi phase khác đứng trên nền này
- **Status:** ✅ code xong, chờ E2E trên browser
- Mở rộng schema `software_license`, tạo bảng `renewal_history`, rút logic ngân sách dùng chung ra service.

## Key Insights

- Dự án dùng **MySQL + Flyway** với `spring.jpa.hibernate.ddl-auto=validate`. Entity lệch schema dù 1 cột là app **không khởi động được**. Luôn viết migration trước, entity sau.
- Migration mới nhất là `V18__ky_online_bien_ban_tai_san.sql` → file mới là `V19__`.
- `ExpenseController.refreshBudgetItemSpent()` (dòng 447) đang `private`, tính tổng bằng cách quét toàn bộ `ToolExpense` của quỹ rồi lọc theo `budgetItemId`. Giữ nguyên thuật toán khi rút ra, chỉ đổi nơi đặt.

## Requirements

### Chức năng
- `software_license` có đủ cột: loại, chu kỳ, chi phí, người phụ trách, quỹ/hạng mục mặc định, số ngày nhắc, cờ active, mốc nhắc cuối.
- Bảng `renewal_history` lưu mỗi lần gia hạn.
- Dữ liệu license cũ không mất, vẫn hiển thị được sau migration.

### Phi chức năng
- Mọi cột mới nullable hoặc có DEFAULT → migration chạy được trên DB production đang có dữ liệu.
- Mỗi file Java dưới 200 dòng.

## Architecture

```
V19__gia_han_goi_cuoc_license.sql
   ├── ALTER TABLE software_license  (9 cột mới)
   └── CREATE TABLE renewal_history

SoftwareLicense.java   (entity, mở rộng)
RenewalType.java       (enum: MANG, DOMAIN_HOSTING, SSL_CLOUD, PHAN_MEM, BAO_TRI)
RenewalCycle.java      (enum: MONTHLY, QUARTERLY, YEARLY, ONE_TIME + plusTo(LocalDate))
RenewalHistory.java    (entity mới)
RenewalHistoryRepository.java
BudgetSpentService.java (rút từ ExpenseController)
```

## Related Code Files

### Tạo mới
- `src/main/resources/db/migration/V19__gia_han_goi_cuoc_license.sql`
- `src/main/java/vn/midomax/helpdesk/RenewalType.java`
- `src/main/java/vn/midomax/helpdesk/RenewalCycle.java`
- `src/main/java/vn/midomax/helpdesk/RenewalHistory.java`
- `src/main/java/vn/midomax/helpdesk/RenewalHistoryRepository.java`
- `src/main/java/vn/midomax/helpdesk/BudgetSpentService.java`

### Sửa
- `src/main/java/vn/midomax/helpdesk/SoftwareLicense.java` — thêm field + getter/setter + sửa `getStatus()`
- `src/main/java/vn/midomax/helpdesk/SoftwareLicenseRepository.java` — thêm query lọc theo type/active/expiry
- `src/main/java/vn/midomax/helpdesk/ExpenseController.java` — xóa `refreshBudgetItemSpent` private, inject `BudgetSpentService` và gọi qua nó

## Implementation Steps

1. **Viết `V19__gia_han_goi_cuoc_license.sql`:**
   ```sql
   ALTER TABLE `software_license`
     ADD COLUMN `type`            VARCHAR(30)  NOT NULL DEFAULT 'PHAN_MEM',
     ADD COLUMN `renew_cycle`     VARCHAR(20)  NOT NULL DEFAULT 'YEARLY',
     ADD COLUMN `cost_amount`     BIGINT       NOT NULL DEFAULT 0,
     ADD COLUMN `owner_username`  VARCHAR(150) NULL,
     ADD COLUMN `budget_item_id`  BIGINT       NULL,
     ADD COLUMN `default_fund_id` BIGINT       NULL,
     ADD COLUMN `alert_days`      INT          NOT NULL DEFAULT 30,
     ADD COLUMN `active`          TINYINT(1)   NOT NULL DEFAULT 1,
     ADD COLUMN `last_alert_date` DATE         NULL;

   CREATE INDEX `idx_software_license_expiry` ON `software_license` (`active`, `expiry_date`);

   CREATE TABLE `renewal_history` (
     `id`              BIGINT AUTO_INCREMENT PRIMARY KEY,
     `license_id`      BIGINT       NOT NULL,
     `renewed_at`      DATE         NOT NULL,
     `old_expiry`      DATE         NULL,
     `new_expiry`      DATE         NULL,
     `amount`          BIGINT       NOT NULL DEFAULT 0,
     `invoice_number`  VARCHAR(100) NULL,
     `tool_expense_id` BIGINT       NULL,
     `created_by`      VARCHAR(150) NULL,
     `created_at`      DATETIME     NULL,
     INDEX `idx_renewal_history_license` (`license_id`)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
   ```
   Dữ liệu cũ mặc định `type='PHAN_MEM'` — đúng bản chất bảng hiện tại.

2. **`RenewalType`** — enum + `getLabel()` tiếng Việt ("Gói cước mạng", "Tên miền / Hosting", "SSL / Cloud", "Phần mềm", "Bảo trì"). Lưu DB dạng `String`, KHÔNG dùng `@Enumerated(ORDINAL)`.

3. **`RenewalCycle`** — enum + `getLabel()` + phương thức duy nhất tính ngày:
   ```java
   public LocalDate nextFrom(LocalDate base) {
       return switch (this) {
           case MONTHLY   -> base.plusMonths(1);
           case QUARTERLY -> base.plusMonths(3);
           case YEARLY    -> base.plusYears(1);
           case ONE_TIME  -> base;   // không tự đẩy
       };
   }
   ```
   `plusMonths` tự kẹp ngày 31 → không tự tính tay.

4. **Mở rộng `SoftwareLicense`** — thêm 9 field khớp cột, getter/setter. Sửa `getStatus()` dùng `alertDays` thay hằng số 30:
   ```java
   if (Boolean.FALSE.equals(active)) return "INACTIVE";
   if (expiryDate != null && expiryDate.isBefore(today)) return "EXPIRED";
   if (expiryDate != null && !expiryDate.isAfter(today.plusDays(getAlertDays()))) return "EXPIRING";
   if (PHAN_MEM && getRemaining() < 0) return "OVER";
   return "OK";
   ```
   Thêm `getDaysLeft()` trả `Long` (null nếu `expiryDate` null) để template hiện "còn N ngày".
   **Nếu file vượt 200 dòng** → tách phần tính trạng thái sang `RenewalStatusCalculator`.

5. **`RenewalHistory` + repository** — `findByLicenseIdOrderByRenewedAtDesc(Long)`.

6. **`SoftwareLicenseRepository`** thêm:
   - `findByActiveTrueOrderByExpiryDateAsc()`
   - `findByActiveTrueAndTypeOrderByExpiryDateAsc(String type)`
   - `findByActiveTrueAndExpiryDateIsNotNull()` (cho scheduler Phase 4)

7. **`BudgetSpentService`** — class mới, `@Service`, chứa đúng logic của `refreshBudgetItemSpent` hiện tại:
   ```java
   public void refresh(Long fundId, Long budgetItemId) { ... }
   ```
   Inject `BudgetItemRepository` + `ToolExpenseRepository`.

8. **Sửa `ExpenseController`** — xóa method private, inject `BudgetSpentService`, đổi 3 chỗ gọi (`addExpense`, `editExpense`, và chỗ còn lại) thành `budgetSpentService.refresh(...)`. **Không đổi hành vi.**

9. Chạy `mvn -f source/helpdesk/pom.xml compile` rồi khởi động app để Flyway chạy và Hibernate `validate` xác nhận entity khớp schema.

## Todo List

- [ ] Viết `V19__gia_han_goi_cuoc_license.sql`
- [ ] `RenewalType` enum + label tiếng Việt
- [ ] `RenewalCycle` enum + `nextFrom()`
- [ ] Mở rộng `SoftwareLicense` (9 field + `getStatus()` + `getDaysLeft()`)
- [ ] `RenewalHistory` + `RenewalHistoryRepository`
- [ ] Thêm query vào `SoftwareLicenseRepository`
- [ ] `BudgetSpentService` (rút từ `ExpenseController`)
- [ ] Sửa `ExpenseController` gọi service mới
- [ ] `mvn compile` sạch
- [ ] Khởi động app: Flyway chạy + Hibernate validate pass
- [ ] Mở `/assets/software-licenses` xác nhận dữ liệu cũ còn nguyên

## Success Criteria

- App khởi động không lỗi validate.
- Trang license cũ hiển thị y như trước migration.
- Trang `/expenses` ghi chi + khấu trừ ngân sách hoạt động y như trước (không regression).
- Không file nào vượt 200 dòng.

## Risk Assessment

| Rủi ro | Giảm thiểu |
|---|---|
| `ddl-auto=validate` fail do entity lệch | Viết migration trước, đối chiếu từng cột với field |
| Rút `refreshBudgetItemSpent` làm hỏng trang chi phí | Copy nguyên logic, không "cải tiến"; test thủ công luồng thêm/sửa/xóa chi |
| `type` NOT NULL DEFAULT trên bảng đang có dữ liệu | DEFAULT `'PHAN_MEM'` đúng bản chất dữ liệu cũ |

## Security Considerations

- `owner_username` là FK mềm — không thêm FK cứng sang `app_user` (username có thể đổi). Khi hiển thị phải xử lý trường hợp user không còn tồn tại.
- Migration không chứa dữ liệu nhạy cảm.

## Next Steps

Phase 2 (trang `/renewals`) và Phase 4 (scheduler) đều mở khóa sau phase này.
