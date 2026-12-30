package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Ghi các dòng đọc từ file Excel công cụ dụng cụ vào hệ thống: tạo mới hoặc cập nhật theo mã kiểm kê.
 * Ô trống trong file không xoá dữ liệu đang có.
 */
@Service
public class AssetExcelImportService {

    public static final String DEFAULT_STATUS = "Đang sử dụng";

    /** duplicateCodes: mã xuất hiện nhiều dòng trong file (dòng sau ghi đè dòng trước). */
    public record Result(int rows, int created, int updated, int noCategory, Set<String> duplicateCodes) {
    }

    @Autowired private AssetRepository assetRepository;
    @Autowired private AssetCategoryRepository categoryRepository;
    @Autowired private AssetReclaimStatusService reclaimStatusService;

    @Transactional
    public Result importRows(List<ExcelService.AssetImportRow> rows, String actor) {
        Map<String, Long> categoryByName = new LinkedHashMap<>();
        for (AssetCategory c : categoryRepository.findAll()) {
            if (c.getName() != null) categoryByName.put(c.getName().trim().toLowerCase(), c.getId());
        }
        // Khớp theo mã đã chuẩn hoá để tài sản lỡ lưu "MDM--00527" / "MDM - 00203" được nhận đúng và sửa lại mã
        Map<String, Asset> byCode = new HashMap<>();
        for (Asset a : assetRepository.findAll()) {
            String key = AssetImportRules.normalizeCode(a.getInventoryCode());
            if (key == null) continue;
            if (!byCode.containsKey(key) || key.equals(a.getInventoryCode())) byCode.put(key, a);
        }

        Set<String> seen = new HashSet<>();
        Set<String> duplicates = new TreeSet<>();
        int created = 0, updated = 0, noCategory = 0;
        for (ExcelService.AssetImportRow row : rows) {
            if (!seen.add(row.inventoryCode)) duplicates.add(row.inventoryCode);
            Asset asset = byCode.get(row.inventoryCode);
            boolean isNew = asset == null;
            if (isNew) {
                asset = new Asset();
                asset.setCreatedBy(actor);
                asset.setCreatedAt(LocalDateTime.now());
                asset.setStatus(DEFAULT_STATUS);
                byCode.put(row.inventoryCode, asset);
            }
            String oldStatus = isNew ? null : asset.getStatus();
            String oldHolder = asset.getAssignedToName();
            asset.setInventoryCode(row.inventoryCode);

            if (!blank(row.categoryName)) {
                Long categoryId = categoryByName.get(row.categoryName.trim().toLowerCase());
                if (categoryId != null) asset.setCategoryId(categoryId);
                else noCategory++;
            }
            if (row.officeLocation != null) asset.setOfficeLocation(row.officeLocation);
            if (row.quantity != null) asset.setQuantity(row.quantity);
            if (row.assignedToName != null) asset.setAssignedToName(row.assignedToName);
            if (row.assignedToPosition != null) asset.setAssignedToPosition(row.assignedToPosition);
            if (row.assignedToDepartment != null) asset.setAssignedToDepartment(row.assignedToDepartment);
            if (row.assignedToLocation != null) asset.setAssignedToLocation(row.assignedToLocation);
            if (row.assetType != null) asset.setAssetType(row.assetType);
            if (row.manufacturer != null) asset.setManufacturer(row.manufacturer);
            if (row.model != null) asset.setModel(row.model);
            if (row.details != null) asset.setDetails(row.details);
            if (row.serialNumber != null) asset.setSerialNumber(row.serialNumber);
            if (row.purchaseDate != null) asset.setPurchaseDate(row.purchaseDate);
            // Trạng thái chỉ đổi khi file có ghi; trống thì giữ trạng thái hiện tại
            if (!blank(row.status)) asset.setStatus(row.status.trim());
            if (row.note != null) asset.setNote(row.note);
            if (row.lastInventoryDate != null) asset.setLastInventoryDate(row.lastInventoryDate);
            if (row.inventoryBy != null) asset.setInventoryBy(row.inventoryBy);
            if (row.inventoryCondition != null) asset.setInventoryCondition(row.inventoryCondition);
            asset.setUpdatedAt(LocalDateTime.now());

            assetRepository.save(asset);
            boolean usageChanged = !isNew && !(Objects.equals(oldStatus, asset.getStatus())
                    && Objects.equals(oldHolder, asset.getAssignedToName()));
            if (usageChanged || AssetReclaimStatusService.isReclaimed(asset.getStatus())) {
                reclaimStatusService.syncAfterSave(asset, oldStatus, actor);
            }
            if (isNew) created++; else updated++;
        }
        return new Result(rows.size(), created, updated, noCategory, duplicates);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
