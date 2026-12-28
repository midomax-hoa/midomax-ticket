package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Dữ liệu chế độ Timeline / Dashboard / bộ đếm đầu trang của Báo cáo công việc. */
class WorkReportTimelineAndDashboardViewBuilderTest {

    private final WorkReportTimelineAndDashboardViewBuilder builder = new WorkReportTimelineAndDashboardViewBuilder();
    private final LocalDate today = LocalDate.of(2026, 12, 7);

    private WorkReport report(long id, Long parentId, String status, LocalDateTime start, LocalDateTime due) {
        WorkReport r = new WorkReport();
        r.setId(id);
        r.setParentId(parentId);
        r.setTaskTitle("Việc " + id);
        r.setProjectName("Dự án A");
        r.setAssignee("khoa");
        r.setCreatedBy("admin");
        r.setStatus(status);
        r.setStartDate(start);
        r.setDueDate(due);
        return r;
    }

    @Test
    void timelineDefaultWindowStartsSevenDaysBeforeTodayAndMarksToday() {
        WorkReport near = report(1, null, "PROGRESS", LocalDateTime.of(2026, 12, 5, 8, 0), LocalDateTime.of(2026, 12, 10, 17, 0));
        var tl = builder.buildTimeline(List.of(near), List.of(near), today);
        assertThat(tl.days()).hasSize(24);                         // 30/11 → 23/12
        assertThat(tl.days().get(0).label()).isEqualTo("30/11");   // ô đầu có tháng
        assertThat(tl.days().get(1).label()).isEqualTo("1/12");    // ngày 1 có tháng
        assertThat(tl.days().get(2).label()).isEqualTo("2");
        assertThat(tl.todayIndex()).isEqualTo(7);
        assertThat(tl.days().get(7).today()).isTrue();
        assertThat(tl.days().get(7).dow()).isEqualTo("T2");
        assertThat(tl.days().get(6).weekend()).isTrue();           // CN 06/12
    }

    @Test
    void timelineBarSpansStartToDueAndChildrenFollowParent() {
        WorkReport parent = report(1, null, "PROGRESS", LocalDateTime.of(2026, 12, 5, 8, 0), LocalDateTime.of(2026, 12, 10, 17, 0));
        WorkReport kid = report(2, 1L, "COMPLETED", null, LocalDateTime.of(2026, 12, 6, 17, 0));
        WorkReport noDue = report(3, null, "PLANNING", LocalDateTime.of(2026, 12, 3, 8, 0), null);

        var groups = builder.buildTimeline(List.of(parent, noDue), List.of(parent, kid, noDue), today).groups();
        assertThat(groups).hasSize(1);
        var rows = groups.get(0).rows();
        var p = rows.stream().filter(r -> r.id() == 1L).findFirst().orElseThrow();
        assertThat(p.offset()).isEqualTo(5);   // 05/12 là ô thứ 6 (từ 30/11)
        assertThat(p.span()).isEqualTo(6);     // 05 → 10/12
        assertThat(p.kidsTotal()).isEqualTo(1);
        assertThat(p.kidsDone()).isEqualTo(1);
        assertThat(rows.get(rows.indexOf(p) + 1).isChild()).isTrue();
        // Chưa có hạn: vẫn vẽ thanh sọc từ ngày bắt đầu (03/12) tới hôm nay (07/12)
        var nd = rows.stream().filter(r -> r.id() == 3L).findFirst().orElseThrow();
        assertThat(nd.barClass()).isEqualTo("nodue");
        assertThat(nd.offset()).isEqualTo(3);
        assertThat(nd.span()).isEqualTo(5);
    }

    @Test
    void timelineWindowGrowsToOldOverdueWorkAndBarRunsToToday() {
        WorkReport late = report(1, null, "PROGRESS", LocalDateTime.of(2026, 9, 20, 8, 0), LocalDateTime.of(2026, 9, 26, 17, 0));
        var tl = builder.buildTimeline(List.of(late), List.of(late), today);
        assertThat(tl.days().get(0).label()).isEqualTo("20/9");
        var row = tl.groups().get(0).rows().get(0);
        assertThat(row.barClass()).isEqualTo("over");
        assertThat(row.offset()).isZero();
        assertThat(row.offset() + row.span() - 1).isEqualTo(tl.todayIndex()); // quá hạn: kéo tới hôm nay
    }

    @Test
    void dashboardCountsIncludeChildrenAndSla() {
        WorkReport overdue = report(1, null, "PROGRESS", null, LocalDateTime.now().minusDays(1));
        WorkReport done = report(2, 1L, "COMPLETED", null, null);
        WorkReport open = report(3, null, "PLANNING", null, null);
        open.setAssignee("linh");
        List<WorkReport> all = List.of(overdue, done, open);

        Map<String, Long> totals = builder.dashboardTotals(all);
        assertThat(totals).containsEntry("total", 3L).containsEntry("overdue", 1L).containsEntry("completed", 1L);
        assertThat(builder.byStatus(all)).extracting(WorkReportTimelineAndDashboardViewBuilder.Bar::count).containsExactly(1L, 1L, 1L);
        assertThat(builder.byKey(all, WorkReport::getAssignee).get(0).label()).isEqualTo("khoa");
        assertThat(builder.bySla(all)).extracting(WorkReportTimelineAndDashboardViewBuilder.Bar::label)
                .containsExactly("Đúng hạn", "Trễ hẹn", "Quá hạn", "Chưa kết thúc");
        assertThat(builder.donutGradient(builder.byKey(all, WorkReportTimelineAndDashboardViewBuilder::projectOf)))
                .contains("0.00% 100.00%");
    }

    @Test
    void projectProgressAveragesParentTasksAndNeverShows100WhileUnfinished() {
        WorkReport done = report(1, null, "COMPLETED", null, null);
        WorkReport half = report(2, null, "PROGRESS", null, null);
        half.setProgressPercentage(50);
        WorkReport kid = report(3, 2L, "PLANNING", null, null);          // đã gom vào việc cha → không tính lại
        WorkReport other = report(4, null, "PROGRESS", null, null);
        other.setProjectName(" ");
        other.setProgressPercentage(100);                                // 100% nhưng chưa chốt hoàn thành
        var map = builder.projectProgress(List.of(done, half, kid, other));
        assertThat(map.get("Dự án A")).isEqualTo(new WorkReportTimelineAndDashboardViewBuilder.ProjectProgress(75, 1, 2));
        assertThat(map.get("Dự án chung").pct()).isEqualTo(99);
        assertThat(builder.projectProgress(List.of(done)).get("Dự án A").pct()).isEqualTo(100);
    }

    @Test
    void headerCountersOnlyCountMyOpenAndAwaitingReports() {
        WorkReport mine = report(1, null, "PROGRESS", null, null);
        WorkReport mineDone = report(2, null, "COMPLETED", null, null);
        WorkReport waiting = report(3, null, "PROGRESS", null, null);
        waiting.setAssignee("linh");
        waiting.setProgressPercentage(WorkReport.AWAITING_CONFIRM_PROGRESS);
        Map<String, Long> c = builder.headerCounters(List.of(mine, mineDone, waiting), "khoa");
        assertThat(c).containsEntry("assignedToMe", 1L).containsEntry("waitingMe", 0L);
        assertThat(builder.headerCounters(List.of(waiting), "admin")).containsEntry("waitingMe", 1L);
    }

    @Test
    void colorIsStableAndInPalette() {
        assertThat(WorkReportTimelineAndDashboardViewBuilder.colorOf("Khoa")).isEqualTo(WorkReportTimelineAndDashboardViewBuilder.colorOf(" khoa "));
        assertThat(WorkReportTimelineAndDashboardViewBuilder.colorOf("admin")).isBetween(0, 5);
        assertThat(WorkReportTimelineAndDashboardViewBuilder.colorOf(null)).isEqualTo(1);
    }
}
