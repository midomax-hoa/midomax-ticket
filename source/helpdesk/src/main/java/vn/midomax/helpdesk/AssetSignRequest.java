package vn.midomax.helpdesk;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Yêu cầu ký online một biên bản cấp/thu hồi tài sản.
 *
 * Vòng đời: PENDING (chờ nhân viên ký) → SIGNED (đã ký, chờ trưởng phòng
 * xác nhận nếu có) → DONE (hoàn tất, đã sinh file PDF ký).
 * Không có trưởng phòng thì ký xong chuyển thẳng DONE.
 *
 * Chữ ký là chữ ký điện tử NỘI BỘ (ảnh vẽ canvas + vết tài khoản đăng nhập),
 * không phải chữ ký số pháp lý.
 */
@Entity
@Table(name = "asset_sign_request")
public class AssetSignRequest {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SIGNED = "SIGNED";
    public static final String STATUS_DONE = "DONE";

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Biên bản gốc (.docx chưa ký) trong asset_documents. */
    @Column(name = "asset_document_id")
    private Long assetDocumentId;

    /** Ticket mang yêu cầu ký; null khi chưa gắn vào ticket nào. */
    @Column(name = "ticket_id")
    private Long ticketId;

    /** HANDOVER | RECLAIM — copy từ AssetDocument lúc tạo. */
    @Column(name = "doc_type", length = 20)
    private String docType = AssetDocument.TYPE_HANDOVER;

    /** Email/identity 365 của nhân viên phải ký. */
    @Column(name = "signer_identity", length = 200)
    private String signerIdentity;

    @Column(name = "signer_name", length = 200)
    private String signerName;

    /** Trưởng phòng xác nhận (tùy chọn) — chỉ bấm xác nhận, không ký. */
    @Column(name = "manager_identity", length = 200)
    private String managerIdentity;

    @Column(name = "status", length = 20)
    private String status = STATUS_PENDING;

    /** Chữ ký nhân viên dạng data URL (PNG base64) — cùng cách lưu với đơn nghỉ phép. */
    @Lob
    @Column(name = "signature_png", columnDefinition = "MEDIUMTEXT")
    private String signaturePng;

    @Column(name = "signed_at")
    private LocalDateTime signedAt;

    @Column(name = "signed_ip", length = 60)
    private String signedIp;

    @Column(name = "manager_confirmed_at")
    private LocalDateTime managerConfirmedAt;

    /** AssetDocument của file PDF ĐÃ ký (sinh khi DONE). */
    @Column(name = "signed_document_id")
    private Long signedDocumentId;

    /**
     * Snapshot JSON dữ liệu biên bản lúc xuất (tài sản, phụ kiện, người nhận...)
     * — nguồn render HTML xem trước và PDF sau khi ký, không lệch khi asset đổi.
     */
    @Lob
    @Column(name = "payload_json", columnDefinition = "LONGTEXT")
    private String payloadJson;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "created_by", length = 150)
    private String createdBy;

    public AssetSignRequest() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getAssetDocumentId() { return assetDocumentId; }
    public void setAssetDocumentId(Long assetDocumentId) { this.assetDocumentId = assetDocumentId; }

    public Long getTicketId() { return ticketId; }
    public void setTicketId(Long ticketId) { this.ticketId = ticketId; }

    public String getDocType() { return docType; }
    public void setDocType(String docType) { this.docType = docType; }

    public String getSignerIdentity() { return signerIdentity; }
    public void setSignerIdentity(String signerIdentity) { this.signerIdentity = signerIdentity; }

    public String getSignerName() { return signerName; }
    public void setSignerName(String signerName) { this.signerName = signerName; }

    public String getManagerIdentity() { return managerIdentity; }
    public void setManagerIdentity(String managerIdentity) { this.managerIdentity = managerIdentity; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getSignaturePng() { return signaturePng; }
    public void setSignaturePng(String signaturePng) { this.signaturePng = signaturePng; }

    public LocalDateTime getSignedAt() { return signedAt; }
    public void setSignedAt(LocalDateTime signedAt) { this.signedAt = signedAt; }

    public String getSignedIp() { return signedIp; }
    public void setSignedIp(String signedIp) { this.signedIp = signedIp; }

    public LocalDateTime getManagerConfirmedAt() { return managerConfirmedAt; }
    public void setManagerConfirmedAt(LocalDateTime managerConfirmedAt) { this.managerConfirmedAt = managerConfirmedAt; }

    public Long getSignedDocumentId() { return signedDocumentId; }
    public void setSignedDocumentId(Long signedDocumentId) { this.signedDocumentId = signedDocumentId; }

    public String getPayloadJson() { return payloadJson; }
    public void setPayloadJson(String payloadJson) { this.payloadJson = payloadJson; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    // ===== Tiện ích cho giao diện =====

    public boolean isPending() { return STATUS_PENDING.equals(status); }
    public boolean isSigned() { return STATUS_SIGNED.equals(status); }
    public boolean isDone() { return STATUS_DONE.equals(status); }

    public boolean hasManager() { return managerIdentity != null && !managerIdentity.isBlank(); }

    public String getTypeLabel() {
        return AssetDocument.TYPE_RECLAIM.equals(docType) ? "Biên bản thu hồi" : "Biên bản giao nhận";
    }

    public String getStatusLabel() {
        if (STATUS_DONE.equals(status)) return "Hoàn tất";
        if (STATUS_SIGNED.equals(status)) return "Đã ký, chờ xác nhận";
        return "Chờ ký";
    }

    public String getSignedAtStr() {
        return signedAt == null ? "" : signedAt.format(DT_FMT);
    }

    public String getCreatedAtStr() {
        return createdAt == null ? "" : createdAt.format(DT_FMT);
    }
}
