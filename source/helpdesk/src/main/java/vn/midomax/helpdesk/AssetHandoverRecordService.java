package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Gom biên bản giao nhận / thu hồi của mọi tài sản thành danh sách để xem theo người.
 * Một yêu cầu ký (gốc + PDF đã ký) chỉ ra MỘT dòng.
 */
@Service
public class AssetHandoverRecordService {

    public static final String STATUS_UPLOADED = "UPLOADED";
    public static final int PAGE_SIZE = 50;

    @Autowired private AssetDocumentRepository documentRepository;
    @Autowired private AssetSignRequestRepository signRequestRepository;
    @Autowired private AssetRepository assetRepository;

    /** Một dòng hiển thị. signRequestId null = biên bản tải lên thủ công. */
    public record Row(Long docId, String docType, String typeLabel, String assetLabel, String assetCode,
                      String person, String personEmail, String statusCode, String statusLabel,
                      Long signRequestId, Long ticketId, String filePath, String originalName,
                      String docDateStr, String timeStr, boolean signedPdfReady, String searchKey,
                      LocalDateTime sortTime) {
        public boolean reclaim() { return AssetDocument.TYPE_RECLAIM.equals(docType); }
    }

    /** Một người trong cột tóm tắt. */
    public record PersonSummary(String name, int handover, int reclaim) { }

    public record Result(List<Row> rows, int total, int page, int totalPages, List<PersonSummary> people) { }

    @Transactional(readOnly = true)
    public Result search(String q, String type, String status, int page) {
        List<Row> all = buildAllRows();
        List<PersonSummary> people = summarize(all);

        String key = fold(q);
        List<Row> filtered = all.stream()
                .filter(r -> isAll(type) || r.docType().equals(type))
                .filter(r -> isAll(status) || r.statusCode().equals(status))
                .filter(r -> key.isEmpty() || r.searchKey().contains(key))
                .toList();

        int totalPages = Math.max(1, (int) Math.ceil(filtered.size() / (double) PAGE_SIZE));
        int p = Math.min(Math.max(page, 1), totalPages);
        int from = (p - 1) * PAGE_SIZE;
        List<Row> slice = filtered.subList(Math.min(from, filtered.size()), Math.min(from + PAGE_SIZE, filtered.size()));
        return new Result(slice, filtered.size(), p, totalPages, people);
    }

    private List<Row> buildAllRows() {
        List<AssetDocument> docs = documentRepository.findByDocTypeIn(
                List.of(AssetDocument.TYPE_HANDOVER, AssetDocument.TYPE_RECLAIM));
        if (docs.isEmpty()) return List.of();
        Map<Long, AssetDocument> docById = docs.stream().collect(Collectors.toMap(AssetDocument::getId, Function.identity()));
        List<Long> docIds = new ArrayList<>(docById.keySet());

        // Mỗi biên bản có thể là bản gốc hoặc PDF đã ký của một yêu cầu ký
        Map<Long, AssetSignRequest> signByDoc = new HashMap<>();
        for (AssetSignRequest sr : signRequestRepository.findByAssetDocumentIdInOrSignedDocumentIdIn(docIds, docIds)) {
            if (sr.getAssetDocumentId() != null) signByDoc.put(sr.getAssetDocumentId(), sr);
            if (sr.getSignedDocumentId() != null) signByDoc.put(sr.getSignedDocumentId(), sr);
        }

        List<Long> assetIds = docs.stream().map(AssetDocument::getAssetId).filter(Objects::nonNull).distinct().toList();
        Map<Long, Asset> assets = assetRepository.findAllById(assetIds).stream()
                .collect(Collectors.toMap(Asset::getId, Function.identity()));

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
            rows.add(toRow(anchor, sr, assets.get(anchor.getAssetId())));
        }
        rows.sort(Comparator.comparing(Row::sortTime, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Row::docId, Comparator.reverseOrder()));
        return rows;
    }

    private Row toRow(AssetDocument d, AssetSignRequest sr, Asset a) {
        String label = a == null ? "Tài sản đã xóa" : assetLabel(a);
        String code = a == null || a.getInventoryCode() == null ? "" : a.getInventoryCode();
        String email = sr == null ? "" : nz(sr.getSignerIdentity());
        String person = sr != null && !nz(sr.getSignerName()).isBlank() ? sr.getSignerName().trim()
                : !email.isBlank() ? email : nz(d.getPersonName()).trim();
        String statusCode = sr == null ? STATUS_UPLOADED : sr.getStatus();
        String statusLabel = sr == null ? "Biên bản tải lên" : sr.getStatusLabel();
        LocalDateTime time = d.getUploadedAt() != null ? d.getUploadedAt() : sr == null ? null : sr.getCreatedAt();
        String timeStr = d.getUploadedAtStr().isEmpty() && sr != null ? sr.getCreatedAtStr() : d.getUploadedAtStr();
        boolean pdf = sr != null && sr.isDone() && sr.getSignedDocumentId() != null;
        String search = fold(person + " " + email + " " + label + " " + code + " " + nz(d.getPersonName()));
        return new Row(d.getId(), d.getDocType(), d.getTypeLabel(), label, code, person, email, statusCode, statusLabel,
                sr == null ? null : sr.getId(), sr == null ? null : sr.getTicketId(), d.getFilePath(),
                d.getOriginalName(), d.getDocDateStr(), timeStr, pdf, search, time);
    }

    private List<PersonSummary> summarize(List<Row> rows) {
        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, String> names = new HashMap<>();
        for (Row r : rows) {
            if (r.person().isBlank()) continue;
            String k = fold(r.person());
            names.putIfAbsent(k, r.person());
            counts.computeIfAbsent(k, x -> new int[2])[r.reclaim() ? 1 : 0]++;
        }
        return counts.entrySet().stream()
                .map(e -> new PersonSummary(names.get(e.getKey()), e.getValue()[0], e.getValue()[1]))
                .sorted(Comparator.comparing(PersonSummary::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static String assetLabel(Asset a) {
        String s = Arrays.asList(a.getAssetType(), a.getManufacturer(), a.getModel()).stream()
                .filter(x -> x != null && !x.isBlank()).collect(Collectors.joining(" "));
        return s.isBlank() ? "Tài sản #" + a.getId() : s;
    }

    private static boolean isAll(String v) { return v == null || v.isBlank() || "ALL".equalsIgnoreCase(v); }

    private static String nz(String s) { return s == null ? "" : s; }

    /** Bỏ dấu tiếng Việt + hạ chữ thường để tìm không phân biệt dấu. */
    static String fold(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT).trim();
    }
}
