# Brainstorm: Ký online biên bản cấp/thu hồi máy qua ticket

**Date:** 2026-09-09 | **Status:** Approved (rev 2 — chốt PDF inline)

## Problem
Quy trình hiện tại: IT xuất biên bản bàn giao (.docx từ AssetHandoverService) → in → ký tay → scan → upload vào AssetDocument. Muốn ký online, đi qua ticket.

## Agreed Flow (chốt sau 3 vòng chỉnh)
1. **Công Cụ Dụng Cụ**: IT thêm/chọn máy → xuất biên bản cấp (HANDOVER) hoặc thu hồi (RECLAIM) — bước xuất đã có sẵn; biên bản lưu lại thành tài liệu **chờ ký**.
2. **Ticket**: IT tạo ticket thường + mục mới "Đính kèm biên bản" (chọn từ biên bản chờ ký), tag nhân viên làm reporter.
3. **Nhân viên** mở ticket → khối "Biên bản chờ ký": xem nội dung → **vẽ chữ ký canvas + bấm xác nhận**. Lưu 2 lớp: ảnh chữ ký + vết tài khoản (tên, email 365, thời điểm, IP).
4. **Trưởng phòng** (tùy chọn khi tạo, KHÔNG bắt buộc ký): chỉ bấm Xác nhận.
5. **Hoàn tất**: sinh **PDF có chữ ký** từ template HTML (openhtmltopdf), lưu về AssetDocument đúng chỗ bản scan hiện nay, ticket auto-Resolved. PDF hiện **inline ngay trong browser** (`Content-Disposition: inline`), nút Tải về riêng khi cần.

## Decisions
- Ký = vẽ canvas + vết xác nhận tài khoản (cả hai lớp)
- Không cần link public/token — chỉ đúng nhân viên đăng nhập mới ký được
- Chữ ký điện tử NỘI BỘ, không phải chữ ký số pháp lý (nếu cần pháp lý → tích hợp provider, không tự chế)
- 2 module giữ vai riêng: Asset quản lý máy + biên bản; Ticket là kênh giao việc + nơi ký
- **File ký chính thức = PDF** sinh từ template HTML bằng `openhtmltopdf` (Java thuần, không cần cài LibreOffice/Word). Một template HTML dùng chung cho: xem trước khi ký + xuất PDF sau khi ký (DRY)
- **.docx giữ song song** để in ký tay khi cần; không convert docx→PDF (tránh dependency hạ tầng)
- PDF xem inline trong browser, không bắt tải về; tải về là nút riêng

## Existing Code Leverage
- `AssetHandoverService` — sinh .docx theo mẫu công ty, biết nhúng ảnh (logo)
- `AssetDocument` (+Repository/Controller/FileController) — kho biên bản HANDOVER/RECLAIM gắn asset
- Ticket + mail + notification + phân quyền — có sẵn
- `ReporterIdentity` — danh tính người ký

## New Work
1. Trạng thái ký trên biên bản: bảng mới `asset_sign_request` (hoặc thêm cột vào asset_document): ticketId, assetDocumentId?, signerIdentity, managerIdentity (nullable), status (PENDING/SIGNED/CONFIRMED/DONE), signatureImagePath, signedAt, signedIp, confirmedAt
2. Form tạo ticket: mục chọn biên bản chờ ký
3. Chi tiết ticket: khối xem biên bản + canvas ký (signature_pad qua cdnjs hoặc canvas thuần)
4. Template HTML biên bản (theo mẫu công ty: logo, Times New Roman, bảng tài sản, cam kết) — dùng cho cả xem trước khi ký lẫn xuất PDF
5. Thêm dependency `com.openhtmltopdf:openhtmltopdf-pdfbox` + service HTML→PDF: nhúng ảnh chữ ký PNG vào ô ký + dòng vết "Ký điện tử bởi... lúc... IP..."
6. Endpoint xem PDF inline (`Content-Disposition: inline`) + nút tải về riêng (`attachment`)
7. Auto-resolve ticket khi ký xong (+ xác nhận trưởng phòng nếu có)

## Risks
- Ký mobile bằng ngón tay xấu chữ → chấp nhận, có lớp vết tài khoản bù
- Xem .docx trong browser không native → giải quyết triệt để: bản ký chính thức là PDF, xem inline native mọi browser
- Layout HTML→PDF có thể lệch nhẹ so với mẫu Word → chấp nhận, chỉnh CSS một lần; openhtmltopdf cần embed font Times New Roman (file .ttf trong resources) để tiếng Việt không lỗi
- Khớp identity 365 với người được tag → dùng ReporterIdentity như các luồng khác

## Success Criteria
- IT xuất biên bản → tạo ticket đính kèm → nhân viên ký online → file có chữ ký nằm trong hồ sơ máy, ticket Resolved
- User thường không liên quan không thấy gì thay đổi
