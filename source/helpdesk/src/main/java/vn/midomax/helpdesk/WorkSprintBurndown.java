package vn.midomax.helpdesk;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Biểu đồ việc còn lại (burndown): số việc cha chưa xong ở đầu sprint và cuối mỗi ngày, cạnh đường lý tưởng giảm đều
 * về 0 vào ngày kết thúc. Hàm thuần, vẽ bằng SVG ở fragments/work-project-sprint-card.html.
 * - Việc xong trước ngày bắt đầu: đã trừ ở mốc đầu sprint.
 * - Quá ngày kết thúc mà chưa đóng: trục ngày kéo dài tới hôm nay.
 * - Sprint đã đóng: tổng và điểm cuối lấy số chụp lúc đóng, vì việc chưa xong đã chuyển đi nơi khác.
 * - Việc thêm giữa chừng tính như có từ đầu (không lưu lịch sử xếp việc).
 */
public record WorkSprintBurndown(int total, List<Point> points, int axisDays, int plannedDays, boolean closed) {

    /** x: số ngày kể từ đầu sprint (0 = đầu ngày bắt đầu, 1 = cuối ngày bắt đầu…). */
    public record Point(int x, LocalDate date, int remaining) {
        public String getLabel() { return x == 0 ? "Đầu sprint" : "Cuối ngày " + WorkSprintBurndown.day(date); }
    }

    // Khung vẽ của SVG (viewBox 0 0 360 190)
    static final double LEFT = 30, RIGHT = 350, TOP = 14, BOTTOM = 160;

    /** Biểu đồ có một điểm mỗi ngày; dài hơn mức này chỉ có thể do ngày lưu sai (form đã chặn từ WorkSprintService). */
    static final int MAX_DAYS = 1100;

    /** null khi chưa vẽ được: chưa bắt đầu, thiếu ngày, ngày sai hoặc không có việc nào. */
    static WorkSprintBurndown of(WorkSprint s, List<WorkReport> tasks, LocalDate today) {
        LocalDate start = s.getStartDate(), end = s.getEndDate();
        boolean closed = WorkSprint.CLOSED.equals(s.getStatus());
        if (start == null || end == null || (!closed && !WorkSprint.ACTIVE.equals(s.getStatus()))) return null;
        int total = closed && s.getClosedTotal() != null ? s.getClosedTotal() : tasks.size();
        if (total == 0) return null;
        List<LocalDate> doneDays = tasks.stream().filter(WorkSprintTasks::isDone)
                .map(t -> dayDone(t, start)).toList();
        int finalLeft = closed && s.getClosedDone() != null ? Math.max(0, total - s.getClosedDone()) : 0;
        LocalDate last = closed && s.getClosedAt() != null ? s.getClosedAt().toLocalDate() : today;

        if (end.isBefore(start) || ChronoUnit.DAYS.between(start, end) > MAX_DAYS || ChronoUnit.DAYS.between(start, last) > MAX_DAYS) return null;

        List<Point> points = new ArrayList<>();
        points.add(new Point(0, start, left(total, finalLeft, doneDays, start.minusDays(1))));
        for (LocalDate d = start; !d.isAfter(last); d = d.plusDays(1)) {
            // Ngày đóng sprint: đúng bằng số đã chụp, kể cả khi sau đó có việc bị mở lại hoặc xoá
            int remaining = closed && d.equals(last) ? finalLeft : left(total, finalLeft, doneDays, d);
            points.add(new Point(points.size(), d, remaining));
        }
        int planned = (int) ChronoUnit.DAYS.between(start, end) + 1;
        return new WorkSprintBurndown(total, points, Math.max(planned, points.size() - 1), planned, closed);
    }

    private static int left(int total, int floor, List<LocalDate> doneDays, LocalDate until) {
        return Math.max(floor, total - (int) doneDays.stream().filter(d -> !d.isAfter(until)).count());
    }

    /** Việc cũ chưa có mốc hoàn thành thì lấy lần cập nhật cuối; không có gì thì coi như xong trước sprint. */
    private static LocalDate dayDone(WorkReport t, LocalDate start) {
        LocalDateTime at = t.getCompletedAt() != null ? t.getCompletedAt() : t.getUpdatedAt();
        return at == null ? start.minusDays(1) : at.toLocalDate();
    }

    // ===== Toạ độ cho SVG =====

    /** Đường thực tế, dạng "x,y x,y". */
    public String getActualLine() {
        return points.stream().map(p -> num(getX(p)) + "," + num(getY(p))).collect(Collectors.joining(" "));
    }

    /** Đường lý tưởng: từ số việc còn lại đầu sprint về 0 vào cuối ngày kết thúc. */
    public String getIdealLine() {
        return num(LEFT) + "," + num(y(points.get(0).remaining())) + " " + num(x(plannedDays)) + "," + num(BOTTOM);
    }

    public double getX(Point p) { return x(p.x()); }
    public double getY(Point p) { return y(p.remaining()); }
    public double getEndX() { return x(plannedDays); }

    public Point getLast() { return points.get(points.size() - 1); }

    public boolean isOverrun() { return axisDays > plannedDays; }

    public String getStartLabel() { return day(points.get(0).date()); }
    public String getEndLabel() { return day(points.get(0).date().plusDays(plannedDays - 1L)); }

    /** Một câu nói thay cho biểu đồ, để không cần đọc hình vẫn biết sprint đang nhanh hay chậm. */
    public String getVerdict() {
        int left = getLast().remaining();
        if (left == 0) {
            // Từ ngày nào thì không còn việc (x = 0: xong từ trước khi sprint bắt đầu)
            int finished = points.stream().filter(p -> p.remaining() > 0).mapToInt(Point::x).max().orElse(-1) + 1;
            int early = plannedDays - finished;
            return "Đã xong hết " + total + " việc" + (early > 0 ? ", sớm " + early + " ngày." : early < 0 ? ", trễ " + -early + " ngày." : ", đúng hạn.");
        }
        if (closed) return "Sprint đã đóng khi còn " + left + " việc chưa xong.";
        int x = getLast().x();
        if (x > plannedDays) return "Còn " + left + " việc, đã quá ngày kết thúc " + (x - plannedDays) + " ngày.";
        // Lệch chưa tới một việc thì coi như đúng kế hoạch. Hôm nay chưa hết nên chỉ coi là chậm khi so với cuối ngày hôm qua.
        if (left - planned(Math.max(0, x - 1)) >= 1) return "Còn " + left + " việc, đang chậm hơn kế hoạch.";
        if (planned(x) - left >= 1) return "Còn " + left + " việc, đang nhanh hơn kế hoạch.";
        return "Còn " + left + " việc, đang đúng kế hoạch.";
    }

    /** Số việc nên còn lại theo đường kế hoạch. */
    private double planned(int day) { return points.get(0).remaining() * (double) (plannedDays - day) / plannedDays; }

    /** Chữ thay thế cho người không nhìn được hình. */
    public String getAltText() {
        return "Biểu đồ việc còn lại: đầu sprint còn " + points.get(0).remaining() + " trên " + total + " việc, đến "
                + (points.size() == 1 ? "nay" : day(getLast().date())) + " còn " + getLast().remaining()
                + " việc. Kế hoạch là xong hết vào " + getEndLabel() + ".";
    }

    private double x(int days) { return LEFT + (RIGHT - LEFT) * days / axisDays; }
    private double y(int remaining) { return BOTTOM - (BOTTOM - TOP) * remaining / total; }

    private static String num(double v) { return String.format(Locale.ROOT, "%.1f", v); }
    private static String day(LocalDate d) { return d.format(DateTimeFormatter.ofPattern("dd/MM")); }
}
