---
title: Theo dõi ngày gia hạn gói cước / license / hợp đồng
status: pending
created: 2026-09-21
mode: standard
blockedBy: []
blocks: []
---

# Plan: Theo dõi ngày gia hạn gói cước / license / hợp đồng

**Brainstorm (nguồn duy nhất):** [../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md](../reports/brainstorm-260921-1208-theo-doi-gia-han-goi-cuoc-license.md)

## Mục tiêu

Một trang duy nhất `/renewals` theo dõi mọi khoản có ngày hết hạn (gói cước mạng, domain/hosting/SSL/cloud, license phần mềm, hợp đồng bảo trì), có người phụ trách, chuông nhắc trước hạn, và nút "Đã gia hạn" tự đẩy ngày + ghi phiếu chi vào ngân sách.

## Ràng buộc đã chốt

- **KHÔNG tạo ticket tự động** — chỉ chuông `EmailService.notifyBell()`.
- **Mở rộng bảng `software_license`**, không tạo bảng gia hạn mới.
- Rút `refreshBudgetItemSpent` từ `ExpenseController` ra service dùng chung (DRY).
- Bảo hành thiết bị tách riêng sang `Asset.warranty_expiry`, không vào bảng gia hạn.
- Mỗi file code dưới 200 dòng.

## Bối cảnh kỹ thuật (đã xác minh)

- MySQL + **Flyway**, `spring.jpa.hibernate.ddl-auto=validate` → **mọi thay đổi schema bắt buộc có migration**, entity phải khớp tuyệt đối. Migration tiếp theo: `V19__`.
- Hạ tầng tái dùng: `EmailService.notifyBell()`, `Notification`, `TicketAutoCloseScheduler` (mẫu cron), `ToolExpense`, `BudgetItem.costType` giá trị "GIA HẠN", `ModuleAccessInterceptor`.
- `ExpenseController.refreshBudgetItemSpent()` hiện là `private`, dòng 447.

## Các phase

| # | Phase | Trạng thái | Phụ thuộc |
|---|---|---|---|
| 1 | [Migration + entity + service nền](phase-01-migration-entity-service-nen.md) | ✅ code xong (V19+V20 đã áp) | — |
| 2 | [Trang /renewals + CRUD + lọc theo loại](phase-02-trang-renewals-crud.md) | ✅ code xong | Phase 1 |
| 3 | [Nút "Đã gia hạn" + nối chi phí/ngân sách](phase-03-nut-da-gia-han-noi-chi-phi.md) | ✅ code xong | Phase 2 |
| 4 | [Scheduler chuông nhắc hạn](phase-04-scheduler-chuong-nhac-han.md) | ✅ code xong | Phase 1 |
| 5 | [Bảo hành thiết bị trên Asset](phase-05-bao-hanh-thiet-bi-tren-asset.md) | ✅ code xong (V21 đã áp) | — (độc lập) |
| 6 | [Đổi tên bảng (tùy chọn)](phase-06-doi-ten-bang-tuy-chon.md) | ⬜ optional — chưa chốt | Phase 1-5 xong |

## Trạng thái kiểm thử

| Hạng mục | Kết quả |
|---|---|
| `mvn compile` | ✅ BUILD SUCCESS |
| Flyway V19, V20, V21 | ✅ áp thành công, schema local ở v21 |
| Hibernate `ddl-auto=validate` | ✅ pass |
| Render template (MockMvc gọi thật vào view) | ✅ trang danh sách + 5 tab loại + trang lịch sử |
| Luồng "Đã gia hạn" → phiếu chi + ngân sách | ✅ `RenewalExpenseLinkTest` |
| Rollback khi quỹ khóa / hạng mục lệch quỹ | ✅ không đẩy ngày, không tạo phiếu chi |
| Phân quyền (xem / sửa / gia hạn / ghi phiếu chi) | ✅ 5 ca, kể cả owner đăng nhập bằng prefix |
| Luật ngày tháng + trạng thái + bảo hành | ✅ `RenewalAlertAndWarrantyTest` (18 ca) |
| **Tổng test mới** | **38/38 pass** |
| **E2E Playwright trên browser thật** | ❌ **CHƯA LÀM** — thiếu tài khoản có phân hệ trên DB local |

**Test cũ fail (4): không liên quan.** `AdminHomeTest` x2, `InvoiceLedgerTest`, `ItdBudgetImportTest` — đã dựng worktree ở HEAD sạch (`ccb9e57`) và chạy lại: **fail y hệt**, có sẵn từ trước.

**Còn chặn E2E browser:** cần tài khoản có phân hệ Mạng hoặc Công cụ dụng cụ trên DB local.
`admin` tồn tại nhưng mật khẩu trong DB không phải mặc định; `user`/`user123` đăng nhập được nhưng không có phân hệ nào.

Phase 5 chạy song song được với 1-4. Phase 4 chỉ cần Phase 1.

## Thứ tự khuyến nghị

`1 → 2 → 3 → 4` (nghiệp vụ chính), `5` chen vào bất kỳ lúc nào, `6` chỉ làm khi user chốt.

## Rủi ro chính

| Rủi ro | Phase | Giảm thiểu |
|---|---|---|
| `ddl-auto=validate` fail khi entity lệch migration | 1 | Viết migration trước, entity sau, khởi động app để validate |
| Chuông bắn lặp mỗi ngày | 4 | Cột `last_alert_date` |
| Ghi trùng chi phí với kế toán | 3 | Cho bỏ trống quỹ; modal ghi rõ sẽ tạo phiếu chi ở quỹ nào |
| Chu kỳ tháng gặp ngày 31 | 3 | `LocalDate.plusMonths()` |
| File vượt 200 dòng | 1-3 | Tách entity/service/controller ngay từ đầu |

## Định nghĩa hoàn thành

Tất cả Phase 1-5 xong, `mvn compile` sạch, test pass, và E2E Playwright chạy được luồng: tạo khoản gia hạn → thấy trên `/renewals` → bấm "Đã gia hạn" → ngày đẩy đúng + phiếu chi xuất hiện bên `/expenses`.
