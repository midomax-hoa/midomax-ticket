package vn.midomax.helpdesk.tet;

import java.util.Map;
import java.util.Set;

/** Lời chúc theo giai đoạn và theo nhóm trang. Toàn bộ là hằng số, được phép đưa thẳng vào CSS. */
final class TetStageTexts {

    private static final Set<String> ASSET_PAGES = Set.of("tools", "licenses", "software-licenses");
    private static final Set<String> ATTENDANCE_PAGES = Set.of("checkin", "my-attendance", "attendance",
            "timesheet", "leave-requests", "gps-locations", "gps-perms");

    /** Trang có tiêu đề dài hoặc nút giữa đầu trang: không treo chùm đèn vì sẽ chạm chữ. */
    private static final Set<String> CROWDED_HEADER_PAGES = Set.of("renewals", "licenses", "software-licenses",
            "reconcile", "leave-requests", "gps-perms");

    private static final String DEFAULT_LANTERN = "phuc";

    /** Chữ trên đèn lồng của từng mục menu, chỉ dùng sáu chữ: Phúc, Lộc, Thọ, Tài, Phú, Quý; các mục cạnh nhau khác chữ.
        Giá trị là đuôi tên file den-long-*.svg. */
    static final Map<String, String> LANTERNS = Map.ofEntries(
            Map.entry("dashboard", "phu"), Map.entry("ticket", DEFAULT_LANTERN),
            Map.entry("network", "loc"), Map.entry("renewals", "tho"),
            Map.entry("tools", "loc"), Map.entry("licenses", "quy"), Map.entry("software-licenses", "phu"),
            Map.entry("expenses", "tai"), Map.entry("invoices", "loc"), Map.entry("reconcile", "phu"),
            Map.entry("schedule", "phuc"), Map.entry("checkin", "tho"), Map.entry("my-attendance", "phuc"),
            Map.entry("attendance", "loc"), Map.entry("timesheet", "tai"), Map.entry("gps-locations", "phu"),
            Map.entry("gps-perms", "tho"), Map.entry("leave-requests", "quy"), Map.entry("work-reports", "loc"),
            Map.entry("employees", "quy"), Map.entry("users", "tho"), Map.entry("profile", "phuc"));

    private TetStageTexts() {
    }

    static boolean hasHangingLanterns(String activePage) {
        return activePage == null || !CROWDED_HEADER_PAGES.contains(activePage);
    }

    static String lantern(String activePage) {
        return activePage == null ? DEFAULT_LANTERN : LANTERNS.getOrDefault(activePage, DEFAULT_LANTERN);
    }

    static String greeting(TetStage stage) {
        return switch (stage) {
            case BEFORE -> "Chúc bạn việc gọn trước Tết, về nhà thật vui.";
            // \u00A0 giữ "Đinh Mùi" không bị ngắt làm hai dòng
            case DURING -> "Chúc bạn năm Đinh\u00A0Mùi khỏe mạnh, lộc về đầy nhà.";
            case AFTER -> "Chúc bạn năm Đinh\u00A0Mùi khỏe mạnh, việc hanh thông.";
        };
    }

    static String stripLine(String activePage, TetStage stage) {
        // Set.of không nhận contains(null)
        String page = activePage == null ? "" : activePage;
        if (ASSET_PAGES.contains(page)) return "Vạn sự như ý, an khang thịnh vượng";
        if (ATTENDANCE_PAGES.contains(page)) {
            return stage == TetStage.AFTER
                    ? "Đầu năm đúng giờ, cả năm hanh thông"
                    : "Nghỉ Tết sum vầy, trở lại bứt tốc";
        }
        return stage == TetStage.BEFORE
                ? "Việc gọn trước Tết, thảnh thơi đón xuân"
                : "Khai xuân suôn sẻ, việc vào guồng êm";
    }
}
