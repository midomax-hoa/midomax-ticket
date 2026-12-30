package vn.midomax.helpdesk;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** Thêm, đổi vai trò, gỡ thành viên dự án. Quyền (PO của dự án hoặc Admin) do WorkProjectService kiểm. */
@Controller
@RequestMapping("/work-reports/projects/{id}/members")
public class WorkProjectMemberController {

    private final WorkProjectService projects;
    private final WorkProjectNotices notices;
    private final WorkMeetingNotices meetingNotices;

    public WorkProjectMemberController(WorkProjectService projects, WorkProjectNotices notices, WorkMeetingNotices meetingNotices) {
        this.projects = projects;
        this.notices = notices;
        this.meetingNotices = meetingNotices;
    }

    @PostMapping
    public String add(@PathVariable("id") Long id,
                      @RequestParam(name = "handle", required = false) List<String> handles,
                      @RequestParam("role") String role,
                      Authentication auth, RedirectAttributes redirect) {
        String me = WorkReportController.currentHandle(auth);
        try {
            List<WorkProjectMember> added = projects.addMembers(id, handles, WorkProjectRole.fromString(role),
                    me, WorkProjectController.isAdmin(auth));
            notices.added(added, me, projects.find(id));
            meetingNotices.welcome(id, added.stream().map(WorkProjectMember::getHandle).toList(), me);
            redirect.addFlashAttribute("successMessage", "Đã thêm " + added.size() + " người vào dự án.");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return back(id);
    }

    @PostMapping("/role")
    public String changeRole(@PathVariable("id") Long id, @RequestParam("handle") String handle,
                             @RequestParam("role") String role, Authentication auth, RedirectAttributes redirect) {
        try {
            projects.changeRole(id, handle, WorkProjectRole.fromString(role),
                    WorkReportController.currentHandle(auth), WorkProjectController.isAdmin(auth));
            redirect.addFlashAttribute("successMessage", "Đã đổi vai trò.");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return back(id);
    }

    @PostMapping("/remove")
    public String remove(@PathVariable("id") Long id, @RequestParam("handle") String handle,
                         Authentication auth, RedirectAttributes redirect) {
        String me = WorkReportController.currentHandle(auth);
        boolean admin = WorkProjectController.isAdmin(auth);
        try {
            projects.removeMember(id, handle, me, admin);
            redirect.addFlashAttribute("successMessage", "Đã gỡ khỏi dự án.");
            // Tự rời dự án thì không còn mở được trang chi tiết
            if (!admin && me.equals(WorkReportPeopleNames.handleOf(handle))) return "redirect:/work-reports/projects";
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return back(id);
    }

    private static String back(Long id) {
        return "redirect:/work-reports/projects/" + id + "?tab=members";
    }
}
