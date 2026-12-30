package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Dữ liệu cho 2 chế độ xem mới của trang Báo cáo công việc (theo bản thiết kế bảng công việc Kamito):
 * - Timeline: mỗi việc một thanh từ ngày bắt đầu tới hạn chót trên khung 24 ngày quanh hôm nay.
 * - Dashboard: số liệu tổng + biểu đồ theo trạng thái / người phụ trách / dự án / chấm SLA (tính cả việc con).
 * Chỉ đọc danh sách ĐÃ áp quyền xem + bộ lọc ở controller; không đổi luật nghiệp vụ nào.
 */
@Component
public class WorkReportTimelineAndDashboardViewBuilder {

    /** Khung tối thiểu (quanh hôm nay) và giới hạn trước/sau hôm nay để trang không quá rộng. */
    static final int MIN_DAYS_BEFORE = 7, MIN_DAYS_AFTER = 16, MAX_DAYS_BEFORE = 90, MAX_DAYS_AFTER = 60;
    private static final String[] DOW = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
    private static final String[] SLA_ORDER = {"Đúng hạn", "Trễ hẹn", "Quá hạn", "Chưa kết thúc"};

    /** label: số ngày, kèm "/tháng" ở ngày 1 và ô đầu tiên để biết đang xem tháng nào. */
    public record DayCell(String dow, String label, boolean weekend, boolean today) {}

    /** Một dòng timeline; offset/span tính theo ô ngày, span = 0 nghĩa là không vẽ thanh (xem note). */
    public record TimelineRow(Long id, Long parentId, String title, String assignee, String sla, String barClass,
                              int progress, int offset, int span, String note, int kidsDone, int kidsTotal) {
        public boolean isChild() { return parentId != null; }
    }

    public record TimelineGroup(String project, List<TimelineRow> rows) {}

    /** Toàn bộ dữ liệu chế độ Timeline: các ô ngày, vị trí hôm nay và các nhóm dự án. */
    public record Timeline(List<DayCell> days, int todayIndex, List<TimelineGroup> groups) {}

    public record Bar(String label, long count, int pct, String color) {}

    /**
     * Nhóm theo dự án; mỗi việc cha kèm ngay sau là các việc con của nó (ẩn sẵn, bấm "x/y" để mở).
     * parents: việc cha đã lọc như chế độ Bảng; scoped: toàn bộ báo cáo trong phạm vi để lấy việc con.
     * Khung ngày tự giãn để chứa thanh của mọi việc (trong giới hạn MAX_DAYS_*), luôn có hôm nay.
     */
    public Timeline buildTimeline(List<WorkReport> parents, List<WorkReport> scoped, LocalDate today) {
        Map<Long, List<WorkReport>> kidsByParent = scoped.stream()
                .filter(r -> r.getParentId() != null && r.getParentId() > 0)
                .sorted(Comparator.comparing(WorkReport::getId))
                .collect(Collectors.groupingBy(WorkReport::getParentId, LinkedHashMap::new, Collectors.toList()));
        List<WorkReport> shown = new ArrayList<>(parents);
        parents.forEach(p -> shown.addAll(kidsByParent.getOrDefault(p.getId(), List.of())));

        LocalDate from = today.minusDays(MIN_DAYS_BEFORE), to = today.plusDays(MIN_DAYS_AFTER);
        for (WorkReport r : shown) {
            LocalDate[] range = barRange(r, today);
            if (range[0].isBefore(from)) from = range[0];
            if (range[1].isAfter(to)) to = range[1];
        }
        if (from.isBefore(today.minusDays(MAX_DAYS_BEFORE))) from = today.minusDays(MAX_DAYS_BEFORE);
        if (to.isAfter(today.plusDays(MAX_DAYS_AFTER))) to = today.plusDays(MAX_DAYS_AFTER);
        final LocalDate winFrom = from, winTo = to;

        Map<String, List<TimelineRow>> groups = new TreeMap<>();
        parents.stream()
                .sorted(Comparator.comparing(WorkReportTimelineAndDashboardViewBuilder::startOf,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(p -> {
                    List<WorkReport> kids = kidsByParent.getOrDefault(p.getId(), List.of());
                    List<TimelineRow> rows = groups.computeIfAbsent(projectOf(p), k -> new ArrayList<>());
                    int done = (int) kids.stream().filter(k -> "COMPLETED".equalsIgnoreCase(k.getStatus())).count();
                    rows.add(row(p, null, today, winFrom, winTo, done, kids.size()));
                    kids.forEach(k -> rows.add(row(k, p.getId(), today, winFrom, winTo, 0, 0)));
                });

        List<DayCell> days = new ArrayList<>();
        for (LocalDate d = winFrom; !d.isAfter(winTo); d = d.plusDays(1)) {
            boolean we = d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
            String label = d.getDayOfMonth() == 1 || d.equals(winFrom) ? d.getDayOfMonth() + "/" + d.getMonthValue() : String.valueOf(d.getDayOfMonth());
            days.add(new DayCell(DOW[d.getDayOfWeek().getValue() - 1], label, we, d.equals(today)));
        }
        return new Timeline(days, (int) ChronoUnit.DAYS.between(winFrom, today),
                groups.entrySet().stream().map(e -> new TimelineGroup(e.getKey(), e.getValue())).collect(Collectors.toList()));
    }

    /**
     * Khoảng vẽ thanh [bắt đầu, kết thúc] của một việc:
     * có hạn → bắt đầu..hạn chót (chưa xong mà quá hạn thì kéo tới hôm nay để thấy trễ bao lâu);
     * chưa có hạn → bắt đầu..hôm nay (đã xong thì tới ngày hoàn thành).
     */
    static LocalDate[] barRange(WorkReport r, LocalDate today) {
        boolean done = "COMPLETED".equalsIgnoreCase(r.getStatus());
        LocalDateTime dueAt = r.getEffectiveDueDate(), startAt = startOf(r);
        LocalDate end;
        if (dueAt != null) {
            end = dueAt.toLocalDate();
            if (!done && end.isBefore(today)) end = today;
        } else {
            end = done && r.getCompletedAt() != null ? r.getCompletedAt().toLocalDate() : today;
        }
        LocalDate start = startAt != null ? startAt.toLocalDate() : end;
        if (dueAt != null && start.isAfter(dueAt.toLocalDate())) start = dueAt.toLocalDate();
        if (start.isAfter(end)) start = end;
        return new LocalDate[]{start, end};
    }

    private TimelineRow row(WorkReport r, Long parentId, LocalDate today, LocalDate from, LocalDate to, int kidsDone, int kidsTotal) {
        LocalDateTime dueAt = r.getEffectiveDueDate();
        int progress = r.getProgressPercentage() != null ? r.getProgressPercentage() : 0;
        String sla = r.getSlaStatus();
        LocalDate[] range = barRange(r, today);
        int offset = 0, span = 0;
        String note = null;
        if (range[1].isBefore(from) || range[0].isAfter(to)) {
            LocalDate mark = dueAt != null ? dueAt.toLocalDate() : range[1];
            note = (dueAt != null ? "Hạn " : "") + String.format("%02d/%02d/%d", mark.getDayOfMonth(), mark.getMonthValue(), mark.getYear()) + " — ngoài khung đang xem";
        } else {
            LocalDate s = range[0].isBefore(from) ? from : range[0], e = range[1].isAfter(to) ? to : range[1];
            offset = (int) ChronoUnit.DAYS.between(from, s);
            span = (int) ChronoUnit.DAYS.between(s, e) + 1;
        }
        boolean done = "COMPLETED".equalsIgnoreCase(r.getStatus());
        String cls = done ? "done" : "Quá hạn".equals(sla) ? "over"
                : dueAt == null ? "nodue"
                : !dueAt.toLocalDate().isAfter(today.plusDays(2)) ? "soon" : "";
        return new TimelineRow(r.getId(), parentId, Objects.toString(r.getTaskTitle(), "Nhiệm vụ"),
                Objects.toString(r.getAssignee(), ""), sla, cls, progress, offset, span, note, kidsDone, kidsTotal);
    }

    // ===== Dashboard =====

    /** 4 ô số liệu: tổng, quá hạn, chờ người tạo chốt, hoàn thành — tính cả việc con. */
    public Map<String, Long> dashboardTotals(List<WorkReport> reports) {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("total", (long) reports.size());
        m.put("overdue", reports.stream().filter(r -> "Quá hạn".equals(r.getSlaStatus())).count());
        m.put("awaiting", reports.stream().filter(WorkReport::isAwaitingOwnerConfirm).count());
        m.put("completed", reports.stream().filter(r -> "COMPLETED".equalsIgnoreCase(r.getStatus())).count());
        return m;
    }

    public List<Bar> byStatus(List<WorkReport> reports) {
        Map<String, Long> n = count(reports, r -> {
            String s = r.getStatus() == null ? "PLANNING" : r.getStatus().toUpperCase();
            return "PLANNING".equals(s) || "COMPLETED".equals(s) ? s : "PROGRESS";
        });
        return bars(List.of("PLANNING", "PROGRESS", "COMPLETED"), n,
                Map.of("PLANNING", "Chưa bắt đầu", "PROGRESS", "Đang thực hiện", "COMPLETED", "Hoàn thành"),
                Map.of("PLANNING", "#8A8B86", "PROGRESS", "#2440E6", "COMPLETED", "#12A594"));
    }

    public List<Bar> bySla(List<WorkReport> reports) {
        return bars(List.of(SLA_ORDER), count(reports, WorkReport::getSlaStatus), Map.of(),
                Map.of("Đúng hạn", "#12A594", "Trễ hẹn", "#F07A12", "Quá hạn", "#ED1C24", "Chưa kết thúc", "#2440E6"));
    }

    /** Nhiều người/dự án nhất lên trước; màu theo cùng bảng màu avatar/chip dự án ({@link #colorOf}). */
    public List<Bar> byKey(List<WorkReport> reports, Function<WorkReport, String> key) {
        return byKey(reports, key, Function.identity());
    }

    /** labelOf: chữ hiện trên biểu đồ (vd họ tên), màu vẫn tính theo khoá để khớp avatar. */
    private List<Bar> byKey(List<WorkReport> reports, Function<WorkReport, String> key, Function<String, String> labelOf) {
        Map<String, Long> n = count(reports, key);
        List<String> order = n.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).collect(Collectors.toList());
        Map<String, String> colors = new HashMap<>();
        Map<String, String> labels = new HashMap<>();
        order.forEach(k -> {
            colors.put(k, PALETTE[colorOf(k)]);
            labels.put(k, labelOf.apply(k));
        });
        return bars(order, n, labels, colors);
    }

    /** conic-gradient cho biểu đồ tròn dự án, tỉ lệ theo số việc. */
    public String donutGradient(List<Bar> bars) {
        long total = bars.stream().mapToLong(Bar::count).sum();
        if (total == 0) return "#E4E4E0 0 100%";
        StringBuilder sb = new StringBuilder();
        double at = 0;
        for (Bar b : bars) {
            double next = at + 100.0 * b.count() / total;
            if (sb.length() > 0) sb.append(", ");
            sb.append(b.color()).append(String.format(Locale.ROOT, " %.2f%% %.2f%%", at, next));
            at = next;
        }
        return sb.toString();
    }

    /** Trọn bộ biến của fragment work-report-dashboard-view :: dashboard — trang Theo dõi công việc và trang Dashboard dùng chung. */
    public Map<String, Object> dashboardModel(List<WorkReport> reports, WorkReportPeopleNames people) {
        List<Bar> byProject = byKey(reports, WorkReportTimelineAndDashboardViewBuilder::projectOf);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("dashTotals", dashboardTotals(reports));
        m.put("dashByStatus", byStatus(reports));
        m.put("dashByAssignee", byKey(reports, WorkReport::getAssignee, people::name));
        m.put("dashByProject", byProject);
        m.put("dashProjectDonut", donutGradient(byProject));
        m.put("dashBySla", bySla(reports));
        return m;
    }

    // ===== Danh sách: tiến độ chung của từng dự án =====

    /** done/total đếm việc cha; pct là trung bình tiến độ các việc cha. */
    public record ProjectProgress(int pct, int done, int total) {}

    /**
     * Tiến độ chung theo dự án, tính trên MỌI việc cha được xem (không theo bộ lọc / trang đang mở, nếu không con số
     * nhảy theo bộ lọc). Tiến độ việc cha đã gom từ việc con nên không cộng việc con lần nữa.
     * Còn việc chưa hoàn thành thì tối đa 99%.
     */
    public Map<String, ProjectProgress> projectProgress(List<WorkReport> scoped) {
        return scoped.stream().filter(r -> r.getParentId() == null || r.getParentId() <= 0)
                .collect(Collectors.groupingBy(WorkReportTimelineAndDashboardViewBuilder::projectOf,
                        Collectors.collectingAndThen(Collectors.toList(), WorkReportTimelineAndDashboardViewBuilder::progressOf)));
    }

    /** Tiến độ của một nhóm việc cha (không rỗng) — trang Dự án dùng chung công thức này. */
    static ProjectProgress progressOf(List<WorkReport> tasks) {
        int done = (int) tasks.stream().filter(WorkReportTimelineAndDashboardViewBuilder::isCompleted).count();
        double avg = tasks.stream().mapToInt(r -> isCompleted(r) ? 100
                : r.getProgressPercentage() != null ? r.getProgressPercentage() : 0).average().orElse(0);
        int pct = done == tasks.size() ? 100 : (int) Math.min(99, Math.round(avg));
        return new ProjectProgress(pct, done, tasks.size());
    }

    private static boolean isCompleted(WorkReport r) { return "COMPLETED".equalsIgnoreCase(r.getStatus()); }

    // ===== Đầu trang =====

    /** "x việc đang giao cho bạn · y việc chờ bạn chốt" — trong phạm vi user được thấy. */
    public Map<String, Long> headerCounters(List<WorkReport> scoped, String me) {
        Map<String, Long> m = new HashMap<>();
        m.put("assignedToMe", scoped.stream().filter(r -> WorkReportPersonalTaskList.isAssignedTo(r, me)).count());
        m.put("waitingMe", scoped.stream().filter(r -> WorkReportPersonalTaskList.isWaitingFor(r, me)).count());
        return m;
    }

    /** Bảng màu avatar / chip dự án — cùng thứ tự với lớp CSS .wr-c0 … .wr-c5. */
    static final String[] PALETTE = {"#ED1C24", "#1B2590", "#0E7D72", "#C2185B", "#B35400", "#6D28D9"};

    /** Màu cố định theo tên (không đổi giữa các lần tải trang), trả về chỉ số trong {@link #PALETTE}. */
    public static int colorOf(String name) {
        if (name == null || name.isBlank()) return 1;
        return Math.floorMod(name.trim().toLowerCase().hashCode(), PALETTE.length);
    }

    /** Map tên → chỉ số màu cho mọi người và dự án hiện trên trang. */
    public Map<String, Integer> colorMap(Collection<String> people, Collection<String> projects) {
        Map<String, Integer> m = new HashMap<>();
        people.forEach(p -> m.put(p, colorOf(p)));
        projects.forEach(p -> m.put(p, colorOf(p)));
        m.put("Dự án chung", colorOf("Dự án chung"));
        return m;
    }

    static String projectOf(WorkReport r) {
        String p = r.getProjectName();
        return p == null || p.trim().isEmpty() ? "Dự án chung" : p.trim();
    }

    private static LocalDateTime startOf(WorkReport r) {
        return r.getStartDate() != null ? r.getStartDate() : r.getCreatedAt();
    }

    private static Map<String, Long> count(List<WorkReport> reports, Function<WorkReport, String> key) {
        return reports.stream().collect(Collectors.groupingBy(r -> {
            String k = key.apply(r);
            return k == null || k.isBlank() ? "(Chưa giao)" : k;
        }, Collectors.counting()));
    }

    private static List<Bar> bars(List<String> order, Map<String, Long> n, Map<String, String> labels, Map<String, String> colors) {
        long max = Math.max(1, order.stream().mapToLong(k -> n.getOrDefault(k, 0L)).max().orElse(1));
        return order.stream().map(k -> {
            long c = n.getOrDefault(k, 0L);
            return new Bar(labels.getOrDefault(k, k), c, (int) Math.round(100.0 * c / max), colors.getOrDefault(k, "#1B2590"));
        }).collect(Collectors.toList());
    }
}
