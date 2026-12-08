package vn.midomax.helpdesk;

/**
 * Loại khoản phải gia hạn. Lưu xuống DB dưới dạng chuỗi tên hằng (VARCHAR), không
 * dùng thứ tự — chèn thêm loại mới về sau sẽ không làm sai dữ liệu cũ.
 */
public enum RenewalType {

    MANG("Gói cước mạng"),
    DOMAIN_HOSTING("Tên miền / Hosting"),
    SSL_CLOUD("SSL / Cloud"),
    PHAN_MEM("Phần mềm"),
    BAO_TRI("Hợp đồng bảo trì");

    private final String label;

    RenewalType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Tên hằng để template dùng làm giá trị cho link lọc / option. */
    public String getCode() {
        return name();
    }

    /**
     * Đọc từ chuỗi (form gửi lên hoặc cột DB). Trả null nếu không hợp lệ — người gọi
     * tự quyết định báo lỗi hay dùng mặc định, ở đây không tự đoán thay.
     */
    public static RenewalType fromCode(String code) {
        if (code == null || code.isBlank()) return null;
        try {
            return RenewalType.valueOf(code.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Nhãn tiếng Việt của một mã bất kỳ; mã lạ thì trả lại chính nó để không mất thông tin. */
    public static String labelOf(String code) {
        RenewalType t = fromCode(code);
        return t == null ? (code == null ? "" : code) : t.getLabel();
    }
}
