package vn.midomax.helpdesk;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Sprint trên trang Theo dõi công việc: bộ lọc ?sprint=ID, dải tiến độ trên Bảng, nhãn sprint ở thẻ / dòng, ô chọn
 * sprint ở popup chi tiết và tab Backlog. Chỉ biết tới sprint của các dự án người xem THAM GIA (hai câu truy vấn cho
 * cả trang), nên ?sprint= của dự án khác không khớp gì và được bỏ qua như không lọc.
 */
@Component
class WorkReportSprintPageModel {

    private final WorkProjectService projects;
    private final WorkSprintRepository sprints;

    WorkReportSprintPageModel(WorkProjectService projects, WorkSprintRepository sprints) {
        this.projects = projects;
        this.sprints = sprints;
    }

    private record Mine(Map<Long, WorkProject> projects, List<WorkSprint> sprints) {}

    private record Picked(WorkSprint sprint, WorkProject project, List<WorkReport> roots, WorkReportProjectFilter filter) {}

    /** Bộ lọc dự án + sprint của request; đồng thời đưa vào model mọi thứ giao diện cần về sprint. visible: việc người xem được thấy. */
    WorkReportProjectFilter apply(HttpServletRequest request, String me, List<WorkReport> visible, Model model) {
        Mine mine = load(me);
        Picked picked = pick(request, mine, () -> visible);
        LocalDate today = LocalDate.now();
        Set<String> keys = picked.filter().names().stream().map(WorkProject::keyOf).collect(Collectors.toSet());
        Map<Long, String> names = new HashMap<>();
        mine.sprints().forEach(s -> names.put(s.getId(), s.getName()));
        model.addAttribute("sprintNames", names);
        // Danh sách để ghép link: rỗng thì tham số sprint không xuất hiện
        model.addAttribute("currentSprint", picked.sprint() == null ? List.of() : List.of(picked.sprint().getId()));
        model.addAttribute("sprintBar", picked.sprint() == null ? null
                : WorkSprintSummary.of(picked.sprint(), picked.project(), picked.roots(), today));
        model.addAttribute("sprintOptions", mine.sprints().stream()
                .filter(s -> keys.isEmpty() || keys.contains(mine.projects().get(s.getProjectId()).getNameKey()))
                .map(s -> WorkSprintSummary.of(s, mine.projects().get(s.getProjectId()), List.of(), today)).toList());
        return picked.filter();
    }

    /** Chỉ bộ lọc, cho xuất Excel. visible chỉ được gọi khi thật sự lọc sprint. */
    WorkReportProjectFilter filter(HttpServletRequest request, String me, Supplier<List<WorkReport>> visible) {
        return idOf(request) == null ? WorkReportProjectFilter.of(request.getParameterValues("project"))
                : pick(request, load(me), visible).filter();
    }

    private Mine load(String me) {
        Map<Long, WorkProject> byId = projects.projectsOf(me).stream()
                .collect(Collectors.toMap(WorkProject::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        return new Mine(byId, byId.isEmpty() ? List.of()
                : sprints.findByProjectIdIn(byId.keySet()).stream().sorted(WorkSprintSummary.ORDER).toList());
    }

    /** Sprint quyết định dự án: đang lọc sprint thì bộ lọc dự án luôn là dự án của sprint; chọn thêm dự án khác → bỏ sprint. */
    private static Picked pick(HttpServletRequest request, Mine mine, Supplier<List<WorkReport>> visible) {
        String[] raw = request.getParameterValues("project");
        WorkReportProjectFilter byProject = WorkReportProjectFilter.of(raw);
        Picked none = new Picked(null, null, List.of(), byProject);
        Long id = idOf(request);
        WorkSprint sprint = id == null ? null : mine.sprints().stream().filter(s -> s.getId().equals(id)).findFirst().orElse(null);
        if (sprint == null) return none;
        // project= để trống: form lọc dự án được gửi mà không tick gì, tức muốn xem mọi dự án
        if (raw != null && Arrays.stream(raw).allMatch(String::isBlank)) return none;
        WorkProject project = mine.projects().get(sprint.getProjectId());
        if (byProject.names().stream().anyMatch(n -> !WorkProject.keyOf(n).equals(project.getNameKey()))) return none;

        List<WorkReport> all = visible.get();
        List<WorkReport> roots = WorkSprintTasks.rootsOf(sprint, project, all);
        // Mọi cách viết tên dự án (hoa / thường), để bỏ sprint rồi thì bộ lọc dự án vẫn ra đủ việc
        List<String> names = all.stream().filter(r -> WorkSprintTasks.inProject(r, project))
                .map(WorkReportTimelineAndDashboardViewBuilder::projectOf).distinct().toList();
        return new Picked(sprint, project, roots, new WorkReportProjectFilter(
                names.isEmpty() ? List.of(project.getName()) : names, WorkSprintTasks.withDescendants(roots, all)));
    }

    private static Long idOf(HttpServletRequest request) {
        String raw = request.getParameter("sprint");
        return raw != null && raw.trim().matches("\\d{1,18}") ? Long.valueOf(raw.trim()) : null;
    }

    /** Tab Backlog: mỗi việc mình sửa được → các sprint chưa đóng của dự án đó. Việc không có thì không có nút. */
    Map<Long, List<WorkSprint>> backlogChoices(List<WorkReport> items, String me, Set<Long> editable) {
        Mine mine = load(me);
        Map<String, List<WorkSprint>> open = mine.sprints().stream()
                .filter(s -> !WorkSprint.CLOSED.equals(s.getStatus()) && !mine.projects().get(s.getProjectId()).isClosed())
                .collect(Collectors.groupingBy(s -> mine.projects().get(s.getProjectId()).getNameKey()));
        Map<Long, List<WorkSprint>> choices = new HashMap<>();
        for (WorkReport r : items) {
            List<WorkSprint> list = open.get(WorkProject.keyOf(r.getProjectName()));
            if (list != null && editable.contains(r.getId())) choices.put(r.getId(), list);
        }
        return choices;
    }

    /** Ô chọn sprint ở popup chi tiết; null = không hiện (việc con, dự án chưa lập / chưa có sprint, người ngoài dự án). */
    Map<String, Object> choiceOf(WorkReport r, String me, boolean canEdit) {
        WorkProject project = WorkSprintTasks.isRoot(r) ? projects.findByName(r.getProjectName()) : null;
        if (project == null || projects.roleOf(project.getId(), me) == null) return null;
        List<Map<String, Object>> options = sprints.findByProjectIdOrderByIdAsc(project.getId()).stream()
                .filter(s -> !WorkSprint.CLOSED.equals(s.getStatus()) || s.getId().equals(r.getSprintId()))
                .sorted(WorkSprintSummary.ORDER)
                .map(s -> Map.<String, Object>of("id", s.getId(), "name", s.getName(), "status", WorkSprintSummary.statusText(s),
                        "closed", WorkSprint.CLOSED.equals(s.getStatus()))).toList();
        if (options.isEmpty()) return null;
        Map<String, Object> m = new HashMap<>();
        m.put("current", r.getSprintId());
        m.put("options", options);
        // Việc đã xong trong sprint đã đóng thì ở lại đó (WorkSprintService cũng chặn)
        boolean kept = WorkSprintTasks.isDone(r) && options.stream()
                .anyMatch(o -> o.get("id").equals(r.getSprintId()) && o.get("closed").equals(true));
        m.put("canEdit", canEdit && !project.isClosed() && !kept);
        return m;
    }
}
