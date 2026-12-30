package vn.midomax.helpdesk;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Chuyển tài sản sang trạng thái "Thu hồi" và giữ lịch sử sử dụng khớp với người giữ + trạng thái.
 * Tên người giữ cuối vẫn để trên tài sản để tải lại được biên bản khi cần.
 */
@Service
public class AssetReclaimStatusService {

    public static final String STATUS_RECLAIMED = "Thu hồi";
    public static final String STATUS_IN_USE = "Đang sử dụng";

    private final AssetRepository assetRepository;
    private final AssetUsageHistoryRepository historyRepository;

    public AssetReclaimStatusService(AssetRepository assetRepository, AssetUsageHistoryRepository historyRepository) {
        this.assetRepository = assetRepository;
        this.historyRepository = historyRepository;
    }

    public static boolean isReclaimed(String status) {
        return status != null && STATUS_RECLAIMED.equalsIgnoreCase(status.trim());
    }

    /** Gọi lại cho tài sản đã thu hồi (tải lại biên bản) thì không đổi gì. */
    @Transactional
    public void markReclaimed(List<Asset> assets, LocalDateTime when, String note) {
        for (Asset a : assets) {
            if (isReclaimed(a.getStatus())) continue;
            a.setStatus(STATUS_RECLAIMED);
            a.setUpdatedAt(LocalDateTime.now());
            assetRepository.save(a);
            closeUsage(a, when, note);
        }
    }

    /**
     * Gọi sau khi lưu tài sản từ form / Excel: vừa chuyển sang "Thu hồi" thì khép lượt đang mở, đổi người
     * thì khép người cũ và mở người mới, dùng lại sau khi đã trả máy thì mở lượt mới.
     */
    @Transactional
    public void syncAfterSave(Asset asset, String oldStatus, String actor) {
        if (isReclaimed(asset.getStatus())) {
            if (!isReclaimed(oldStatus)) closeUsage(asset, LocalDateTime.now(), STATUS_RECLAIMED);
            return;
        }
        AssetUsageHistory open = openUsage(asset);
        if (open != null) {
            if (sameHolder(open, asset)) return;
            close(open, LocalDateTime.now(), "Chuyển giao");
        } else if (!STATUS_IN_USE.equals(asset.getStatus())
                || historyRepository.findByAssetIdOrderByAssignedDateDesc(asset.getId()).isEmpty()) {
            return; // chưa có lịch sử thì lượt đầu được ghi khi mở xem hoặc khi thu hồi
        }
        if (hasHolder(asset)) {
            historyRepository.save(usageOf(asset, LocalDateTime.now(), "Bàn giao / Cấp phát tài sản", actor));
        }
    }

    /** Khép lượt của người đang giữ; lịch sử thiếu lượt đó thì ghi bù rồi mới khép, để không mất dấu người trả. */
    private void closeUsage(Asset asset, LocalDateTime when, String note) {
        AssetUsageHistory usage = openUsage(asset);
        if (usage != null && hasHolder(asset) && !sameHolder(usage, asset)) {
            close(usage, when, "Chuyển giao");
            usage = null;
        }
        if (usage == null) {
            if (!hasHolder(asset)) return;
            LocalDateTime since = asset.getHandoverDate() != null ? asset.getHandoverDate() : asset.getCreatedAt();
            usage = usageOf(asset, since != null ? since : when, "Bàn giao / Cấp phát tài sản (Ghi nhận bù)",
                    asset.getCreatedBy() != null ? asset.getCreatedBy() : "system");
        }
        close(usage, when, note);
    }

    private void close(AssetUsageHistory usage, LocalDateTime when, String note) {
        usage.setReturnedDate(when);
        usage.setNote(usage.getNote() == null || usage.getNote().isBlank() ? note : usage.getNote() + " | " + note);
        historyRepository.save(usage);
    }

    private AssetUsageHistory openUsage(Asset asset) {
        return historyRepository.findFirstByAssetIdAndReturnedDateIsNullOrderByAssignedDateDesc(asset.getId())
                .orElse(null);
    }

    private static AssetUsageHistory usageOf(Asset a, LocalDateTime since, String note, String actor) {
        return new AssetUsageHistory(a.getId(), a.getInventoryCode(), a.getAssignedToName(), a.getAssignedToPosition(),
                a.getAssignedToDepartment(), a.getAssignedToLocation(), since, note, actor);
    }

    private static boolean hasHolder(Asset a) {
        return a.getAssignedToName() != null && !a.getAssignedToName().isBlank();
    }

    private static boolean sameHolder(AssetUsageHistory usage, Asset asset) {
        return clean(usage.getAssignedToName()).equalsIgnoreCase(clean(asset.getAssignedToName()));
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }
}
