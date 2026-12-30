package vn.midomax.helpdesk;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * Một dòng tóm tắt sprint cho người đọc: "05/01–16/01 · Xong 6/10 việc · 72% · còn 3 ngày".
 * Dùng chung cho tab Sprint, dải trên Bảng và các danh sách chọn sprint.
 */
public record WorkSprintSummary(Long id, String name, Long projectId, String projectName, String status, String statusText,
                                String dates, int done, int total, int pct, String timeText, boolean late, boolean open) {

    /** Đang chạy trước, rồi các sprint sắp tới theo ngày bắt đầu, sau cùng là sprint đã đóng (mới đóng lên trước). */
    static final Comparator<WorkSprint> ORDER = Comparator.<WorkSprint>comparingInt(s -> rank(s.getStatus()))
            .thenComparing(s -> WorkSprint.CLOSED.equals(s.getStatus()) ? null : s.getStartDate(), Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(WorkSprint::getClosedAt, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(WorkSprint::getId);

    /**
     * tasks: việc cha trong sprint. Sprint đã đóng dùng số chụp lúc đóng, vì việc chưa xong đã chuyển đi nơi khác —
     * phần trăm khi đó là tỉ lệ việc xong.
     */
    static WorkSprintSummary of(WorkSprint s, WorkProject p, List<WorkReport> tasks, LocalDate today) {
        int done, total, pct;
        if (WorkSprint.CLOSED.equals(s.getStatus()) && s.getClosedTotal() != null) {
            done = s.getClosedDone() == null ? 0 : s.getClosedDone();
            total = s.getClosedTotal();
            pct = total == 0 ? 0 : (int) Math.round(100.0 * done / total);
        } else {
            WorkReportTimelineAndDashboardViewBuilder.ProjectProgress progress = tasks.isEmpty() ? null
                    : WorkReportTimelineAndDashboardViewBuilder.progressOf(tasks);
            done = progress == null ? 0 : progress.done();
            total = tasks.size();
            pct = progress == null ? 0 : progress.pct();
        }
        return new WorkSprintSummary(s.getId(), s.getName(), p.getId(), p.getName(), s.getStatus(), statusText(s),
                dates(s, today), done, total, pct, timeText(s, today),
                WorkSprint.ACTIVE.equals(s.getStatus()) && s.getEndDate() != null && today.isAfter(s.getEndDate()),
                !WorkSprint.CLOSED.equals(s.getStatus()) && !p.isClosed());
    }

    static String statusText(WorkSprint s) {
        return WorkSprint.ACTIVE.equals(s.getStatus()) ? "Đang chạy" : WorkSprint.CLOSED.equals(s.getStatus()) ? "Đã đóng" : "Chưa bắt đầu";
    }

    /** "05/01–16/01"; khác năm nay thì ghi cả năm. */
    static String dates(WorkSprint s, LocalDate today) {
        if (s.getStartDate() == null && s.getEndDate() == null) return "Chưa đặt ngày";
        if (s.getEndDate() == null) return "Từ " + day(s.getStartDate(), today);
        if (s.getStartDate() == null) return "Đến " + day(s.getEndDate(), today);
        return day(s.getStartDate(), today) + "–" + day(s.getEndDate(), today);
    }

    static String timeText(WorkSprint s, LocalDate today) {
        if (WorkSprint.CLOSED.equals(s.getStatus())) {
            return s.getClosedAt() == null ? "đã đóng" : "đóng ngày " + day(s.getClosedAt().toLocalDate(), today);
        }
        if (WorkSprint.ACTIVE.equals(s.getStatus())) {
            if (s.getEndDate() == null) return "đang chạy";
            long left = ChronoUnit.DAYS.between(today, s.getEndDate());
            return left > 0 ? "còn " + left + " ngày" : left == 0 ? "hôm nay là ngày cuối" : "trễ " + -left + " ngày";
        }
        if (s.getStartDate() == null) return "chưa bắt đầu";
        long until = ChronoUnit.DAYS.between(today, s.getStartDate());
        return until > 0 ? "bắt đầu sau " + until + " ngày" : until == 0 ? "dự kiến bắt đầu hôm nay" : "quá ngày bắt đầu " + -until + " ngày";
    }

    private static String day(LocalDate d, LocalDate today) {
        return d.format(DateTimeFormatter.ofPattern(d.getYear() == today.getYear() ? "dd/MM" : "dd/MM/yyyy"));
    }

    private static int rank(String status) {
        return WorkSprint.ACTIVE.equals(status) ? 0 : WorkSprint.CLOSED.equals(status) ? 2 : 1;
    }
}
