package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Biên bản giao nhận / thu hồi của MỘT tài sản (máy) — hiện khi bấm vào người dùng ở danh sách tài sản.
 * Một yêu cầu ký online (bản gốc + PDF đã ký) chỉ ra MỘT dòng, kèm trạng thái ký.
 */
@Service
public class AssetHandoverRecordService {

    /** signRequestId null = biên bản tải lên thủ công (không ký online). */
    public record Row(Long docId, String docType, String typeLabel, String person, String personEmail,
                      String statusCode, String statusLabel, Long signRequestId, Long ticketId,
                      String filePath, String originalName, boolean image, String docDateStr, String timeStr,
                      boolean signedPdfReady, String note, LocalDateTime sortTime) {
    }

    public static final String STATUS_UPLOADED = "UPLOADED";

    @Autowired private AssetDocumentRepository documentRepository;
    @Autowired private AssetSignRequestRepository signRequestRepository;

    @Transactional(readOnly = true)
    public List<Row> ofAsset(Long assetId) {
        List<AssetDocument> docs = documentRepository.findByAssetIdOrderByUploadedAtDesc(assetId).stream()
                .filter(d -> AssetDocument.TYPE_HANDOVER.equals(d.getDocType()) || AssetDocument.TYPE_RECLAIM.equals(d.getDocType()))
                .toList();
        if (docs.isEmpty()) return List.of();
        Map<Long, AssetDocument> docById = docs.stream().collect(Collectors.toMap(AssetDocument::getId, Function.identity()));
        List<Long> docIds = new ArrayList<>(docById.keySet());

        // Mỗi biên bản có thể là bản gốc hoặc PDF đã ký của một yêu cầu ký
        Map<Long, AssetSignRequest> signByDoc = new HashMap<>();
        for (AssetSignRequest sr : signRequestRepository.findByAssetDocumentIdInOrSignedDocumentIdIn(docIds, docIds)) {
            if (sr.getAssetDocumentId() != null) signByDoc.put(sr.getAssetDocumentId(), sr);
            if (sr.getSignedDocumentId() != null) signByDoc.put(sr.getSignedDocumentId(), sr);
        }

        Set<Long> seenSign = new HashSet<>();
        List<Row> rows = new ArrayList<>();
        for (AssetDocument d : docs) {
            AssetSignRequest sr = signByDoc.get(d.getId());
            AssetDocument anchor = d;
            if (sr != null) {
                if (!seenSign.add(sr.getId())) continue;
                AssetDocument orig = docById.get(sr.getAssetDocumentId());
                if (orig != null) anchor = orig;
            }
            rows.add(toRow(anchor, sr));
        }
        rows.sort(Comparator.comparing(Row::sortTime, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Row::docId, Comparator.reverseOrder()));
        return rows;
    }

    private Row toRow(AssetDocument d, AssetSignRequest sr) {
        String email = sr == null ? "" : nz(sr.getSignerIdentity());
        String person = sr != null && !nz(sr.getSignerName()).isBlank() ? sr.getSignerName().trim()
                : !email.isBlank() ? email : nz(d.getPersonName()).trim();
        LocalDateTime time = d.getUploadedAt() != null ? d.getUploadedAt() : sr == null ? null : sr.getCreatedAt();
        String timeStr = d.getUploadedAtStr().isEmpty() && sr != null ? sr.getCreatedAtStr() : d.getUploadedAtStr();
        boolean pdf = sr != null && sr.isDone() && sr.getSignedDocumentId() != null;
        return new Row(d.getId(), d.getDocType(), d.getTypeLabel(), person, email,
                sr == null ? STATUS_UPLOADED : sr.getStatus(), sr == null ? "Biên bản tải lên" : sr.getStatusLabel(),
                sr == null ? null : sr.getId(), sr == null ? null : sr.getTicketId(), d.getFilePath(),
                d.getOriginalName(), d.isImage(), d.getDocDateStr(), timeStr, pdf, nz(d.getNote()), time);
    }

    private static String nz(String s) { return s == null ? "" : s; }
}
