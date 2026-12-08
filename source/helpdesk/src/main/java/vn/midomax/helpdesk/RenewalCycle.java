package vn.midomax.helpdesk;

import java.time.LocalDate;

/**
 * Chu kỳ gia hạn. Lưu DB dạng chuỗi tên hằng, giống {@link RenewalType}.
 */
public enum RenewalCycle {

    MONTHLY("Hàng tháng", 1),
    QUARTERLY("Hàng quý", 3),
    YEARLY("Hàng năm", 12),
    /** Mua đứt / hợp đồng không tự lặp — ngày hết hạn mới phải nhập tay. */
    ONE_TIME("Một lần", 0);

    private final String label;
    private final int months;

    RenewalCycle(String label, int months) {
        this.label = label;
        this.months = months;
    }

    public String getLabel() {
        return label;
    }

    public String getCode() {
        return name();
    }

    /** Số tháng của một kỳ; ONE_TIME trả 0. */
    public int getMonths() {
        return months;
    }

    /**
     * Ngày hết hạn tiếp theo tính từ một mốc. Dùng plusMonths để Java tự kẹp ngày
     * cuối tháng (31/01 + 1 tháng = 28/02), tự tính tay là sai.
     * ONE_TIME trả lại nguyên mốc vì không có kỳ kế tiếp.
     */
    public LocalDate nextFrom(LocalDate base) {
        if (base == null || months == 0) return base;
        return base.plusMonths(months);
    }

    public static RenewalCycle fromCode(String code) {
        if (code == null || code.isBlank()) return null;
        try {
            return RenewalCycle.valueOf(code.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static String labelOf(String code) {
        RenewalCycle c = fromCode(code);
        return c == null ? (code == null ? "" : code) : c.getLabel();
    }
}
