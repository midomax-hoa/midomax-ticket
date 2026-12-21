package vn.midomax.helpdesk;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;

/**
 * Thiết bị kèm theo của một tài sản (chuột, bàn phím, sạc...): dòng "Thêm sản phẩm" để trống
 * mã kiểm kê. Không thành tài sản riêng, lưu JSON trong cột assets.accessories_json.
 */
final class AssetAccessories {

    /** Một thiết bị kèm theo — cùng các ô với dòng "Thêm sản phẩm" để mở lại form thấy y như lúc nhập. */
    record Item(String type, String manufacturer, String model, String serial, Integer quantity) {
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<Item>> LIST = new TypeReference<>() {
    };

    private AssetAccessories() {
    }

    static List<Item> parse(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return MAPPER.readValue(json, LIST);
        } catch (Exception e) {
            return List.of(); // dữ liệu hỏng thì coi như không có, không làm sập trang
        }
    }

    /** Danh sách rỗng -> null để cột để trống. */
    static String toJson(List<Item> items) {
        if (items == null || items.isEmpty()) return null;
        try {
            return MAPPER.writeValueAsString(items);
        } catch (Exception e) {
            throw new IllegalStateException("Không ghi được thiết bị kèm theo", e);
        }
    }
}
