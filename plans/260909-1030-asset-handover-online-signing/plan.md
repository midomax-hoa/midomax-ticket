---
title: Ký online biên bản cấp/thu hồi máy qua ticket
status: in-review
created: 2026-09-09
mode: standard
blockedBy: []
blocks: []
---

# Plan: Ký online biên bản bàn giao công cụ dụng cụ qua ticket

**Brainstorm:** [../reports/brainstorm-260909-asset-handover-online-signing.md](../reports/brainstorm-260909-asset-handover-online-signing.md)

## Goal
IT xuất biên bản cấp/thu hồi máy trong Công Cụ Dụng Cụ → tạo ticket đính kèm biên bản, tag nhân viên → nhân viên xem + vẽ chữ ký online trong ticket → file biên bản có chữ ký lưu về hồ sơ máy (AssetDocument), ticket tự Resolved. Trưởng phòng xác nhận tùy chọn (không bắt ký).

## Phases

| # | Phase | File | Status |
|---|-------|------|--------|
| 1 | Entity + bảng trạng thái ký | [phase-01-sign-request-entity.md](phase-01-sign-request-entity.md) | done |
| 2 | Asset: biên bản xuất ra thành "chờ ký" | [phase-02-asset-pending-sign-documents.md](phase-02-asset-pending-sign-documents.md) | done |
| 3 | Ticket: đính kèm biên bản khi tạo | [phase-03-ticket-attach-handover-doc.md](phase-03-ticket-attach-handover-doc.md) | done |
| 4 | Ký trong chi tiết ticket (xem HTML + canvas + vết) | [phase-04-sign-ui-in-ticket.md](phase-04-sign-ui-in-ticket.md) | done |
| 5 | Sinh PDF có chữ ký (openhtmltopdf) + lưu hồ sơ + auto-resolve | [phase-05-embed-signature-finalize.md](phase-05-embed-signature-finalize.md) | done |
| 6 | Test + review | [phase-06-test-review.md](phase-06-test-review.md) | in-progress (unit test PDF pass; cần test end-to-end trên app chạy thật) |

## Ghi chú triển khai (2026-09-09)
- Tái dùng hạ tầng chữ ký sẵn có của đơn nghỉ phép: `signature-pad.js` (canvas), lưu chữ ký data URL PNG base64 MEDIUMTEXT, nhớ chữ ký ở `app_users.signature_png`, API `/attendance/signature/mine` để đổ sẵn.
- Migration Flyway `V18__ky_online_bien_ban_tai_san.sql` (ddl-auto=validate nên không dùng auto-create).
- Endpoint IT nằm dưới `/assets/sign/**` (kế thừa quyền phân hệ ASSETS); endpoint nhân viên `/asset-sign/**` tự kiểm danh tính từng request.
- Font Times New Roman (3 file .ttf) copy vào `resources/fonts/` để nhúng PDF.
- 4 test fail có sẵn từ trước, không liên quan: AdminHomeTest (widget dino-jump đã gỡ), InvoiceLedgerTest, ItdBudgetImportTest.

## Key Facts (đã xác minh)
- **Rev 2 (chốt 2026-09-09):** file ký chính thức là **PDF** sinh từ template HTML (Thymeleaf) bằng `com.openhtmltopdf:openhtmltopdf-pdfbox`; PDF xem **inline** trong browser, tải về là nút riêng. `.docx` giữ song song để in ký tay. KHÔNG nhúng chữ ký vào docx nữa.
- `asset_sign_request` lưu **snapshot JSON** dữ liệu biên bản lúc xuất → HTML xem trước + PDF sau ký render từ cùng snapshot (DRY, không lệch khi asset đổi sau này).
- openhtmltopdf cần embed font Times New Roman `.ttf` (đặt trong resources) để tiếng Việt hiển thị đúng.
- `AssetHandoverService` sinh .docx mẫu công ty bằng POI XWPF — giữ nguyên cho luồng in.
- `AssetDocument` + Repository + Controller (`/upload`, `/{assetId}`, `/delete/{id}`) + FileController là kho biên bản HANDOVER/RECLAIM.
- `AssetController` có sẵn endpoint xuất biên bản (handoverBy/handoverDate... ~L294) — hiện chỉ download, chưa lưu.
- `TicketController` `/ticket/create` (L193); `ReporterIdentity` khớp danh tính 365.
- Chi tiết ticket render qua `fragments/ticket-modals`.

## Constraints
- Chữ ký điện tử NỘI BỘ (không phải chữ ký số pháp lý).
- Chỉ nhân viên được tag (so bằng ReporterIdentity) mới thấy nút ký; trưởng phòng chỉ bấm Xác nhận.
- Không phá luồng upload bản scan hiện tại — ký online là đường bổ sung.

## Success Criteria
- Luồng end-to-end chạy: xuất biên bản → ticket → ký → file có chữ ký trong hồ sơ máy → ticket Resolved.
- File PDF ký xong hiện inline trong browser, có ảnh chữ ký đúng ô + dòng vết "Ký điện tử bởi … lúc … (IP …)", tiếng Việt đúng font.
- Compile pass, không regression trang asset-management và ticket.
