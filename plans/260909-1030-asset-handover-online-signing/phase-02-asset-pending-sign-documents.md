# Phase 02 — Asset: biên bản xuất ra thành "chờ ký"

## Overview
- **Priority:** High | **Status:** pending | **Depends:** Phase 01
- Khi IT xuất biên bản trong asset-management, thêm lựa chọn "Lưu chờ ký online" (bên cạnh download như cũ).

## Files
- Sửa: `AssetController.java` (endpoint xuất biên bản ~L294), `asset-management.html`
- Đọc: `AssetHandoverService.java`, `AssetDocumentService.java`, `storage/StorageService.java`

## Implementation
1. Endpoint xuất biên bản thêm param `saveForSigning=true` + `signerIdentity`/`signerName` (+ `managerIdentity` optional):
   - Sinh docx như cũ → lưu file qua StorageService → tạo `AssetDocument` (docType tương ứng, note "Chờ ký online") → tạo `AssetSignRequest` PENDING (chưa gắn ticket), kèm **payloadJson** = snapshot dữ liệu biên bản (danh sách asset, phụ kiện, người nhận, ngày...) serialize bằng Jackson.
   - Không có `saveForSigning` → giữ nguyên download.
2. UI asset-management: trong form xuất biên bản thêm checkbox "Lưu để ký online" + chọn nhân viên ký (danh sách user) + trưởng phòng (optional).
3. API `GET /api/asset-sign-requests?status=PENDING&unattached=true` — danh sách biên bản chờ ký chưa gắn ticket (cho phase 03 dùng).

## Todo
- [ ] Param saveForSigning + lưu AssetDocument + AssetSignRequest
- [ ] UI checkbox + chọn người ký
- [ ] API danh sách chờ ký
- [ ] Compile + thử xuất

## Success Criteria
Xuất biên bản với "Lưu để ký online" → thấy record PENDING, file nằm trong hồ sơ máy với note chờ ký.
