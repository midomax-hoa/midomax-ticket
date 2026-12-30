package vn.midomax.helpdesk;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import vn.midomax.helpdesk.storage.StorageService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Nghiệp vụ ký online biên bản cấp/thu hồi tài sản.
 *
 * Khi IT xuất biên bản với lựa chọn "Lưu để ký online": file .docx gốc lưu vào
 * asset_documents (như bản scan), đồng thời tạo {@link AssetSignRequest} PENDING
 * kèm snapshot JSON dữ liệu biên bản — nguồn duy nhất để render HTML xem trước
 * và PDF sau khi ký, không lệch khi tài sản bị sửa sau đó.
 */
@Service
public class AssetSignService {

    /**
     * Snapshot nội dung biên bản tại thời điểm xuất. Trường đặt tên rõ để
     * template Thymeleaf đọc thẳng, Jackson serialize/deserialize record được.
     */
    public record Payload(String docType,
                          String docDate,               // dd/MM/yyyy
                          String giverName, String giverPosition, String giverDepartment,
                          String receiverName, String receiverPosition, String receiverDepartment,
                          String inventoryCode,
                          List<AssetHandoverService.DocRow> rows,
                          String address) {              // null ở biên bản lưu trước 30/12/2026
    }

    @Autowired
    private AssetSignRequestRepository signRequestRepository;

    @Autowired
    private AssetDocumentRepository documentRepository;

    @Autowired
    private AssetHandoverService handoverService;

    @Autowired
    private StorageService storageService;

    @Autowired
    private AssetSignPdfService pdfService;

    @Autowired
    private TicketService ticketService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Lưu biên bản chờ ký: file docx vào kho + AssetDocument + AssetSignRequest PENDING.
     *
     * @return sign request đã lưu, hoặc null nếu không lưu được file
     */
    public AssetSignRequest createPendingSign(List<Asset> assets,
                                              Map<Long, AssetCategory> categoryById,
                                              List<AssetHandoverService.Accessory> accessories,
                                              byte[] docxBytes,
                                              String docxFilename,
                                              String signerIdentity,
                                              String signerName,
                                              String managerIdentity,
                                              String actor) {
        Asset first = assets.get(0);

        String key = storageService.storePrivate(AssetDocumentService.STORAGE_FOLDER, docxBytes,
                ".docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        if (key == null) {
            return null;
        }

        AssetDocument doc = new AssetDocument();
        doc.setAssetId(first.getId());
        doc.setDocType(AssetDocument.TYPE_HANDOVER);
        doc.setFilePath(AssetDocumentService.URL_PREFIX
                + key.substring(AssetDocumentService.STORAGE_FOLDER.length() + 1));
        doc.setOriginalName(docxFilename);
        doc.setContentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        doc.setSizeBytes((long) docxBytes.length);
        doc.setDocDate(docDateOf(first));
        doc.setPersonName(first.getAssignedToName());
        doc.setNote("Chờ ký online");
        doc.setUploadedAt(LocalDateTime.now());
        doc.setUploadedBy(actor);
        documentRepository.save(doc);

        AssetSignRequest req = new AssetSignRequest();
        req.setAssetDocumentId(doc.getId());
        req.setDocType(AssetDocument.TYPE_HANDOVER);
        req.setSignerIdentity(clean(signerIdentity));
        req.setSignerName(clean(signerName));
        req.setManagerIdentity(clean(managerIdentity));
        req.setStatus(AssetSignRequest.STATUS_PENDING);
        req.setPayloadJson(toJson(buildPayload(assets, categoryById, accessories)));
        req.setCreatedAt(LocalDateTime.now());
        req.setCreatedBy(actor);
        return signRequestRepository.save(req);
    }

    /** Biên bản chờ ký chưa gắn ticket — cho form tạo ticket chọn. */
    public List<AssetSignRequest> listPendingUnattached() {
        return signRequestRepository.findByStatusAndTicketIdIsNullOrderByCreatedAtDesc(
                AssetSignRequest.STATUS_PENDING);
    }

    public List<AssetSignRequest> listOfTicket(Long ticketId) {
        return signRequestRepository.findByTicketId(ticketId);
    }

    public AssetSignRequest get(Long id) {
        return id == null ? null : signRequestRepository.findById(id).orElse(null);
    }

    public AssetSignRequest save(AssetSignRequest req) {
        return signRequestRepository.save(req);
    }

    /** Đọc snapshot; null nếu JSON hỏng (dữ liệu tay chỉnh trong DB). */
    public Payload payloadOf(AssetSignRequest req) {
        if (req == null || req.getPayloadJson() == null || req.getPayloadJson().isBlank()) return null;
        try {
            return objectMapper.readValue(req.getPayloadJson(), Payload.class);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Nhân viên ký: lưu chữ ký + vết thời điểm/IP. Không có trưởng phòng thì
     * hoàn tất luôn (sinh PDF, lưu hồ sơ, resolve ticket).
     */
    public void sign(AssetSignRequest req, String signaturePng, String ip) {
        req.setSignaturePng(signaturePng);
        req.setSignedAt(LocalDateTime.now());
        req.setSignedIp(ip);
        if (req.hasManager()) {
            req.setStatus(AssetSignRequest.STATUS_SIGNED);
            signRequestRepository.save(req);
        } else {
            req.setStatus(AssetSignRequest.STATUS_DONE);
            finalizeSigned(req);
        }
    }

    /** Trưởng phòng bấm xác nhận (không ký) → hoàn tất. */
    public void managerConfirm(AssetSignRequest req) {
        req.setManagerConfirmedAt(LocalDateTime.now());
        req.setStatus(AssetSignRequest.STATUS_DONE);
        finalizeSigned(req);
    }

    /**
     * Hoàn tất: sinh PDF có chữ ký từ snapshot, lưu vào hồ sơ máy (asset_documents),
     * resolve ticket qua TicketService để giữ side-effect mail/notification.
     * Biên bản docx gốc chưa ký giữ nguyên — audit đủ cả trước và sau.
     */
    private void finalizeSigned(AssetSignRequest req) {
        Payload payload = payloadOf(req);
        if (payload == null) {
            throw new IllegalStateException("Biên bản thiếu dữ liệu snapshot, không sinh được PDF.");
        }
        byte[] pdf;
        try {
            pdf = pdfService.renderSignedPdf(req, payload);
        } catch (Exception e) {
            throw new IllegalStateException("Không sinh được PDF biên bản đã ký.", e);
        }

        String key = storageService.storePrivate(AssetDocumentService.STORAGE_FOLDER, pdf,
                ".pdf", "application/pdf");
        if (key == null) {
            throw new IllegalStateException("Không lưu được PDF biên bản lên kho file.");
        }

        AssetDocument original = req.getAssetDocumentId() == null ? null
                : documentRepository.findById(req.getAssetDocumentId()).orElse(null);

        AssetDocument signedDoc = new AssetDocument();
        signedDoc.setAssetId(original != null ? original.getAssetId() : null);
        signedDoc.setDocType(req.getDocType());
        signedDoc.setFilePath(AssetDocumentService.URL_PREFIX
                + key.substring(AssetDocumentService.STORAGE_FOLDER.length() + 1));
        signedDoc.setOriginalName("BienBan-da-ky-" + req.getId() + ".pdf");
        signedDoc.setContentType("application/pdf");
        signedDoc.setSizeBytes((long) pdf.length);
        signedDoc.setDocDate(LocalDate.now());
        signedDoc.setPersonName(req.getSignerName());
        signedDoc.setNote(pdfService.signedLine(req));
        signedDoc.setUploadedAt(LocalDateTime.now());
        signedDoc.setUploadedBy(req.getSignerIdentity());
        documentRepository.save(signedDoc);

        req.setSignedDocumentId(signedDoc.getId());
        signRequestRepository.save(req);

        resolveTicket(req);
    }

    /** Ticket ký xong tự chuyển RESOLVED; lỗi resolve không được làm hỏng việc ký. */
    private void resolveTicket(AssetSignRequest req) {
        if (req.getTicketId() == null) return;
        try {
            Ticket existing = ticketService.getTicketById(req.getTicketId());
            if (existing == null || "RESOLVED".equalsIgnoreCase(existing.getStatus())) return;
            TicketBeforeUpdate before = TicketBeforeUpdate.of(existing);
            Ticket update = new Ticket();
            update.setTitle(existing.getTitle()); // updateTicket ghi đè title vô điều kiện
            update.setStatus("RESOLVED");
            update.setFixNote("Đã ký biên bản điện tử. " + pdfService.signedLine(req));
            ticketService.updateTicket(req.getTicketId(), update, before);
        } catch (Exception e) {
            // Ticket hỏng/không tồn tại thì biên bản ký vẫn hợp lệ, chỉ ghi log
            org.slf4j.LoggerFactory.getLogger(AssetSignService.class)
                    .warn("Ký xong nhưng không resolve được ticket {}: {}", req.getTicketId(), e.getMessage());
        }
    }

    private Payload buildPayload(List<Asset> assets, Map<Long, AssetCategory> categoryById,
                                 List<AssetHandoverService.Accessory> accessories) {
        Asset first = assets.get(0);
        LocalDate docDate = docDateOf(first);
        return new Payload(
                AssetDocument.TYPE_HANDOVER,
                String.format("%02d/%02d/%d", docDate.getDayOfMonth(), docDate.getMonthValue(), docDate.getYear()),
                first.getHandoverBy(), first.getHandoverByPosition(), first.getHandoverByDepartment(),
                first.getAssignedToName(), first.getAssignedToPosition(), first.getAssignedToDepartment(),
                first.getInventoryCode(),
                handoverService.buildRows(assets, categoryById, accessories),
                AssetDocAddress.of(assets));
    }

    private static LocalDate docDateOf(Asset first) {
        return first.getHandoverDate() != null ? first.getHandoverDate().toLocalDate() : LocalDate.now();
    }

    private String toJson(Payload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("Không serialize được snapshot biên bản.", e);
        }
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
