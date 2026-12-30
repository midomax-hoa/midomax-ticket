package vn.midomax.helpdesk;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Trang Dự án: danh sách, điều lệ, đổi tên, đóng / mở lại (thành viên: WorkProjectMemberController).
 * WorkProjectService không kiểm quyền ĐỌC nên trang chi tiết kiểm ở đây: thành viên dự án hoặc Admin.
 */
@Controller
@RequestMapping("/work-reports/projects")
public class WorkProjectController {

    private static final List<String> TABS = List.of("charter", "members", "sprint", "daily", "meetings");

    private final WorkProjectService projects;
    private final WorkProjectPageViewBuilder views;
    private final WorkReportTimelineAndDashboardViewBuilder colors;
    private final AppUserRepository users;
    private final WorkSprintPageViewBuilder sprintViews;
    private final WorkMeetingPageViewBuilder meetingViews;
    private final WorkProjectNotices notices;
    private final WorkDailyNotePageViewBuilder dailyViews;
    private final WorkReportPageFrame frame;

    public WorkProjectController(WorkProjectService projects, WorkProjectPageViewBuilder views,
                                 WorkReportTimelineAndDashboardViewBuilder colors, AppUserRepository users,
                                 WorkSprintPageViewBuilder sprintViews, WorkMeetingPageViewBuilder meetingViews,
                                 WorkProjectNotices notices, WorkDailyNotePageViewBuilder dailyViews,
                                 WorkReportPageFrame frame) {
        this.frame = frame;
        this.dailyViews = dailyViews;
        this.projects = projects;
        this.views = views;
        this.colors = colors;
        this.users = users;
        this.sprintViews = sprintViews;
        this.meetingViews = meetingViews;
        this.notices = notices;
    }

    @GetMapping
    public String list(Authentication auth, Model model) {
        String me = WorkReportController.currentHandle(auth);
        boolean admin = isAdmin(auth);
        List<AppUser> all = users.findAll();
        WorkReportPeopleNames people = WorkReportPeopleNames.of(all);
        List<WorkReport> visible = views.visibleTasks(me);
        List<WorkReport> roots = WorkProjectPageViewBuilder.rootsOf(visible);
        List<WorkProject> mine = projects.projectsOf(me);
        model.addAttribute("cards", views.cards(mine, me, roots, people));
        if (admin) {
            Set<Long> mineIds = mine.stream().map(WorkProject::getId).collect(Collectors.toSet());
            model.addAttribute("otherCards", views.cards(projects.allProjects().stream()
                    .filter(p -> !mineIds.contains(p.getId())).collect(Collectors.toList()), me, roots, people));
        }
        model.addAttribute("unsetNames", views.unsetNames(roots, me, admin));
        frame.applyToProjectPage(visible, all, people, me, model);
        return "work-projects";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable("id") Long id,
                         @RequestParam(name = "tab", defaultValue = "charter") String tab,
                         @RequestParam(name = "edit", defaultValue = "false") boolean edit,
                         @RequestParam(name = "date", required = false) String date,
                         Authentication auth, Model model, RedirectAttributes redirect) {
        String me = WorkReportController.currentHandle(auth);
        boolean admin = isAdmin(auth);
        WorkProject project = projects.find(id);
        WorkProjectRole role = projects.roleOf(id, me);
        if (role == null && !admin) {
            redirect.addFlashAttribute("errorMessage",
                    "Bạn không thuộc dự án này nên không mở được. Hãy nhờ Product Owner thêm bạn vào dự án.");
            return "redirect:/work-reports/projects";
        }
        String current = TABS.contains(tab) ? tab : "charter";
        boolean canConfigure = admin || (role != null && role.canConfigure());
        List<AppUser> all = users.findAll();
        WorkReportPeopleNames people = WorkReportPeopleNames.of(all);
        model.addAttribute("project", project);
        model.addAttribute("role", role);
        model.addAttribute("tab", current);
        model.addAttribute("canConfigure", canConfigure);
        model.addAttribute("canManage", role != null && role.canManageWork()); // sprint, lịch họp
        List<WorkReport> visible = views.visibleTasks(me);
        if (canConfigure && !project.isClosed()) {
            model.addAttribute("closeWarning", meetingViews.closeWarning(id, role != null && role.canManageWork()));
        }
        if (role != null) model.addAttribute("boardNames", views.boardNames(project, visible));
        if ("charter".equals(current)) {
            // Vừa lưu lỗi thì charterForm (flash) giữ những gì đã gõ
            boolean failed = model.containsAttribute("charterForm");
            if (!failed) model.addAttribute("charterForm", formOf(project));
            model.addAttribute("editing", canConfigure && !project.isClosed() && (edit || failed));
        } else if ("members".equals(current)) {
            List<WorkProjectPageViewBuilder.Member> members = views.members(id, all, people);
            model.addAttribute("members", members);
            model.addAttribute("roles", WorkProjectRole.values());
            model.addAttribute("wrColors", colors.colorMap(members.stream()
                    .map(WorkProjectPageViewBuilder.Member::handle).collect(Collectors.toList()), List.of()));
            if (canConfigure && !project.isClosed()) {
                model.addAttribute("candidates", views.candidates(members, all, people));
            }
        } else if ("sprint".equals(current) && role != null) { // Admin ngoài dự án: không nạp gì, trang chỉ hiện lời giải thích
            model.addAllAttributes(sprintViews.tab(project, me));
            model.addAttribute("sprintPeople", views.members(id, all, people)); // chọn người làm khi thêm việc
        } else if ("daily".equals(current) && role != null) {
            model.addAllAttributes(dailyViews.tab(project, me, WorkDailyNotePageViewBuilder.day(date), people));
        } else if ("meetings".equals(current) && role != null) {
            model.addAllAttributes(meetingViews.tab(project, people));
        }
        frame.applyToProjectPage(visible, all, people, me, model);
        return "work-project-detail";
    }

    @PostMapping
    public String create(@RequestParam("name") String name,
                         @RequestParam(name = "goal", required = false) String goal,
                         Authentication auth, RedirectAttributes redirect) {
        String me = WorkReportController.currentHandle(auth);
        boolean admin = isAdmin(auth);
        try {
            WorkProject p = projects.create(name, new WorkProjectService.Charter(goal, null, null, null, null, null, null), me, admin);
            if (admin) notices.setUpOverExistingTasks(p, me);
            redirect.addFlashAttribute("successMessage", "Đã lập dự án \"" + p.getName()
                    + "\". Bạn là Product Owner — hãy điền điều lệ và thêm thành viên.");
            return "redirect:/work-reports/projects/" + p.getId();
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
            redirect.addFlashAttribute("createName", name);
            redirect.addFlashAttribute("createGoal", goal);
            return "redirect:/work-reports/projects";
        }
    }

    @PostMapping("/{id}/charter")
    public String charter(@PathVariable("id") Long id, @RequestParam Map<String, String> form,
                          Authentication auth, RedirectAttributes redirect) {
        try {
            projects.updateCharter(id, new WorkProjectService.Charter(form.get("goal"), form.get("scope"),
                            form.get("successCriteria"), form.get("risks"), form.get("charterUrl"),
                            date(form.get("startDate")), date(form.get("endDate"))),
                    WorkReportController.currentHandle(auth), isAdmin(auth));
            redirect.addFlashAttribute("successMessage", "Đã lưu điều lệ dự án.");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
            redirect.addFlashAttribute("charterForm", new HashMap<>(form));
        }
        return "redirect:/work-reports/projects/" + id + "?tab=charter";
    }

    @PostMapping("/{id}/rename")
    public String rename(@PathVariable("id") Long id, @RequestParam("name") String name,
                         Authentication auth, RedirectAttributes redirect) {
        try {
            projects.rename(id, name, WorkReportController.currentHandle(auth), isAdmin(auth));
            redirect.addFlashAttribute("successMessage", "Đã đổi tên dự án.");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
            redirect.addFlashAttribute("renameName", name);
        }
        return "redirect:/work-reports/projects/" + id;
    }

    @PostMapping("/{id}/close")
    public String close(@PathVariable("id") Long id, @RequestParam("closed") boolean closed,
                        Authentication auth, RedirectAttributes redirect) {
        projects.setClosed(id, closed, WorkReportController.currentHandle(auth), isAdmin(auth));
        redirect.addFlashAttribute("successMessage", closed ? "Đã đóng dự án." : "Đã mở lại dự án.");
        return "redirect:/work-reports/projects/" + id;
    }

    static boolean isAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    static LocalDate date(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalStateException("Ngày \"" + raw + "\" không hợp lệ.");
        }
    }

    private static Map<String, String> formOf(WorkProject p) {
        Map<String, String> m = new HashMap<>();
        m.put("goal", p.getGoal());
        m.put("scope", p.getScope());
        m.put("successCriteria", p.getSuccessCriteria());
        m.put("risks", p.getRisks());
        m.put("charterUrl", p.getCharterUrl());
        m.put("startDate", p.getStartDate() == null ? "" : p.getStartDate().toString());
        m.put("endDate", p.getEndDate() == null ? "" : p.getEndDate().toString());
        return m;
    }
}
