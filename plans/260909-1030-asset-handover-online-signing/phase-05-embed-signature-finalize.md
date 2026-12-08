# Phase 05 — Sinh PDF có chữ ký (openhtmltopdf) + lưu hồ sơ + auto-resolve

## Overview
- **Priority:** High | **Status:** pending | **Depends:** Phase 04
- Khi sign request DONE: render template HTML (phase 04) + ảnh chữ ký + dòng vết → xuất **PDF** bằng openhtmltopdf → lưu AssetDocument mới → resolve ticket. PDF xem **inline** trong browser, tải về là nút riêng.

## Files
- Sửa: `pom.xml` (thêm `com.openhtmltopdf:openhtmltopdf-pdfbox` — bản 1.0.10), `AssetSignController.java` (finalize + endpoint xem PDF)
- Tạo: `AssetSignPdfService.java` (render HTML→PDF), font `src/main/resources/fonts/times.ttf` (+ bold/italic nếu mẫu cần)
- Đọc: template `asset-handover-doc.html` (phase 04), `storage/StorageService.java`, `TicketService`

## Implementation
1. `AssetSignPdfService.renderSignedPdf(AssetSignRequest req)`:
   - Render template `asset-handover-doc.html` từ `payloadJson` bằng Thymeleaf (SpringTemplateEngine, chế độ render ra String) với biến bổ sung: ảnh chữ ký (data URI base64 PNG), dòng vết "Ký điện tử bởi {tên} lúc {dd/MM/yyyy HH:mm} (IP {ip})", dòng xác nhận trưởng phòng nếu có.
   - `PdfRendererBuilder.useFont(times.ttf, "Times New Roman")` — bắt buộc để tiếng Việt không lỗi; CSS trong template khai báo `font-family: 'Times New Roman'`, khổ A4 (`@page { size: A4; margin: 2cm }`).
2. Finalize khi status thành DONE (gọi từ endpoint sign/manager-confirm phase 04):
   - Sinh PDF → lưu qua StorageService → tạo `AssetDocument` mới (docType giữ nguyên, originalName hậu tố "-da-ky.pdf", note ghi vết ký) → set `signedDocumentId`.
   - Ticket: set status RESOLVED + fixNote "Đã ký biên bản điện tử" (qua TicketService để giữ side-effect mail/notification hiện có).
3. `GET /asset-sign/{id}/pdf`: trả PDF với `Content-Disposition: inline; filename="..."` + `Content-Type: application/pdf` → browser mở trực tiếp. Nút tải về dùng `?download=true` → `attachment`. Check quyền như preview.
4. Sau khi ký xong, khối biên bản trong ticket hiển thị link "Xem biên bản đã ký (PDF)" mở inline + nút tải về.
5. Biên bản docx gốc chưa ký: giữ nguyên trong hồ sơ (không xóa) — audit đủ cả trước/sau. KHÔNG sửa docx.

## Risks
- Font thiếu glyph tiếng Việt → dùng đúng file times.ttf đầy đủ Unicode, test chuỗi có dấu.
- Layout HTML→PDF lệch nhẹ so mẫu Word → chấp nhận, chỉnh CSS một lần; openhtmltopdf chỉ hỗ trợ CSS 2.1 + một phần CSS3 (không flexbox — dùng table layout).

## Todo
- [ ] Dependency openhtmltopdf + font times.ttf trong resources
- [ ] AssetSignPdfService render HTML→PDF (chữ ký + vết)
- [ ] Finalize: lưu AssetDocument + resolve ticket
- [ ] Endpoint PDF inline + download
- [ ] Compile + mở PDF trong browser kiểm tra tiếng Việt, chữ ký đúng ô Bên nhận

## Success Criteria
Ký xong thấy ngay PDF inline trong browser: chữ ký đúng ô Bên nhận, dòng vết đầy đủ, tiếng Việt không lỗi font; hồ sơ máy có cả docx gốc và PDF đã ký; ticket Resolved tự động.
