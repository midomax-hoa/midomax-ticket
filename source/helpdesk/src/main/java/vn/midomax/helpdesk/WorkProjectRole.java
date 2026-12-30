package vn.midomax.helpdesk;

import java.util.Locale;

/** Vai trò trong một dự án. Cả ba đều xem được mọi việc của dự án; khác nhau ở quyền sửa. */
public enum WorkProjectRole {

    PO("Product Owner"),
    SCRUM_MASTER("Scrum Master"),
    MEMBER("Thành viên");

    private final String label;

    WorkProjectRole(String label) {
        this.label = label;
    }

    public String getLabel() { return label; }

    /** Sửa / giao lại mọi việc của dự án, lập sprint, đặt lịch họp. */
    public boolean canManageWork() { return this != MEMBER; }

    /** Sửa điều lệ, thành viên; đổi tên, đóng dự án. */
    public boolean canConfigure() { return this == PO; }

    /** null nếu không phải vai trò hợp lệ. */
    static WorkProjectRole fromString(String raw) {
        if (raw == null) return null;
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
