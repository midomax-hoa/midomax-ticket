# Phase 04 — Ký trong chi tiết ticket

## Overview
- **Priority:** High | **Status:** pending | **Depends:** Phase 03
- Khối "Biên bản chờ ký" trong chi tiết ticket: xem file + canvas ký + xác nhận.

## Files
- Sửa: `fragments/ticket-modals.html` (hoặc trang chi tiết ticket đang dùng), controller mới `AssetSignController.java`
- Tạo: template `templates/asset-handover-doc.html` (dùng chung xem trước + PDF phase 05)
- Đọc: `AssetDocumentFileController.java` (serve file), `ReporterIdentity.java`

## Implementation
1. Chi tiết ticket: nếu ticket có sign request → khối hiển thị:
   - Nút "Xem biên bản": `GET /asset-sign/{id}/preview` render **template HTML biên bản** (Thymeleaf, theo mẫu công ty: logo, Times New Roman, bảng tài sản, cam kết) từ `payloadJson` — cùng template sẽ dùng xuất PDF ở phase 05. Chỉ signer/manager/IT xem được.
   - Nếu viewer = `signerIdentity` (so bằng ReporterIdentity) và status PENDING: canvas ký (signature_pad 4.x qua cdnjs, fallback canvas thuần) + nút "Ký & xác nhận".
   - Nếu viewer = `managerIdentity` và status SIGNED: nút "Xác nhận".
   - Người khác: chỉ thấy trạng thái (Chờ ký / Đã ký / Hoàn tất).
2. `POST /api/asset-sign/{id}/sign`: body = PNG base64 chữ ký.
   - Server validate: đúng signerIdentity, status PENDING, canvas không rỗng.
   - Lưu PNG qua StorageService → set status SIGNED (hoặc DONE nếu không có manager) + signedAt + signedIp (X-Forwarded-For fallback remoteAddr).
3. `POST /api/asset-sign/{id}/manager-confirm`: đúng managerIdentity, status SIGNED → managerConfirmedAt, status DONE.
4. Cả 2 endpoint xong đều gọi finalize (phase 05) khi status thành DONE.

## Security
- Mọi check quyền ở server, không tin client.
- Giới hạn kích thước ảnh chữ ký (~200KB), content-type PNG.

## Todo
- [ ] Khối UI trong chi tiết ticket theo 3 vai
- [ ] 2 endpoint sign/confirm + validate
- [ ] Compile + ký thử end-to-end tới trạng thái DONE

## Success Criteria
Nhân viên ký được trên desktop lẫn mobile; người không phải signer không thấy nút ký; vết signedAt/IP lưu đúng.
