# Phase 04 — Scheduler chuông nhắc hạn

## Context Links

- Brainstorm mục 4.3: [../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md](../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md)
- Phụ thuộc: [phase-01-migration-entity-service-nen.md](phase-01-migration-entity-service-nen.md) (cần cột `last_alert_date`, `owner_username`, `alert_days`)
- Mẫu: `TicketAutoCloseScheduler.java`
- API chuông: `EmailService.notifyBell(recipient, title, message, type, linkUrl)` dòng 192

## Overview

- **Priority:** Trung bình — không có nó thì phải tự nhớ mở trang
- **Status:** ✅ code xong, chờ E2E trên browser
- File nhỏ, ~60-80 dòng. **KHÔNG tạo ticket tự động** (user đã chốt bỏ).

## Key Insights

- `TicketAutoCloseScheduler` bọc toàn bộ trong `try/catch` và in `System.err` — scheduler chết lặng thì không ai biết. Theo đúng pattern đó nhưng log rõ ràng hơn.
- `notifyBell()` nhận `recipient` là username hoặc email. Truyền `ownerUsername`.
- Không có owner → không ai nhận chuông. Phải xử lý: bỏ qua + log, và trang `/renewals` nên có bộ lọc "chưa gán người phụ trách" để phát hiện.
- **Chống lặp là bắt buộc**, không phải nice-to-have. Thiếu `last_alert_date` thì mỗi khoản bắn chuông mỗi ngày.

## Requirements

### Chức năng
- Cron `0 0 8 * * *` — 8h sáng hằng ngày.
- Mốc nhắc: `alert_days` (mặc định 30), 7, 1 ngày trước hạn → mỗi mốc bắn đúng 1 lần/chu kỳ.
- Quá hạn: chuông cho owner **1 lần/tuần**, không mỗi ngày.
- Chỉ xét khoản `active = true` và `expiry_date IS NOT NULL`.

### Phi chức năng
- Một khoản lỗi không được làm chết cả vòng lặp.
- File dưới 200 dòng.

## Architecture

```
RenewalAlertScheduler  @Scheduled(cron = "0 0 8 * * *")
  rows = repo.findByActiveTrueAndExpiryDateIsNotNull()
  for r in rows:
      try:
          if r.ownerUsername == null: log + continue
          daysLeft = DAYS.between(today, r.expiryDate)

          if daysLeft < 0:                       # quá hạn
              if lastAlert == null || lastAlert <= today-7:
                  bell(QUA_HAN); r.lastAlertDate = today
          else if daysLeft in {alertDays, 7, 1}: # đúng mốc
              if lastAlert != today:
                  bell(SAP_HET_HAN); r.lastAlertDate = today
          save nếu có đổi
      catch: log, đi tiếp
```

**Vì sao so `daysLeft in {…}` chứ không `<=`:** app có thể không chạy đúng 1 ngày nào đó (restart, deploy) → mốc bị trượt. Chấp nhận: mốc 30 và 7 cách nhau xa, trượt 1 mốc vẫn còn 2 mốc sau. Đổi sang `<=` sẽ bắn mỗi ngày từ mốc 30 trở đi — sai yêu cầu. Nếu muốn chắc hơn, dùng `daysLeft <= mốc && lastAlertDate` chưa qua mốc đó — nhưng **YAGNI, làm bản đơn giản trước**.

## Related Code Files

### Tạo mới
- `src/main/java/vn/midomax/helpdesk/RenewalAlertScheduler.java`

### Sửa
- `src/main/java/vn/midomax/helpdesk/RenewalController.java` — thêm filter `?unassigned=true` (lọc khoản chưa có owner)
- `src/main/resources/templates/renewals.html` — nút lọc "Chưa gán người phụ trách"

## Implementation Steps

1. **Xác nhận `@EnableScheduling` đã bật** — `TicketAutoCloseScheduler` đang chạy nên chắc là có, kiểm tra ở `HelpdeskApplication` hoặc `AppModule`/`WebConfig`. Không có thì thêm.

2. **`RenewalAlertScheduler`** — `@Component`, inject `SoftwareLicenseRepository` + `EmailService`. Cron `0 0 8 * * *`.

3. **Nội dung chuông:**
   - Sắp hết hạn: tiêu đề `Sắp hết hạn: {tên}`, nội dung `{tên} ({loại}) hết hạn ngày {dd/MM/yyyy}, còn {N} ngày. Chi phí gia hạn dự kiến: {tiền} đ.`
   - Quá hạn: tiêu đề `ĐÃ QUÁ HẠN: {tên}`, nội dung `{tên} đã hết hạn từ ngày {dd/MM/yyyy} ({N} ngày trước).`
   - `type = "RENEWAL_ALERT"`, `linkUrl = "/renewals?type={type}"`.

4. **Chống lặp** — cập nhật `lastAlertDate = today` mỗi lần bắn, chỉ `save()` khi thực sự có đổi (tránh ghi DB vô ích mỗi sáng cho mọi dòng).

5. **Xử lý owner null** — `System.err.println("[RENEWAL ALERT] Khoản {id} '{tên}' chưa gán người phụ trách, bỏ qua.")`, không crash.

6. **Bộ lọc "chưa gán người phụ trách"** trên `/renewals` — để IT thấy ngay khoản nào đang không ai nhận chuông.

7. **Test:** đổi tạm cron sang `0 */2 * * * *` (2 phút/lần) hoặc viết unit test cho phần tính mốc. Tạo dữ liệu thử:
   - 1 khoản còn đúng 30 ngày → có chuông
   - 1 khoản còn 29 ngày, `lastAlertDate` = hôm nay → không chuông lại
   - 1 khoản quá hạn 3 ngày, `lastAlertDate` = 2 ngày trước → không chuông
   - 1 khoản quá hạn 10 ngày, `lastAlertDate` = 8 ngày trước → có chuông
   - 1 khoản không có owner → không crash, có log
   - **Nhớ trả cron về `0 0 8 * * *` trước khi commit.**

## Todo List

- [ ] Xác nhận `@EnableScheduling` đã bật
- [ ] `RenewalAlertScheduler` + cron 8h sáng
- [ ] Nội dung chuông 2 loại (sắp hết hạn / quá hạn)
- [ ] Chống lặp bằng `last_alert_date`
- [ ] Xử lý owner null + log
- [ ] Bộ lọc "chưa gán người phụ trách" trên `/renewals`
- [ ] Chạy 5 ca test ở bước 7
- [ ] Trả cron về `0 0 8 * * *`
- [ ] `mvn compile` sạch

## Success Criteria

- Người phụ trách nhận chuông đúng 3 mốc trước hạn, mỗi mốc 1 lần.
- Khoản quá hạn nhắc 1 lần/tuần, không spam.
- Bấm "Đã gia hạn" (Phase 3) → `last_alert_date` reset → chu kỳ sau nhắc lại bình thường.
- Một khoản lỗi không làm chết scheduler.
- **Không có ticket nào được tạo tự động.**

## Risk Assessment

| Rủi ro | Giảm thiểu |
|---|---|
| Chuông spam mỗi ngày | `last_alert_date` — hạng mục bắt buộc, không được bỏ |
| App restart đúng 8h sáng → trượt mốc | Chấp nhận, còn 2 mốc sau; không over-engineer |
| Owner nghỉ việc → chuông vào hư không | Bộ lọc "chưa gán"; định kỳ IT rà |
| Quên trả cron về 8h sau khi test | Ghi vào todo list, kiểm tra ở bước review |
| Scheduler chạy 2 lần nếu deploy nhiều instance | Hiện tại chạy 1 instance — **ghi nhận, chưa xử lý**. Nếu sau này scale ngang thì cần shedlock. |

## Security Considerations

- Chuông chỉ gửi cho `ownerUsername` — không broadcast "ALL", tránh lộ chi phí hợp đồng cho toàn công ty.
- Nội dung chuông có số tiền → chỉ gửi đúng người phụ trách.

## Next Steps

Phase 5 độc lập, làm lúc nào cũng được. Phase 6 chỉ khi user chốt đổi tên bảng.
