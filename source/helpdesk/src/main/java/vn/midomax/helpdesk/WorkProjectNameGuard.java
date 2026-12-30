package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Chống tự nâng quyền qua tên dự án: có vai trò trong dự án là thấy mọi việc mang tên đó, nên không ai được
 * lập / đổi dự án sang tên đang chứa việc của người khác. So tên bằng {@link WorkProject#keyOf} ở Java, không so
 * bằng SQL (collation bỏ qua dấu) — đúng cách WorkReportVisibility xét việc thuộc dự án.
 */
@Component
class WorkProjectNameGuard {

    static final int MAX_NAME = 255;

    /** "Dự án chung" là chỗ của việc không có dự án; "ALL" là giá trị "mọi dự án" của bộ lọc. So không dấu. */
    private static final Set<String> RESERVED = Set.of("du an chung", "all");

    private final WorkReportRepository reportRepository;

    WorkProjectNameGuard(WorkReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    /** Tên hợp lệ, đã bỏ khoảng trắng hai đầu. */
    static String clean(String raw) {
        String name = raw == null ? "" : raw.trim();
        // Đòi ít nhất một chữ / số: ký tự trắng đặc biệt (NBSP, zero-width) không bị trim bỏ
        if (name.codePoints().noneMatch(Character::isLetterOrDigit)) {
            throw new IllegalStateException("Tên dự án phải có ít nhất một chữ hoặc số.");
        }
        if (name.length() > MAX_NAME || WorkProject.keyOf(name).length() > MAX_NAME) {
            throw new IllegalStateException("Tên dự án tối đa " + MAX_NAME + " ký tự.");
        }
        if (name.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalStateException("Tên dự án không được có ký tự xuống dòng hoặc ký tự điều khiển.");
        }
        if (RESERVED.contains(SearchSuggestionResponse.fold(name).replaceAll("[\\s\\p{Z}]+", " ").trim())) {
            throw new IllegalStateException("Không lập được dự án tên \"" + name + "\" vì tên này dành cho hệ thống.");
        }
        return name;
    }

    /** Có việc nào mang tên này không (kể cả việc con ghi tên lệch với việc cha). */
    boolean hasTasks(String nameKey) {
        return taken(nameKey, null);
    }

    /** Có việc mang tên này mà việc cha gốc KHÔNG do người này tạo — tức họ có thể chưa thấy hết. */
    boolean hasTasksOfOthers(String nameKey, String me) {
        return taken(nameKey, me == null ? "" : me.trim());
    }

    /** Id các việc ghi tên này, để đổi tên theo dự án. */
    List<Long> taskIds(String nameKey) {
        return reportRepository.findProjectNames().stream()
                .filter(r -> WorkProject.keyOf(r.getProjectName()).equals(nameKey))
                .map(WorkReportRepository.ProjectNameRow::getId).collect(Collectors.toList());
    }

    /** Tài khoản những người tạo việc cha mang tên này. */
    Set<String> rootCreators(String nameKey) {
        List<WorkReportRepository.ProjectNameRow> rows = reportRepository.findProjectNames();
        Set<Long> ids = rows.stream().map(WorkReportRepository.ProjectNameRow::getId).collect(Collectors.toSet());
        return rows.stream()
                .filter(r -> (r.getParentId() == null || !ids.contains(r.getParentId())) && WorkProject.keyOf(r.getProjectName()).equals(nameKey))
                .map(r -> WorkReportPeopleNames.handleOf(r.getCreatedBy())).filter(h -> !h.isEmpty()).collect(Collectors.toSet());
    }

    private boolean taken(String nameKey, String owner) {
        return takenKeys(owner).contains(nameKey);
    }

    /** Mọi khoá tên đang có việc của người khác (owner == null: có việc bất kỳ) — một lần đọc cho cả danh sách. */
    Set<String> takenKeys(String owner) {
        Set<String> keys = new HashSet<>();
        List<WorkReportRepository.ProjectNameRow> rows = reportRepository.findProjectNames();
        Map<Long, WorkReportRepository.ProjectNameRow> byId = new HashMap<>();
        rows.forEach(r -> byId.put(r.getId(), r));
        for (WorkReportRepository.ProjectNameRow r : rows) {
            WorkReportRepository.ProjectNameRow root = r;
            for (int guard = 0; guard < 50 && root.getParentId() != null && byId.containsKey(root.getParentId()); guard++) {
                root = byId.get(root.getParentId());
            }
            // So người tạo đúng như WorkReportVisibility.isDirect: chỉ chắc chắn "của mình" khi mình thấy cả cây
            if (owner == null || root.getCreatedBy() == null || !root.getCreatedBy().trim().equalsIgnoreCase(owner)) {
                keys.add(WorkProject.keyOf(r.getProjectName()));
                keys.add(WorkProject.keyOf(root.getProjectName()));
            }
        }
        return keys;
    }
}
