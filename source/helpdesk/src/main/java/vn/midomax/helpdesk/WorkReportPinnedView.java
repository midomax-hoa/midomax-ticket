package vn.midomax.helpdesk;

import java.util.Set;

/**
 * Chế độ xem Báo cáo công việc mà người dùng "ghim" làm mặc định (Bảng, Danh sách, Lịch...).
 * Lưu ở cookie trình duyệt (JS work-report-pin-default-view.js ghi), server đọc khi URL không có ?view=
 * để mở thẳng đúng chế độ, không phải tải trang Bảng rồi mới chuyển.
 */
final class WorkReportPinnedView {

    static final String COOKIE = "wrPinnedView";
    static final String DEFAULT_VIEW = "board";
    private static final Set<String> VIEWS = Set.of("board", "backlog", "list", "calendar", "timeline", "dashboard");

    private WorkReportPinnedView() {
    }

    /** Chỉ nhận đúng tên chế độ có thật — cookie là dữ liệu người dùng sửa được. */
    static boolean valid(String view) {
        return view != null && VIEWS.contains(view);
    }

    /** ?view= trên URL thắng; không có thì lấy chế độ đã ghim; chưa ghim thì Bảng. */
    static String resolve(String requested, String pinned) {
        if (requested != null && !requested.isBlank()) return requested;
        return valid(pinned) ? pinned : DEFAULT_VIEW;
    }
}
