# Phase 01 — Entity + bảng trạng thái ký

## Overview
- **Priority:** High | **Status:** pending
- Bảng mới `asset_sign_request` theo dõi vòng đời ký của một biên bản.

## Files
- Tạo: `AssetSignRequest.java`, `AssetSignRequestRepository.java`

## Design
```java
@Entity @Table(name = "asset_sign_request")
public class AssetSignRequest {
    Long id;
    Long assetDocumentId;      // biên bản gốc (AssetDocument, file docx chưa ký)
    Long ticketId;             // ticket mang yêu cầu ký (null khi chưa gắn)
    String docType;            // HANDOVER | RECLAIM (copy từ AssetDocument)
    String signerIdentity;     // email/identity nhân viên phải ký
    String signerName;
    String managerIdentity;    // nullable — trưởng phòng xác nhận (tùy chọn)
    String status;             // PENDING -> SIGNED -> DONE (CONFIRMED nếu có manager)
    String signatureImagePath; // PNG chữ ký đã lưu qua StorageService
    LocalDateTime signedAt; String signedIp;
    LocalDateTime managerConfirmedAt;
    Long signedDocumentId;     // AssetDocument của file PDF ĐÃ ký (sinh ở phase 05)
    @Lob String payloadJson;   // snapshot dữ liệu biên bản lúc xuất (assets, phụ kiện, người nhận...) — nguồn render HTML xem trước + PDF sau ký
    LocalDateTime createdAt; String createdBy;
}
```
Repository: `findByTicketId`, `findByStatusOrderByCreatedAtDesc`, `findBySignerIdentityAndStatus`.

Trạng thái: `PENDING` (chờ nhân viên ký) → `SIGNED` (đã ký, chờ trưởng phòng nếu có, không có manager thì thẳng `DONE`) → `DONE`.

## Todo
- [ ] Entity + repository, ddl-auto tự tạo bảng (theo cách các entity khác trong dự án)
- [ ] Compile pass

## Success Criteria
Bảng tạo được, CRUD qua repository hoạt động.
