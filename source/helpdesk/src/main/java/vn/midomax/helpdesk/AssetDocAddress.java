package vn.midomax.helpdesk;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Địa chỉ in trên biên bản bàn giao / thu hồi: lấy ô "Địa điểm sử dụng" (bên nhận) của tài sản,
 * thiếu thì dùng địa chỉ văn phòng TP.HCM.
 */
final class AssetDocAddress {

    static final String DEFAULT = "VP TP.HCM – 183C Nguyễn Văn Đậu, Phường Bình Lợi Trung, TP.HCM";

    /** Chỉ ghi tắt tên thành phố ("HCM", "VP TP.HCM"...) thì chưa phải địa chỉ, coi như chưa nhập. */
    private static final String HCM_SHORTHAND = "(vp|vanphong)?(tp|thanhpho)?(hcm|hochiminh)";

    private AssetDocAddress() {
    }

    /** Địa chỉ của tài sản đầu tiên có nhập; không có thì trả địa chỉ mặc định. */
    static String of(List<Asset> assets) {
        for (Asset a : assets) {
            String place = a.getAssignedToLocation();
            if (place != null && !place.isBlank() && !isShorthand(place)) return place.trim();
        }
        return DEFAULT;
    }

    /** Biên bản chờ ký lưu trước khi có trường địa chỉ thì dùng địa chỉ mặc định. */
    static String orDefault(String address) {
        return address == null || address.isBlank() ? DEFAULT : address;
    }

    private static boolean isShorthand(String place) {
        String plain = Normalizer.normalize(place, Normalizer.Form.NFD).toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
        return plain.matches(HCM_SHORTHAND);
    }
}
