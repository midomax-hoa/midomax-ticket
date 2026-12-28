package vn.midomax.helpdesk;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Bộ lọc công việc của Bảng (?view=board&task=1&task=2):
 * - tick 1 việc → bảng riêng của việc đó: việc cha + từng việc con trực tiếp, mỗi việc một thẻ, kéo-thả như bảng tổng;
 * - tick từ 2 việc → bảng tổng chỉ còn các việc cha đã tick.
 * Mọi danh sách đầu vào ĐÃ áp quyền xem nên việc con không được thấy sẽ không lọt vào bảng.
 */
final class WorkReportTaskBoard {

    private WorkReportTaskBoard() {
    }

    /** Công việc được chọn; null nếu id sai, đã xoá, đang ở Backlog hoặc không được xem. */
    static WorkReport find(List<WorkReport> visible, String idParam) {
        if (idParam == null || !idParam.trim().matches("\\d{1,18}")) return null;
        Long id = Long.valueOf(idParam.trim());
        return visible.stream().filter(r -> id.equals(r.getId())).findFirst().orElse(null);
    }

    /** Các việc đã tick mà còn xem được (bỏ trùng, bỏ id sai / đã xoá / Backlog / không có quyền). */
    static List<WorkReport> pick(List<WorkReport> visible, String... idParams) {
        return idParams == null ? List.of() : Arrays.stream(idParams).map(p -> find(visible, p))
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
    }

    /** Việc cha luôn có mặt; việc con lọc theo người phụ trách nếu đang chọn người. */
    static List<WorkReport> cards(WorkReport root, List<WorkReport> visible, String assignee) {
        boolean everyone = assignee == null || assignee.isBlank() || "ALL".equalsIgnoreCase(assignee);
        return Stream.concat(Stream.of(root), visible.stream()
                        .filter(r -> root.getId().equals(r.getParentId()))
                        .filter(r -> everyone || assignee.equalsIgnoreCase(r.getAssignee())))
                .collect(Collectors.toList());
    }

    /** Danh sách trong ô lọc "Mọi công việc": việc cha thuộc các dự án đang lọc, việc chưa xong trước, mới nhất trước. */
    static List<WorkReport> options(List<WorkReport> visible, WorkReportProjectFilter projects) {
        return visible.stream()
                .filter(r -> r.getParentId() == null || r.getParentId() <= 0)
                .filter(projects::matches)
                .sorted(Comparator.comparing((WorkReport r) -> "COMPLETED".equalsIgnoreCase(r.getStatus()))
                        .thenComparing(WorkReport::getId, Comparator.reverseOrder()))
                .collect(Collectors.toList());
    }
}
