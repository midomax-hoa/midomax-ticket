package vn.midomax.helpdesk;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Tính trạng thái và số ngày còn lại của một khoản phải gia hạn.
 * Tách khỏi entity để {@link SoftwareLicense} không phình quá 200 dòng, và để
 * trang danh sách với scheduler dùng chung đúng một bộ quy tắc.
 */
public final class RenewalStatusCalculator {

    private RenewalStatusCalculator() {
    }

    /**
     * INACTIVE (đã ngừng dùng) / EXPIRED (quá hạn) / EXPIRING (tới mốc nhắc) /
     * OVER (cấp quá số license đã mua) / OK. Dùng để tô màu và để lọc.
     */
    public static String statusOf(SoftwareLicense r, LocalDate today) {
        if (r == null) return "OK";
        if (!r.isActiveFlag()) return "INACTIVE";

        LocalDate expiry = r.getExpiryDate();
        if (expiry != null) {
            if (expiry.isBefore(today)) return "EXPIRED";
            if (!expiry.isAfter(today.plusDays(r.getAlertDays()))) return "EXPIRING";
        }
        // Cấp quá số đã mua chỉ có nghĩa với license phần mềm; gói cước mạng
        // hay tên miền không đếm số ghế nên bỏ qua.
        if (RenewalType.PHAN_MEM.name().equals(r.getType()) && r.getRemaining() < 0) return "OVER";
        return "OK";
    }

    /**
     * Số ngày còn lại tới hạn. Âm = đã quá hạn bấy nhiêu ngày.
     * Null khi khoản không có ngày hết hạn (mua đứt / vĩnh viễn).
     */
    public static Long daysLeft(LocalDate expiry, LocalDate today) {
        if (expiry == null) return null;
        return ChronoUnit.DAYS.between(today, expiry);
    }

    /** Câu mô tả ngắn cho cột "Hết hạn" trên bảng. */
    public static String daysLeftText(LocalDate expiry, LocalDate today) {
        Long days = daysLeft(expiry, today);
        if (days == null) return "Không thời hạn";
        if (days < 0) return "Quá hạn " + (-days) + " ngày";
        if (days == 0) return "Hết hạn hôm nay";
        return "Còn " + days + " ngày";
    }
}
