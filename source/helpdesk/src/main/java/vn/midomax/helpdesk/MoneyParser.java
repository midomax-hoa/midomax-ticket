package vn.midomax.helpdesk;

/**
 * Đọc số tiền người dùng nhập. Form cho gõ "12.500.000", "12,500,000 đ" hay
 * "12 500 000" nên chỉ giữ lại chữ số.
 *
 * Trước đây là hàm private trong ExpenseController; tách ra vì trang gia hạn cũng
 * nhận số tiền từ form và phải hiểu y hệt, không để hai nơi tự parse mỗi kiểu.
 */
public final class MoneyParser {

    private MoneyParser() {
    }

    /** Trả 0 khi để trống hoặc không đọc được — form tự validate phần "phải > 0". */
    public static long parse(String raw) {
        if (raw == null) return 0L;
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return 0L;
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
