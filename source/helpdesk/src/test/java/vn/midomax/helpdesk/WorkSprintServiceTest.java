package vn.midomax.helpdesk;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Luật sprint: vai trò, một sprint đang chạy, đóng sprint, xếp việc, tự rời sprint khi đổi dự án / về Backlog. */
@SpringBootTest
@Transactional
class WorkSprintServiceTest {

    private static final LocalDate D1 = LocalDate.now().plusDays(8), D2 = LocalDate.now().plusDays(19);

    @Autowired private WorkSprintService sprints;
    @Autowired private WorkSprintRepository sprintRepo;
    @Autowired private WorkProjectService projects;
    @Autowired private WorkReportService reportService;
    @Autowired private WorkReportRepository reports;
    @Autowired private AppUserRepository users;
    @Autowired private EntityManager em;

    private Long id;

    @BeforeEach
    void setUp() {
        for (String h : new String[]{"zspo", "zssm", "zsmem", "zsout"}) users.save(new AppUser(h + "@midomax.vn", "Zs " + h, "ROLE_USER"));
        id = projects.create("Zs Dự án", WorkProjectService.Charter.EMPTY, "zspo", false).getId();
        projects.addMember(id, "zssm", WorkProjectRole.SCRUM_MASTER, "zspo", false);
        projects.addMember(id, "zsmem", WorkProjectRole.MEMBER, "zspo", false);
    }

    private static WorkSprintService.Form form(String name) {
        return new WorkSprintService.Form(name, null, D1, D2);
    }

    private Long sprint(String name) {
        return sprints.create(id, form(name), "zssm").getId();
    }

    private Long task(String title, String project, String owner, String status, int progress, Long parentId) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName(project);
        r.setAssignee(owner);
        r.setCreatedBy(owner);
        r.setStatus(status);
        r.setProgressPercentage(progress);
        r.setParentId(parentId);
        return reports.saveAndFlush(r).getId();
    }

    private Long task(String title, String status, int progress) {
        return task(title, "zs DỰ ÁN ", "zspo", status, progress, null);
    }

    private WorkReport reload(Long taskId) {
        em.flush();
        em.clear();
        return reports.findById(taskId).orElseThrow();
    }

    private Long sprintOf(Long taskId) {
        return reload(taskId).getSprintId();
    }

    @Test
    void onlyPoAndScrumMasterManageSprints() {
        Long s = sprint("Zs 1");
        sprints.update(id, s, form("Zs 1b"), "zspo");
        for (String who : new String[]{"zsmem", "zsout"}) {
            for (Runnable r : new Runnable[]{() -> sprints.create(id, form("x"), who), () -> sprints.update(id, s, form("x"), who),
                    () -> sprints.start(id, s, who), () -> sprints.close(id, s, "NONE", who), () -> sprints.delete(id, s, who)}) {
                assertThatThrownBy(r::run).isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
            }
        }
        assertThat(sprintRepo.findById(s).orElseThrow().getName()).isEqualTo("Zs 1b");
    }

    @Test
    void formIsChecked() {
        assertThatThrownBy(() -> sprints.create(id, form(" "), "zspo")).hasMessageContaining("đặt tên");
        assertThatThrownBy(() -> sprints.create(id, form("x".repeat(121)), "zspo")).hasMessageContaining("120");
        assertThatThrownBy(() -> sprints.create(id, new WorkSprintService.Form("x", null, D2, D1), "zspo")).hasMessageContaining("Ngày kết thúc");
        assertThatThrownBy(() -> sprints.create(id, new WorkSprintService.Form("x", null, D1, D1.plusYears(900)), "zspo")).hasMessageContaining("tháng");
        LocalDate today = LocalDate.now();
        for (LocalDate wrong : new LocalDate[]{D1.minusYears(1000), today.minusYears(2).minusDays(1), today.plusYears(2).plusDays(1)}) {
            assertThatThrownBy(() -> sprints.create(id, new WorkSprintService.Form("x", null, wrong, wrong), "zspo")).as("%s", wrong).hasMessageContaining("tối đa 2 năm");
            assertThatThrownBy(() -> sprints.create(id, new WorkSprintService.Form("x", null, null, wrong), "zspo")).hasMessageContaining("tối đa 2 năm");
        }
        assertThat(sprints.create(id, new WorkSprintService.Form("Vừa đủ", null, today.minusYears(2), today.minusYears(2)), "zspo").getId()).isNotNull();
        assertThat(sprints.create(id, new WorkSprintService.Form("Một ngày", " ", D1, D1), "zspo").getGoal()).isNull();
    }

    @Test
    void oneActiveSprintAndDatesRequired() {
        Long a = sprint("Zs A"), b = sprint("Zs B");
        Long noDates = sprints.create(id, new WorkSprintService.Form("Zs C", null, D1, null), "zspo").getId();
        assertThatThrownBy(() -> sprints.start(id, noDates, "zspo")).hasMessageContaining("đủ ngày");
        assertThatThrownBy(() -> sprints.close(id, a, "NONE", "zspo")).hasMessageContaining("đang chạy");
        sprints.start(id, a, "zspo");
        assertThatThrownBy(() -> sprints.start(id, a, "zspo")).hasMessageContaining("đã bắt đầu");
        assertThatThrownBy(() -> sprints.start(id, b, "zspo")).hasMessageContaining("\"Zs A\" đang chạy");
        assertThatThrownBy(() -> sprints.update(id, a, new WorkSprintService.Form("Zs A", null, null, null), "zspo")).hasMessageContaining("đủ ngày");
        assertThatThrownBy(() -> sprints.delete(id, a, "zspo")).hasMessageContaining("chưa bắt đầu");
        sprints.close(id, a, null, "zspo"); // không có việc nào dở thì không cần chọn nơi chuyển
        assertThat(sprintRepo.findById(a).orElseThrow()).extracting(WorkSprint::getClosedDone, WorkSprint::getClosedTotal).containsExactly(0, 0);
        sprints.start(id, b, "zspo");
        assertThatThrownBy(() -> sprints.update(id, a, form("x"), "zspo")).hasMessageContaining("đã đóng");
    }

    @Test
    void closingStoresCountsAndMovesUnfinishedTasks() {
        for (String to : new String[]{"NEXT", WorkSprintService.TO_BACKLOG, WorkSprintService.TO_NONE}) {
            Long s = sprint("Zs " + to), next = sprint("Zs sau " + to);
            Long done = task("xong", "COMPLETED", 100), half = task("dở", "PROGRESS", 40), fresh = task("mới", "PLANNING", 0);
            sprints.addTasks(s, List.of(done, half, fresh), "zspo");
            sprints.start(id, s, "zspo");
            assertThatThrownBy(() -> sprints.close(id, s, "abc", "zspo")).hasMessageContaining("đi đâu");
            assertThatThrownBy(() -> sprints.close(id, s, s.toString(), "zspo")).hasMessageContaining("chưa bắt đầu");
            assertThat(sprints.close(id, s, "NEXT".equals(to) ? next.toString() : to, "zssm")).isEqualTo(2);

            em.flush();
            em.clear();
            assertThat(sprintRepo.findById(s).orElseThrow()).extracting(WorkSprint::getStatus, WorkSprint::getClosedDone, WorkSprint::getClosedTotal)
                    .containsExactly(WorkSprint.CLOSED, 1, 3);
            assertThat(sprintOf(done)).isEqualTo(s);
            assertThat(sprintOf(half)).isEqualTo("NEXT".equals(to) ? next : null);
            assertThat(sprintOf(fresh)).isEqualTo("NEXT".equals(to) ? next : null);
            assertThat(reload(half).isBacklog()).isEqualTo("BACKLOG".equals(to));
            assertThat(reload(half).getProgressPercentage()).isEqualTo(40); // giữ tiến độ
            assertThatThrownBy(() -> sprints.addTasks(s, List.of(half), "zspo")).hasMessageContaining("đã đóng");
        }
    }

    @Test
    void sprintOfAnotherProjectIsRefused() {
        Long other = projects.create("Zs Khác", WorkProjectService.Charter.EMPTY, "zspo", false).getId();
        Long foreign = sprints.create(other, form("Zs lạ"), "zspo").getId();
        Long s = sprint("Zs 1"), t = task("việc", "PROGRESS", 10);
        assertThatThrownBy(() -> sprints.addTasks(foreign, List.of(t), "zspo")).hasMessageContaining("không thuộc dự án");
        assertThatThrownBy(() -> sprints.start(id, foreign, "zspo")).isInstanceOf(ResponseStatusException.class);
        sprints.addTasks(s, List.of(t), "zspo");
        sprints.start(id, s, "zspo");
        assertThatThrownBy(() -> sprints.close(id, s, foreign.toString(), "zspo")).isInstanceOf(ResponseStatusException.class);
        assertThat(sprintOf(t)).isEqualTo(s);
    }

    @Test
    void membersPlanOnlyTasksTheyMayEdit() {
        Long s = sprint("Zs 1");
        Long mine = task("của tôi", "Zs Dự án", "zsmem", "PROGRESS", 0, null), theirs = task("của PO", "PROGRESS", 0);
        Long child = task("con", "Zs Dự án", "zsmem", "PROGRESS", 0, mine);
        Long outsiders = task("của người ngoài", "Zs Dự án", "zsout", "PROGRESS", 0, null);
        assertThatThrownBy(() -> sprints.addTasks(s, List.of(mine, theirs), "zsmem")).hasMessageContaining("403");
        assertThat(sprintOf(mine)).isNull(); // một việc sai thì không việc nào được xếp
        assertThatThrownBy(() -> sprints.addTasks(s, List.of(child), "zsmem")).hasMessageContaining("việc cha");
        assertThatThrownBy(() -> sprints.addTasks(s, List.of(), "zsmem")).hasMessageContaining("ít nhất một");
        // Người ngoài sửa được việc của mình nhưng không biết gì về sprint của dự án
        assertThatThrownBy(() -> sprints.addTasks(s, List.of(outsiders), "zsout")).hasMessageContaining("404");
        assertThatThrownBy(() -> sprints.addTasks(-5L, List.of(outsiders), "zsout")).hasMessageContaining("404");

        assertThat(sprints.addTasks(s, List.of(mine), "zsmem")).isEqualTo(1);
        sprints.addTasks(s, List.of(theirs), "zssm");
        assertThatThrownBy(() -> sprints.removeTask(theirs, "zsmem")).hasMessageContaining("403");
        sprints.removeTask(mine, "zsmem");
        assertThat(sprintOf(mine)).isNull();
        assertThat(sprintOf(theirs)).isEqualTo(s);
    }

    @Test
    void backlogTaskGoesToBoardAndBackLeavesSprint() {
        Long s = sprint("Zs 1"), t = task("để sau", "BACKLOG", 30);
        sprints.addTasks(s, List.of(t), "zspo");
        assertThat(reload(t)).extracting(WorkReport::getStatus, WorkReport::getSprintId, WorkReport::getProgressPercentage)
                .containsExactly("PLANNING", s, 30);
        reportService.updateInline(t, "BACKLOG", null, null, null, null, null);
        assertThat(sprintOf(t)).isNull();
        reportService.updateInline(t, "PLANNING", null, null, null, null, null);
        assertThat(sprintOf(t)).isNull();
    }

    @Test
    void changingProjectClearsSprintButRenamingProjectKeepsIt() {
        Long s = sprint("Zs 1"), moved = task("chuyển", "PROGRESS", 0), kept = task("giữ", "PROGRESS", 0);
        sprints.addTasks(s, List.of(moved, kept), "zspo");
        reload(kept);
        reportService.updateFullReport(kept, "giữ 2", "ZS dự án", null, null, null, null, null, null, null); // chỉ khác hoa thường
        assertThat(sprintOf(kept)).isEqualTo(s);
        projects.rename(id, "Zs Tên mới", "zspo", false);
        assertThat(reload(kept)).extracting(WorkReport::getProjectName, WorkReport::getSprintId).containsExactly("Zs Tên mới", s);
        reportService.updateFullReport(moved, null, "Zs Nơi khác", null, null, null, null, null, null, null);
        assertThat(sprintOf(moved)).isNull();
    }

    @Test
    void deletingPlannedSprintKeepsTasks() {
        Long s = sprint("Zs 1"), t = task("việc", "PROGRESS", 0);
        sprints.addTasks(s, List.of(t), "zspo");
        sprints.delete(id, s, "zspo");
        assertThat(sprintOf(t)).isNull();
        assertThat(sprintRepo.findById(s)).isEmpty();
    }

    @Test
    void closedProjectIsReadOnly() {
        Long s = sprint("Zs 1"), t = task("việc", "PROGRESS", 0);
        projects.setClosed(id, true, "zspo", false);
        assertThatThrownBy(() -> sprints.create(id, form("x"), "zspo")).hasMessageContaining("Dự án đã đóng");
        assertThatThrownBy(() -> sprints.start(id, s, "zspo")).hasMessageContaining("Dự án đã đóng");
        assertThatThrownBy(() -> sprints.addTasks(s, List.of(t), "zspo")).hasMessageContaining("Dự án đã đóng");
    }

    /** Sprint đã đóng là số liệu đã chốt: việc xong ở lại đó; việc bị mở lại thì vẫn xếp sang sprint khác được. */
    @Test
    void tasksOfClosedSprintStay() {
        Long s = sprint("Zs Cũ"), next = sprint("Zs Mới"), t = task("xong", "COMPLETED", 100);
        sprints.addTasks(s, List.of(t), "zspo");
        sprints.start(id, s, "zspo");
        sprints.close(id, s, null, "zspo");
        assertThatThrownBy(() -> sprints.removeTask(t, "zspo")).hasMessageContaining("\"Zs Cũ\" đã đóng");
        assertThatThrownBy(() -> sprints.addTasks(next, List.of(t), "zspo")).hasMessageContaining("\"Zs Cũ\" đã đóng");
        assertThat(sprintOf(t)).isEqualTo(s);

        reportService.updateInline(t, "PROGRESS", null, null, null, null, null);
        em.flush();
        assertThatThrownBy(() -> sprints.removeTask(t, "zspo")).hasMessageContaining("đã đóng");
        sprints.addTasks(next, List.of(t), "zspo");
        assertThat(sprintOf(t)).isEqualTo(next);
    }
}
