package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;

import java.util.List;

/** Chuông của dự án: ai đó bắt đầu thấy được việc của dự án, hoặc đang vướng ở daily. Chuông lỗi không làm hỏng việc đã lưu. */
@Component
class WorkProjectNotices {

    private final WorkProjectService projects;
    private final WorkProjectNameGuard nameGuard;
    private final AppUserRepository users;
    private final EmailService emailService;

    WorkProjectNotices(WorkProjectService projects, WorkProjectNameGuard nameGuard, AppUserRepository users, EmailService emailService) {
        this.projects = projects;
        this.nameGuard = nameGuard;
        this.users = users;
        this.emailService = emailService;
    }

    /** Báo cho người vừa được thêm. Tự thêm mình (chỉ Admin làm được) thì báo cho các PO sẵn có. */
    void added(List<WorkProjectMember> added, String me, WorkProject project) {
        String actor = nameOf(me);
        String link = "/work-reports/projects/" + project.getId();
        for (WorkProjectMember m : added) {
            String role = "\" với vai trò " + m.getRole().getLabel();
            if (!m.getHandle().equals(me)) {
                bell(m.getHandle(), "👥 Bạn được thêm vào dự án", actor + " thêm bạn vào \"" + project.getName() + role, link);
                continue;
            }
            List<Long> justAdded = added.stream().map(WorkProjectMember::getId).toList();
            for (WorkProjectMember po : projects.members(project.getId())) {
                if (po.getRole() == WorkProjectRole.PO && !justAdded.contains(po.getId())) {
                    bell(po.getHandle(), "👥 Admin vào dự án của bạn", actor + " tự thêm mình vào \"" + project.getName() + role,
                            link + "?tab=members");
                }
            }
        }
    }

    /** Admin lập dự án trên tên đang có việc của người khác: từ giờ Admin thấy các việc đó, nên báo cho người đã tạo chúng. */
    void setUpOverExistingTasks(WorkProject project, String me) {
        String actor = nameOf(me);
        for (String creator : nameGuard.rootCreators(project.getNameKey())) {
            if (creator.equals(me)) continue;
            bell(creator, "📁 Việc của bạn đã thuộc một dự án", actor + " vừa lập dự án \"" + project.getName()
                    + "\". Thành viên dự án sẽ thấy các việc bạn đã tạo dưới tên này.", "/work-reports");
        }
    }

    /** Ai đó vừa ghi đang vướng ở daily: báo PO và Scrum Master của dự án, trừ chính người ghi. */
    void blocked(WorkProject project, WorkDailyNote note, String me) {
        String title = WorkMeetingText.cut("⚠️ " + nameOf(me) + " đang vướng ở dự án " + project.getName(), 255); // cột title varchar(255)
        String link = "/work-reports/projects/" + project.getId() + "?tab=daily&date=" + note.getNoteDate();
        for (WorkProjectMember m : projects.members(project.getId())) {
            if (m.getRole().canManageWork() && !m.getHandle().equals(me)) bell(m.getHandle(), title, note.getBlocker(), link);
        }
    }

    private String nameOf(String who) {
        return WorkReportPeopleNames.of(users.findAll()).name(who);
    }

    private void bell(String handle, String title, String message, String link) {
        try {
            emailService.notifyBell(handle, title, message, "REPORT", link);
        } catch (Exception ignored) {
        }
    }
}
