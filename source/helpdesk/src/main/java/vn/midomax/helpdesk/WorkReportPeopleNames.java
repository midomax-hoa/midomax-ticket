package vn.midomax.helpdesk;

import java.text.Collator;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Báo cáo công việc lưu người bằng tài khoản ("dev02" hoặc "dev02@midomax.vn"). Lớp này đổi tài khoản sang
 * họ tên để hiển thị: template gọi ${wrPeople.name(r.assignee)} / ${wrPeople.initial(r.assignee)}, JS dùng
 * WrUi.nameOf / initialOf với cùng bảng tên. Giá trị lưu và tham số URL vẫn là tài khoản.
 * Khoá = phần trước "@" viết thường, khớp hàm WrUi.handle() phía JS.
 */
public final class WorkReportPeopleNames {

    private final Map<String, String> names;

    private WorkReportPeopleNames(Map<String, String> names) {
        this.names = names;
    }

    /** Hai người trùng họ tên thì kèm tài khoản — "Nguyễn Văn An (annv)" — để không giao nhầm. */
    static WorkReportPeopleNames of(List<AppUser> users) {
        Map<String, String> names = new HashMap<>();
        for (AppUser u : users) {
            String full = u.getFullName();
            String h = handleOf(u.getEmail());
            if (full != null && !full.isBlank() && !h.isEmpty()) names.putIfAbsent(h, full.trim());
        }
        Map<String, Long> sameName = names.values().stream()
                .collect(Collectors.groupingBy(n -> n.toLowerCase(Locale.ROOT), Collectors.counting()));
        names.replaceAll((h, n) -> sameName.get(n.toLowerCase(Locale.ROOT)) > 1 ? n + " (" + h + ")" : n);
        return new WorkReportPeopleNames(names);
    }

    static String handleOf(String who) {
        if (who == null) return "";
        int at = who.indexOf('@');
        return (at >= 0 ? who.substring(0, at) : who).trim().toLowerCase(Locale.ROOT);
    }

    /** "dev02" → "Nguyễn Văn An"; chưa có họ tên trong hệ thống thì giữ tên tài khoản. */
    public String name(String who) {
        if (who == null) return "";
        int at = who.indexOf('@');
        return names.getOrDefault(handleOf(who), (at >= 0 ? who.substring(0, at) : who).trim());
    }

    /** Chữ cái avatar: tên gọi (từ cuối) của họ tên, bỏ phần trong ngoặc ở cuối — "Nguyễn Văn An (annv)" → "A". */
    public String initial(String who) {
        String[] words = name(who).replaceAll("\\s*\\([^)]*\\)\\s*$", "").trim().split("\\s+");
        String last = words[words.length - 1];
        return last.isEmpty() ? "?" : last.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    /** Toàn bộ bảng tên cho WrUi.setNames. */
    public Map<String, String> getNames() {
        return names;
    }

    /** Thứ tự danh sách người: theo họ tên đang hiện (bảng chữ cái tiếng Việt), trùng thì theo tài khoản. */
    Comparator<String> byName() {
        Collator vietnamese = Collator.getInstance(Locale.forLanguageTag("vi"));
        return Comparator.comparing(this::name, vietnamese::compare).thenComparing(Comparator.naturalOrder());
    }

    /**
     * Chỉ lấy họ tên của ĐÚNG những người có mặt trong một công việc (người tạo, phụ trách, theo dõi, bình luận,
     * việc con). people: các giá trị thô, có thể chứa danh sách "a,b" như watchers.
     */
    static Map<String, String> build(Collection<String> people, List<AppUser> users) {
        Set<String> wanted = people.stream()
                .filter(p -> p != null && !p.isBlank())
                .flatMap(p -> List.of(p.split(",")).stream())
                .map(WorkReportPeopleNames::handleOf)
                .filter(h -> !h.isEmpty())
                .collect(Collectors.toSet());
        Map<String, String> found = new HashMap<>(of(users).names);
        found.keySet().retainAll(wanted);
        return found;
    }
}
