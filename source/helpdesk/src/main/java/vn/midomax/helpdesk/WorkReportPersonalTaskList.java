package vn.midomax.helpdesk;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Hai danh sách xổ ra ở đầu trang Theo dõi công việc: "việc đang giao cho bạn" và "việc chờ bạn chốt",
 * cùng vị trí (trang + việc gốc) của một việc ở chế độ Danh sách để link /work-reports/open/{id} tới đúng chỗ.
 * Luật chọn việc dùng chung với bộ đếm (headerCounters) nên số đếm luôn khớp danh sách.
 */
final class WorkReportPersonalTaskList {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Một dòng trong khung. dueClass: over (quá hạn) / today / open / none (chưa có hạn); pending: chưa bấm nhận việc. */
    public record Item(Long id, String title, String project, String parentTitle, int progress,
                       String dueLabel, String dueClass, boolean pending) {
    }

    private WorkReportPersonalTaskList() {
    }

    /** Việc mình đã từ chối thì không tính là "đang giao cho bạn" nữa. */
    static boolean isAssignedTo(WorkReport r, String me) {
        return me != null && me.equalsIgnoreCase(r.getAssignee()) && !"COMPLETED".equalsIgnoreCase(r.getStatus())
                && !WorkReport.ACCEPT_DECLINED.equals(r.getAcceptState());
    }

    static boolean isWaitingFor(WorkReport r, String me) {
        return me != null && me.equalsIgnoreCase(r.getCreatedBy()) && r.isAwaitingOwnerConfirm();
    }

    static List<Item> assigned(List<WorkReport> scoped, String me, LocalDateTime now) {
        return build(scoped, r -> isAssignedTo(r, me), now);
    }

    static List<Item> waiting(List<WorkReport> scoped, String me, LocalDateTime now) {
        return build(scoped, r -> isWaitingFor(r, me), now);
    }

    /** Hạn gần nhất (tức quá hạn lâu nhất) lên đầu, việc chưa có hạn xuống cuối. */
    private static List<Item> build(List<WorkReport> scoped, Predicate<WorkReport> rule, LocalDateTime now) {
        Map<Long, String> titles = new HashMap<>();
        scoped.forEach(r -> titles.put(r.getId(), r.getTaskTitle()));
        return scoped.stream().filter(rule)
                .sorted(Comparator.comparing(WorkReport::getEffectiveDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(WorkReport::getId, Comparator.reverseOrder()))
                .map(r -> item(r, titles, now))
                .collect(Collectors.toList());
    }

    private static Item item(WorkReport r, Map<Long, String> titles, LocalDateTime now) {
        LocalDateTime due = r.getEffectiveDueDate();
        LocalDate today = now.toLocalDate();
        String cls = due == null ? "none" : due.isBefore(now) ? "over" : due.toLocalDate().equals(today) ? "today" : "open";
        String label = switch (cls) {
            case "none" -> "Chưa có hạn";
            case "over" -> "Quá hạn " + due.format(DAY);
            case "today" -> "Hạn hôm nay";
            default -> "Hạn " + due.format(DAY);
        };
        return new Item(r.getId(), r.getTaskTitle(), WorkReportTimelineAndDashboardViewBuilder.projectOf(r),
                r.getParentId() == null ? null : titles.get(r.getParentId()),
                r.getProgressPercentage() == null ? 0 : r.getProgressPercentage(), label, cls,
                WorkReport.ACCEPT_PENDING.equals(r.getAcceptState()));
    }

    /** Việc gốc (cha trên cùng) chứa việc này; chính nó nếu là việc cha. */
    static WorkReport rootOf(WorkReport report, List<WorkReport> all) {
        Map<Long, WorkReport> byId = all.stream().collect(Collectors.toMap(WorkReport::getId, r -> r));
        WorkReport cur = report;
        for (int guard = 0; guard < 50 && cur.getParentId() != null && byId.containsKey(cur.getParentId()); guard++) {
            cur = byId.get(cur.getParentId());
        }
        return cur;
    }

    /** Trang (từ 1) chứa việc gốc ở Danh sách không lọc: việc cha xếp id giảm dần, như showWorkReports. */
    static int listPageOf(Long rootId, List<WorkReport> scopedNoBacklog, int pageSize) {
        long before = scopedNoBacklog.stream()
                .filter(r -> r.getParentId() == null || r.getParentId() <= 0)
                .filter(r -> r.getId() > rootId).count();
        return (int) (before / pageSize) + 1;
    }
}
