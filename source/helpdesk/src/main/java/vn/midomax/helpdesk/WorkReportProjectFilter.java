package vn.midomax.helpdesk;

import java.util.Arrays;
import java.util.List;

/**
 * Bộ lọc dự án của Theo dõi công việc: chọn được nhiều dự án, URL lặp tham số ?project=A&project=B.
 * Đọc bằng request.getParameterValues — KHÔNG bind List/String[] qua @RequestParam vì Spring tách theo dấu phẩy,
 * làm hỏng tên dự án có dấu phẩy. Không chọn gì hoặc có "ALL" = mọi dự án.
 */
record WorkReportProjectFilter(List<String> names) {

    static final WorkReportProjectFilter ALL = new WorkReportProjectFilter(List.of());

    static WorkReportProjectFilter of(String... values) {
        if (values == null) return ALL;
        List<String> names = Arrays.stream(values).filter(v -> v != null && !v.isBlank()).map(String::trim).distinct().toList();
        return names.stream().anyMatch("ALL"::equalsIgnoreCase) ? ALL : new WorkReportProjectFilter(names);
    }

    /** So khớp đúng chữ: "Test" và "test" là hai dòng riêng trong danh sách tick nên không gộp. */
    boolean matches(WorkReport r) {
        return names.isEmpty() || names.contains(WorkReportTimelineAndDashboardViewBuilder.projectOf(r));
    }

    /** Giá trị cho tham số project trên các link của trang (Thymeleaf lặp tham số theo danh sách). */
    List<String> linkValues() {
        return names.isEmpty() ? List.of("ALL") : names;
    }
}
