package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** Dữ liệu tab Sprint ở trang dự án. KHÔNG kiểm vai trò: controller chỉ gọi khi người xem ở trong dự án. */
@Component
public class WorkSprintPageViewBuilder {

    /** unfinished: số việc phải chọn chỗ đi khi đóng sprint; burndown null = chưa vẽ được. */
    public record Card(WorkSprint sprint, WorkSprintSummary summary, List<WorkReport> tasks, long unfinished,
                       WorkSprintBurndown burndown) {}

    private final WorkSprintRepository sprints;
    private final WorkReportService reports;
    private final WorkProjectAccess access;
    private final WorkReportTimelineAndDashboardViewBuilder colors;

    WorkSprintPageViewBuilder(WorkSprintRepository sprints, WorkReportService reports, WorkProjectAccess access,
                              WorkReportTimelineAndDashboardViewBuilder colors) {
        this.sprints = sprints;
        this.reports = reports;
        this.access = access;
        this.colors = colors;
    }

    Map<String, Object> tab(WorkProject project, String me) {
        LocalDate today = LocalDate.now();
        List<WorkReport> all = reports.getAllReports();
        WorkProjectAccess.Scope scope = access.scopeOf(me);
        Set<Long> visible = WorkReportVisibility.visibleIds(all, me, scope);
        List<WorkReport> roots = all.stream().filter(r -> visible.contains(r.getId()) && WorkSprintTasks.inProject(r, project))
                .sorted(Comparator.comparing(WorkSprintTasks::isDone).thenComparing(WorkReport::isBacklog)
                        .thenComparing(WorkReport::getId, Comparator.reverseOrder())).toList();

        List<WorkSprint> list = sprints.findByProjectIdOrderByIdAsc(project.getId()).stream().sorted(WorkSprintSummary.ORDER).toList();
        List<Card> cards = list.stream().map(s -> {
            List<WorkReport> tasks = WorkSprintTasks.rootsOf(s, project, roots);
            return new Card(s, WorkSprintSummary.of(s, project, tasks, today), tasks,
                    tasks.stream().filter(t -> !WorkSprintTasks.isDone(t)).count(), WorkSprintBurndown.of(s, tasks, today));
        }).toList();

        // Việc dở còn dính sprint đã đóng (bị mở lại sau khi đóng) cũng phải xếp lại
        Set<Long> openIds = list.stream().filter(s -> !WorkSprint.CLOSED.equals(s.getStatus())).map(WorkSprint::getId).collect(Collectors.toSet());
        Map<String, Object> m = new HashMap<>();
        m.put("sprintCards", cards);
        m.put("projectHasTasks", !roots.isEmpty());
        m.put("openSprints", list.stream().filter(s -> openIds.contains(s.getId())).toList());
        m.put("plannedSprints", list.stream().filter(s -> WorkSprint.PLANNED.equals(s.getStatus())).toList());
        m.put("sprintRunning", list.stream().anyMatch(s -> WorkSprint.ACTIVE.equals(s.getStatus())));
        m.put("unplannedTasks", roots.stream().filter(r -> !WorkSprintTasks.isDone(r) && !openIds.contains(r.getSprintId())).toList());
        m.put("editableTaskIds", WorkReportVisibility.editableIds(all, me, scope));
        m.put("wrColors", colors.colorMap(roots.stream().map(WorkReport::getAssignee).filter(Objects::nonNull)
                .collect(Collectors.toSet()), List.of()));
        return m;
    }
}
