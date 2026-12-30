package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Dữ liệu hiển thị cho trang Dự án. KHÔNG kiểm quyền — controller kiểm trước khi gọi. Mọi con số / tên công việc
 * chỉ lấy từ việc người xem được thấy (WorkReportVisibility), kể cả với Admin.
 */
@Component
public class WorkProjectPageViewBuilder {

    /** Thẻ dự án; myRole null = Admin ngoài dự án (không tính tiến độ). */
    public record Card(WorkProject project, WorkProjectRole myRole, String owners, String scrumMasters, int memberCount,
                WorkReportTimelineAndDashboardViewBuilder.ProjectProgress progress, String activeSprint) {}

    /** Tên đang dùng ở công việc nhưng chưa lập dự án; allowed = người xem được tự lập. */
    public record Unset(String name, boolean allowed) {}

    public record Member(String handle, String name, String department, WorkProjectRole role) {}

    public record Candidate(String handle, String name, String department) {}

    private final WorkProjectService projects;
    private final WorkProjectAccess access;
    private final WorkReportService reports;
    private final WorkSprintRepository sprints;
    private final WorkProjectMemberRepository memberRepository;

    WorkProjectPageViewBuilder(WorkProjectService projects, WorkProjectAccess access,
                               WorkReportService reports, WorkSprintRepository sprints,
                               WorkProjectMemberRepository memberRepository) {
        this.projects = projects;
        this.access = access;
        this.reports = reports;
        this.sprints = sprints;
        this.memberRepository = memberRepository;
    }

    /** Việc người này được thấy. */
    List<WorkReport> visibleTasks(String me) {
        return WorkReportVisibility.filter(reports.getAllReports(), me, access.scopeOf(me));
    }

    static List<WorkReport> rootsOf(List<WorkReport> tasks) {
        return tasks.stream()
                .filter(r -> r.getParentId() == null || r.getParentId() <= 0)
                .collect(Collectors.toList());
    }

    /** Mọi cách viết tên dự án ở các việc, vì bộ lọc dự án của Bảng so khớp đúng chữ. */
    List<String> boardNames(WorkProject project, List<WorkReport> visible) {
        List<String> names = rootsOf(visible).stream()
                .filter(r -> WorkProject.keyOf(r.getProjectName()).equals(project.getNameKey()))
                .map(WorkReportTimelineAndDashboardViewBuilder::projectOf)
                .distinct().collect(Collectors.toList());
        return names.isEmpty() ? List.of(project.getName()) : names;
    }

    /** Thành viên và sprint nạp một lần cho cả danh sách, không truy vấn theo từng dự án. */
    List<Card> cards(List<WorkProject> list, String me, List<WorkReport> roots, WorkReportPeopleNames people) {
        if (list.isEmpty()) return List.of();
        List<Long> ids = list.stream().map(WorkProject::getId).toList();
        Map<Long, List<WorkProjectMember>> membersOf = memberRepository.findByProjectIdIn(ids).stream()
                .sorted(Comparator.comparing(WorkProjectMember::getId)).collect(Collectors.groupingBy(WorkProjectMember::getProjectId));
        Map<Long, String> running = sprints.findByProjectIdIn(ids).stream().filter(s -> WorkSprint.ACTIVE.equals(s.getStatus()))
                .collect(Collectors.toMap(WorkSprint::getProjectId, WorkSprint::getName, (a, b) -> a));
        String handle = WorkReportPeopleNames.handleOf(me);
        // Việc "để sau" không tính vào tiến độ, như các chế độ xem của Theo dõi công việc
        Map<String, List<WorkReport>> tasks = WorkReportBacklogViewBuilder.excludeBacklog(roots).stream()
                .collect(Collectors.groupingBy(r -> WorkProject.keyOf(r.getProjectName())));
        return list.stream().map(p -> {
            List<WorkProjectMember> members = membersOf.getOrDefault(p.getId(), List.of());
            WorkProjectRole mine = members.stream().filter(m -> m.getHandle().equals(handle))
                    .map(WorkProjectMember::getRole).findFirst().orElse(null);
            List<WorkReport> own = mine == null ? null : tasks.get(p.getNameKey());
            return new Card(p, mine, namesOf(members, WorkProjectRole.PO, people),
                    namesOf(members, WorkProjectRole.SCRUM_MASTER, people), members.size(),
                    own == null ? null : WorkReportTimelineAndDashboardViewBuilder.progressOf(own),
                    running.get(p.getId()));
        }).collect(Collectors.toList());
    }

    List<Unset> unsetNames(List<WorkReport> roots, String me, boolean admin) {
        Set<String> setUp = projects.allProjects().stream().map(WorkProject::getNameKey).collect(Collectors.toSet());
        Map<String, String> names = new TreeMap<>(); // khoá tên → cách viết gặp đầu tiên
        for (WorkReport r : roots) {
            String key = WorkProject.keyOf(r.getProjectName());
            if (key.isEmpty() || setUp.contains(key)) continue;
            try {
                names.putIfAbsent(key, WorkProjectNameGuard.clean(r.getProjectName()));
            } catch (IllegalStateException reserved) {
                // "Dự án chung" và các tên không lập được thì không liệt kê
            }
        }
        if (names.isEmpty()) return List.of();
        Set<String> blocked = admin ? Set.of() : projects.namesOnlyAdminCanCreate(me);
        return names.entrySet().stream().map(e -> new Unset(e.getValue(), !blocked.contains(e.getKey())))
                .collect(Collectors.toList());
    }

    /** Thành viên, xếp theo vai trò (PO trước) rồi họ tên. */
    List<Member> members(Long projectId, List<AppUser> users, WorkReportPeopleNames people) {
        Map<String, String> departments = departments(users);
        Comparator<String> byName = people.byName();
        return projects.members(projectId).stream()
                .sorted(Comparator.comparing(WorkProjectMember::getRole)
                        .thenComparing(WorkProjectMember::getHandle, byName))
                .map(m -> new Member(m.getHandle(), people.name(m.getHandle()),
                        departments.getOrDefault(m.getHandle(), ""), m.getRole()))
                .collect(Collectors.toList());
    }

    /** Tài khoản chưa ở trong dự án, để chọn thêm. */
    List<Candidate> candidates(List<Member> members, List<AppUser> users, WorkReportPeopleNames people) {
        Map<String, String> departments = departments(users);
        Set<String> inside = members.stream().map(Member::handle).collect(Collectors.toSet());
        return departments.keySet().stream()
                .filter(h -> !inside.contains(h))
                .sorted(people.byName())
                .map(h -> new Candidate(h, people.name(h), departments.get(h)))
                .collect(Collectors.toList());
    }

    private static Map<String, String> departments(List<AppUser> users) {
        Map<String, String> m = new HashMap<>();
        for (AppUser u : users) {
            String handle = WorkReportPeopleNames.handleOf(u.getEmail());
            if (!handle.isEmpty()) m.putIfAbsent(handle, Objects.toString(u.getDepartment(), ""));
        }
        return m;
    }

    private static String namesOf(List<WorkProjectMember> members, WorkProjectRole role, WorkReportPeopleNames people) {
        return members.stream().filter(m -> m.getRole() == role).map(m -> people.name(m.getHandle()))
                .collect(Collectors.joining(", "));
    }
}
