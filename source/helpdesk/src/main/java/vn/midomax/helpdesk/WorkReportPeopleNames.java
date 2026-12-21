package vn.midomax.helpdesk;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Báo cáo công việc lưu người bằng tài khoản ("dev02" hoặc "dev02@midomax.vn"), nên modal chi tiết
 * hiện tên đăng nhập thay vì họ tên. Lớp này tra họ tên từ AppUser cho ĐÚNG những người có mặt
 * trong công việc (người tạo, phụ trách, theo dõi, bình luận, việc con) — không trả cả danh bạ.
 * Khoá = phần trước "@" viết thường, khớp hàm WrUi.handle() phía JS.
 */
final class WorkReportPeopleNames {

    private WorkReportPeopleNames() {
    }

    static String handleOf(String who) {
        if (who == null) return "";
        int at = who.indexOf('@');
        return (at >= 0 ? who.substring(0, at) : who).trim().toLowerCase(Locale.ROOT);
    }

    /** people: các giá trị thô (có thể chứa danh sách "a,b" như watchers). */
    static Map<String, String> build(Collection<String> people, List<AppUser> users) {
        Set<String> wanted = people.stream()
                .filter(p -> p != null && !p.isBlank())
                .flatMap(p -> List.of(p.split(",")).stream())
                .map(WorkReportPeopleNames::handleOf)
                .filter(h -> !h.isEmpty())
                .collect(Collectors.toSet());
        Map<String, String> names = new HashMap<>();
        for (AppUser u : users) {
            String full = u.getFullName();
            String h = handleOf(u.getEmail());
            if (full != null && !full.isBlank() && wanted.contains(h)) names.putIfAbsent(h, full.trim());
        }
        return names;
    }
}
