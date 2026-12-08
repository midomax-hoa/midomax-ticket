package vn.midomax.helpdesk;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Dữ liệu tab BACKLOG của trang Báo cáo công việc: việc cha trạng thái BACKLOG ("để sau"), áp bộ lọc người /
 * dự án như các tab khác (không lọc ngày — backlog là danh sách tồn, không theo thời gian).
 * Xếp: ưu tiên cao trước, cùng ưu tiên thì việc mới ghi lên trên.
 * Đầu vào ĐÃ áp quyền xem ở controller nên không tự kiểm tra quyền.
 */
public final class WorkReportBacklogViewBuilder {

    private static final Map<String, Integer> PRIORITY_RANK = Map.of("URGENT", 0, "HIGH", 1, "NORMAL", 2, "LOW", 3);

    private WorkReportBacklogViewBuilder() {
    }

    public static List<WorkReport> build(List<WorkReport> scoped, String assignee, String project) {
        return scoped.stream()
                .filter(WorkReport::isBacklog)
                .filter(r -> r.getParentId() == null || r.getParentId() <= 0)
                .filter(r -> isAll(assignee) || assignee.equalsIgnoreCase(r.getAssignee()))
                .filter(r -> isAll(project) || project.equalsIgnoreCase(r.getProjectName()))
                .sorted(Comparator.<WorkReport, Integer>comparing(r -> PRIORITY_RANK.getOrDefault(
                                r.getPriority() == null ? "NORMAL" : r.getPriority().toUpperCase(), 2))
                        .thenComparing(WorkReport::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    /**
     * Bỏ việc đang nằm Backlog VÀ việc con của chúng khỏi danh sách — dùng cho mọi chế độ xem, thống kê và xuất
     * Excel, để việc "để sau" không lọt vào số liệu hay bị chấm quá hạn SLA.
     */
    public static List<WorkReport> excludeBacklog(List<WorkReport> reports) {
        Set<Long> backlogIds = reports.stream().filter(WorkReport::isBacklog).map(WorkReport::getId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        return reports.stream()
                .filter(r -> !r.isBacklog())
                .filter(r -> r.getParentId() == null || !backlogIds.contains(r.getParentId()))
                .collect(Collectors.toList());
    }

    private static boolean isAll(String v) {
        return v == null || v.isEmpty() || "ALL".equalsIgnoreCase(v);
    }
}
