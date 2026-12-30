package vn.midomax.helpdesk;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Bộ lọc dự án của Theo dõi công việc: chọn được nhiều dự án, URL lặp tham số ?project=A&project=B.
 * Đọc bằng request.getParameterValues — KHÔNG bind List/String[] qua @RequestParam vì Spring tách theo dấu phẩy,
 * làm hỏng tên dự án có dấu phẩy. Không chọn gì hoặc có "ALL" = mọi dự án.
 *
 * sprintTasks khác null = đang lọc thêm một sprint (WorkReportSprintPageModel): id các việc cha trong sprint và mọi việc
 * con của chúng. Khi đó chỉ xét theo id, vì việc con ăn theo việc cha dù ghi tên dự án lệch.
 */
record WorkReportProjectFilter(List<String> names, Set<Long> sprintTasks) {

    WorkReportProjectFilter(List<String> names) {
        this(names, null);
    }

    /** Cùng dự án nhưng bỏ sprint — tab Backlog: việc để sau không bao giờ nằm trong sprint. */
    WorkReportProjectFilter withoutSprint() {
        return new WorkReportProjectFilter(names);
    }

    static final WorkReportProjectFilter ALL = new WorkReportProjectFilter(List.of());

    static WorkReportProjectFilter of(String... values) {
        if (values == null) return ALL;
        List<String> names = Arrays.stream(values).filter(v -> v != null && !v.isBlank()).map(String::trim).distinct().toList();
        return names.stream().anyMatch("ALL"::equalsIgnoreCase) ? ALL : new WorkReportProjectFilter(names);
    }

    /** So khớp đúng chữ: "Test" và "test" là hai dòng riêng trong danh sách tick nên không gộp. */
    boolean matches(WorkReport r) {
        if (sprintTasks != null) return sprintTasks.contains(r.getId());
        return names.isEmpty() || names.contains(WorkReportTimelineAndDashboardViewBuilder.projectOf(r));
    }

    /** Giá trị cho tham số project trên các link của trang (Thymeleaf lặp tham số theo danh sách). */
    List<String> linkValues() {
        return names.isEmpty() ? List.of("ALL") : names;
    }
}
