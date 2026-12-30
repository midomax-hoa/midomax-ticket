package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Biểu đồ việc còn lại và dòng tóm tắt sprint: hàm thuần, không cần DB. */
class WorkSprintBurndownTest {

    private static final LocalDate START = LocalDate.of(2027, 1, 5), END = LocalDate.of(2027, 1, 8);

    private static WorkSprint sprint(String status) {
        WorkSprint s = new WorkSprint();
        s.setName("Sprint 1");
        s.setStatus(status);
        s.setStartDate(START);
        s.setEndDate(END);
        return s;
    }

    private static WorkReport done(LocalDateTime at) {
        WorkReport r = open(100);
        r.setStatus("COMPLETED");
        r.setCompletedAt(at);
        return r;
    }

    private static WorkReport open(int progress) {
        WorkReport r = new WorkReport();
        r.setStatus("PROGRESS");
        r.setProgressPercentage(progress);
        return r;
    }

    private static List<Integer> remaining(WorkSprintBurndown b) {
        return b.points().stream().map(WorkSprintBurndown.Point::remaining).toList();
    }

    @Test
    void countsRemainingTasksAtEndOfEachDayUpToToday() {
        WorkReport waiting = open(100); // 100% nhưng chưa Hoàn thành thì vẫn là việc còn lại
        waiting.setCompletedAt(START.atTime(8, 0));
        WorkSprintBurndown b = WorkSprintBurndown.of(sprint(WorkSprint.ACTIVE), List.of(
                done(START.minusDays(3).atTime(9, 0)),   // xong trước sprint: trừ từ mốc đầu
                done(START.atTime(23, 59)), done(START.plusDays(1).atStartOfDay()),
                open(50), waiting), START.plusDays(2));
        assertThat(remaining(b)).containsExactly(4, 3, 2, 2);
        assertThat(b.total()).isEqualTo(5);
        assertThat(b.axisDays()).isEqualTo(4);
        assertThat(b.isOverrun()).isFalse();
        assertThat(b.getActualLine()).startsWith("30.0,43.2").contains(" 270.0,");
        assertThat(b.getIdealLine()).isEqualTo("30.0,43.2 350.0,160.0");
        assertThat(b.getAltText()).contains("đầu sprint còn 4 trên 5 việc", "đến 07/01 còn 2 việc", "08/01");
    }

    @Test
    void axisGrowsWhenSprintIsLate() {
        WorkSprintBurndown b = WorkSprintBurndown.of(sprint(WorkSprint.ACTIVE), List.of(open(0)), END.plusDays(4));
        assertThat(b.isOverrun()).isTrue();
        assertThat(b.axisDays()).isEqualTo(8);
        assertThat(b.plannedDays()).isEqualTo(4);
        assertThat(b.getEndX()).isEqualTo(190.0);
        assertThat(b.getX(b.getLast())).isEqualTo(350.0);
    }

    @Test
    void startedEarlyHasOnlyTheOpeningPoint() {
        WorkSprintBurndown b = WorkSprintBurndown.of(sprint(WorkSprint.ACTIVE), List.of(open(0), open(0)), START.minusDays(2));
        assertThat(remaining(b)).containsExactly(2);
        assertThat(b.getAltText()).contains("đến nay còn 2 việc");
    }

    @Test
    void closedSprintUsesStoredCounts() {
        WorkSprint s = sprint(WorkSprint.CLOSED);
        s.setClosedAt(END.atTime(17, 0));
        s.setClosedDone(2);
        s.setClosedTotal(5); // 3 việc chưa xong đã chuyển đi nơi khác
        // Một việc bị mở lại sau khi đóng nên chỉ còn 1 việc xong trong danh sách: số cuối vẫn theo lúc đóng
        WorkSprintBurndown b = WorkSprintBurndown.of(s, List.of(done(START.atTime(10, 0)), open(90)), END.plusDays(30));
        assertThat(remaining(b)).containsExactly(5, 4, 4, 4, 3);
        assertThat(b.getVerdict()).isEqualTo("Sprint đã đóng khi còn 3 việc chưa xong.");
    }

    private static String verdict(LocalDate today, WorkReport... tasks) {
        return WorkSprintBurndown.of(sprint(WorkSprint.ACTIVE), List.of(tasks), today).getVerdict();
    }

    @Test
    void verdictSaysInWordsWhatTheChartShows() {
        WorkReport first = done(START.atTime(9, 0)), second = done(START.plusDays(1).atTime(9, 0));
        assertThat(verdict(START.plusDays(2), first, second)).isEqualTo("Đã xong hết 2 việc, sớm 2 ngày.");
        assertThat(verdict(END.plusDays(9), first, done(END.atTime(9, 0)))).isEqualTo("Đã xong hết 2 việc, đúng hạn.");
        assertThat(verdict(END.plusDays(9), first, done(END.plusDays(3).atTime(9, 0)))).isEqualTo("Đã xong hết 2 việc, trễ 3 ngày.");
        assertThat(verdict(END.plusDays(2), first, open(0))).isEqualTo("Còn 1 việc, đã quá ngày kết thúc 2 ngày.");
        // 4 việc trong 4 ngày: kế hoạch mỗi ngày một việc
        assertThat(verdict(START, open(0), open(0), open(0), open(0))).as("ngày đầu chưa xong gì vẫn là đúng kế hoạch").isEqualTo("Còn 4 việc, đang đúng kế hoạch.");
        assertThat(verdict(START.plusDays(1), open(0), open(0), open(0), open(0))).isEqualTo("Còn 4 việc, đang chậm hơn kế hoạch.");
        assertThat(verdict(START, first, done(START.atTime(10, 0)), open(0), open(0))).isEqualTo("Còn 2 việc, đang nhanh hơn kế hoạch.");
        assertThat(verdict(START.minusDays(2), open(0))).as("bắt đầu sớm hơn ngày dự kiến").isEqualTo("Còn 1 việc, đang đúng kế hoạch.");
    }

    @Test
    void nothingToDrawWithoutDatesTasksOrStart() {
        WorkSprint noDates = sprint(WorkSprint.ACTIVE);
        noDates.setEndDate(null);
        assertThat(WorkSprintBurndown.of(noDates, List.of(open(0)), START)).isNull();
        assertThat(WorkSprintBurndown.of(sprint(WorkSprint.ACTIVE), List.of(), START)).isNull();
        assertThat(WorkSprintBurndown.of(sprint(WorkSprint.PLANNED), List.of(open(0)), START)).isNull();
    }

    @Test
    void summaryTellsTimeLeftInPlainWords() {
        WorkProject p = new WorkProject();
        p.setName("Dự án");
        WorkSprint s = sprint(WorkSprint.ACTIVE);
        assertThat(WorkSprintSummary.timeText(s, END.minusDays(3))).isEqualTo("còn 3 ngày");
        assertThat(WorkSprintSummary.timeText(s, END)).isEqualTo("hôm nay là ngày cuối");
        assertThat(WorkSprintSummary.timeText(s, END.plusDays(2))).isEqualTo("trễ 2 ngày");
        assertThat(WorkSprintSummary.timeText(sprint(WorkSprint.PLANNED), START.minusDays(5))).isEqualTo("bắt đầu sau 5 ngày");
        assertThat(WorkSprintSummary.dates(s, START)).isEqualTo("05/01–08/01");
        assertThat(WorkSprintSummary.dates(s, START.minusYears(1))).isEqualTo("05/01/2027–08/01/2027");

        WorkSprintSummary sum = WorkSprintSummary.of(s, p, List.of(done(START.atTime(9, 0)), open(40)), END.plusDays(1));
        assertThat(sum).extracting(WorkSprintSummary::done, WorkSprintSummary::total, WorkSprintSummary::pct, WorkSprintSummary::late)
                .containsExactly(1, 2, 70, true);
        assertThat(WorkSprintSummary.of(s, p, List.of(), START)).extracting(WorkSprintSummary::total, WorkSprintSummary::pct).containsExactly(0, 0);

        WorkSprint closed = sprint(WorkSprint.CLOSED);
        closed.setClosedDone(3);
        closed.setClosedTotal(4);
        assertThat(WorkSprintSummary.of(closed, p, List.of(), END)).extracting(WorkSprintSummary::done, WorkSprintSummary::total,
                WorkSprintSummary::pct, WorkSprintSummary::open).containsExactly(3, 4, 75, false);
    }

    /** Ngày sai đã nằm sẵn trong DB: không vẽ, để tab Sprint vẫn mở được mà sửa ngày. */
    @Test
    void badStoredDatesDrawNothing() {
        WorkSprint s = sprint(WorkSprint.ACTIVE);
        s.setStartDate(START.minusYears(1001));
        s.setEndDate(END.minusYears(1001));
        assertThat(WorkSprintBurndown.of(s, List.of(open(0)), END)).isNull();
        s.setStartDate(START);
        s.setEndDate(END.plusYears(18_000));
        assertThat(WorkSprintBurndown.of(s, List.of(open(0)), END)).isNull();
        s.setEndDate(START.minusDays(1));
        assertThat(WorkSprintBurndown.of(s, List.of(open(0)), END)).isNull();
    }
}
