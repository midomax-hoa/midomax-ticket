package vn.midomax.helpdesk;

import java.util.regex.Pattern;

/**
 * Quy tắc đọc file Excel công cụ dụng cụ (sổ theo dõi tài sản nhập tay):
 * nhận diện cột theo tên tiêu đề, chuẩn hoá mã kiểm kê, bỏ dòng tiêu đề nhóm.
 */
final class AssetImportRules {

    private AssetImportRules() {
    }

    /** Mã kiểm kê hợp lệ sau chuẩn hoá: MDM-00001, CG-HN-CMP-1... */
    private static final Pattern CODE = Pattern.compile("[A-Z0-9]+(-[A-Z0-9]+)*-\\d+");

    /** "MDM--00527", "mdm - 00203" -> "MDM-00527", "MDM-00203". */
    static String normalizeCode(String raw) {
        if (raw == null) return null;
        return raw.trim().replaceAll("\\s*-+\\s*", "-").toUpperCase();
    }

    /** Dòng tiêu đề nhóm ("KHO HCM", "VP 188 TRẦN QUANG KHẢI"), "Column1"... không phải tài sản. */
    static boolean isAssetCode(String normalized) {
        return normalized != null && CODE.matcher(normalized).matches();
    }

    /**
     * Tên máy riêng ("Tên tài sản", "Tên thiết bị"): đưa vào Model nếu Model trống,
     * còn Model đã có thì ghép lên đầu Thông tin chi tiết.
     */
    static void applyAssetName(ExcelService.AssetImportRow item, String name) {
        if (name == null || name.isBlank()) return;
        String n = name.trim();
        if (item.model == null || item.model.isBlank()) {
            item.model = n;
        } else if (!n.equalsIgnoreCase(item.model.trim())) {
            item.details = (item.details == null || item.details.isBlank()) ? n : n + " — " + item.details.trim();
        }
    }

    /** Tên tiêu đề (đã viết thường) -> khoá cột; null = cột không dùng. Thứ tự kiểm tra quan trọng. */
    static String matchColumn(String h) {
        if (h == null || h.isEmpty()) return null;
        if (h.contains("mã kiểm kê") || h.contains("ma kiem ke") || h.contains("inventory code")
                || h.equals("mã ts") || h.equals("mã tài sản")) return "inventoryCode";
        if (h.contains("tên tài sản") || h.contains("ten tai san") || h.contains("tên thiết bị") || h.contains("ten thiet bi")
                || h.contains("tên ccdc") || h.contains("tên công cụ") || h.contains("asset name") || h.contains("device name")) return "assetName";
        // Nhóm kiểm kê đứng trước "tình trạng"/"người..." để không bị hiểu nhầm thành Trạng thái / Người dùng
        if (h.contains("ngày kiểm kê")) return "lastInventoryDate";
        if (h.contains("người kiểm kê")) return "inventoryBy";
        if (h.contains("khi kiểm kê") || h.contains("tình trạng ts")) return "inventoryCondition";
        if (h.contains("danh mục") || h.contains("category")) return "category";
        if (h.contains("địa điểm văn phòng") || h.contains("địa điểm vp") || h.contains("office")) return "officeLocation";
        if (h.contains("số lượng") || h.contains("quantity")) return "quantity";
        if (h.contains("người sử dụng") || h.contains("họ và tên") || h.contains("người dùng")
                || h.contains("tên nhân viên")) return "assignedToName";
        if (h.contains("chức vụ") || h.contains("position")) return "assignedToPosition";
        if (h.contains("bộ phận") || h.contains("department") || h.equals("phòng")) return "assignedToDepartment";
        if (h.contains("địa điểm sử dụng") || h.contains("location") || h.equals("địa điểm")
                || h.equals("chi nhánh")) return "assignedToLocation";
        if (h.contains("loại tài sản") || h.contains("asset type")) return "assetType";
        if (h.contains("nhà sản xuất") || h.contains("manufacturer")) return "manufacturer";
        if (h.contains("model")) return "model";
        if (h.contains("thông tin chi tiết") || h.contains("cấu hình") || h.contains("details")) return "details";
        if (h.contains("serial")) return "serialNumber";
        if (h.contains("ngày mua") || h.contains("purchase")) return "purchaseDate";
        if (h.contains("tình trạng") || h.contains("trạng thái") || h.contains("status")) return "status";
        if (h.contains("ghi chú") || h.contains("note")) return "note";
        return null;
    }
}
