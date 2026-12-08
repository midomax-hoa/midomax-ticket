package vn.midomax.helpdesk;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Trạng thái bảo hành của tài sản. Để ngoài {@link Asset} vì file entity đó đã quá
 * khổ; entity chỉ giữ cột và gọi sang đây.
 *
 * Bảo hành KHÔNG nằm trong bảng gia hạn (/renewals) — hết bảo hành thì không ai đi
 * "gia hạn", và 200 laptop sẽ làm danh sách gia hạn thành rác. Ranh giới: có trả tiền
 * định kỳ = khoản gia hạn; không = thuộc tính của tài sản.
 */
public final class AssetWarranty {

    /** Sắp hết bảo hành trong bao nhiêu ngày thì cảnh báo. */
    private static final int WARN_DAYS = 30;

    private AssetWarranty() {
    }

    /** NONE (không theo dõi) / EXPIRED / EXPIRING / OK — để tô màu trên trang tài sản. */
    public static String statusOf(LocalDate warrantyExpiry, LocalDate today) {
        if (warrantyExpiry == null) return "NONE";
        if (warrantyExpiry.isBefore(today)) return "EXPIRED";
        if (!warrantyExpiry.isAfter(today.plusDays(WARN_DAYS))) return "EXPIRING";
        return "OK";
    }

    /** Câu mô tả ngắn cho cột "Bảo hành". */
    public static String textOf(LocalDate warrantyExpiry, LocalDate today) {
        if (warrantyExpiry == null) return "";
        long days = ChronoUnit.DAYS.between(today, warrantyExpiry);
        if (days < 0) return "Hết bảo hành " + (-days) + " ngày";
        if (days == 0) return "Hết bảo hành hôm nay";
        return "Còn " + days + " ngày";
    }
}
