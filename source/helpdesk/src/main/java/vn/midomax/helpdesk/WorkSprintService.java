package vn.midomax.helpdesk;

import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Sprint của dự án: lập, sửa, bắt đầu, đóng, xoá (PO / Scrum Master) và xếp việc vào sprint (ai sửa được việc).
 * Luật nghiệp vụ sai → IllegalStateException (hiện nguyên văn cho người dùng); không có quyền → 403 / 404.
 *
 * Mọi thao tác khoá dòng dự án TRƯỚC rồi mới đọc trạng thái, nên hai người bấm cùng lúc không tạo ra hai sprint
 * đang chạy hay đưa việc vào sprint vừa đóng. READ_COMMITTED để lần đọc sau khi chờ khoá thấy được dữ liệu người
 * trước vừa lưu (mặc định của MySQL đọc theo ảnh chụp lúc giao dịch bắt đầu).
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class WorkSprintService {

    static final int MAX_NAME = 120, MAX_GOAL = 1000, MAX_MONTHS = 12, MAX_YEARS_AWAY = 2;

    /** Nơi việc chưa xong đi tới khi đóng sprint; ngoài hai giá trị này là id của một sprint chưa bắt đầu. */
    public static final String TO_BACKLOG = "BACKLOG", TO_NONE = "NONE";

    public record Form(String name, String goal, LocalDate startDate, LocalDate endDate) {}

    private final WorkSprintRepository sprintRepository;
    private final WorkProjectRepository projectRepository;
    private final WorkReportRepository reportRepository;
    private final WorkProjectService projects;
    private final WorkProjectAccess access;
    private final WorkReportService reports;
    private final WorkMeetingRepository meetings;
    private final EntityManager em;

    public WorkSprintService(WorkSprintRepository sprintRepository, WorkProjectRepository projectRepository,
                             WorkReportRepository reportRepository, WorkProjectService projects,
                             WorkProjectAccess access, WorkReportService reports, WorkMeetingRepository meetings,
                             EntityManager em) {
        this.sprintRepository = sprintRepository;
        this.projectRepository = projectRepository;
        this.reportRepository = reportRepository;
        this.projects = projects;
        this.access = access;
        this.reports = reports;
        this.meetings = meetings;
        this.em = em;
    }

    // ===== PO / Scrum Master =====

    public WorkSprint create(Long projectId, Form form, String me) {
        lockForManager(projectId, me);
        WorkSprint s = new WorkSprint();
        s.setProjectId(projectId);
        s.setCreatedBy(WorkReportPeopleNames.handleOf(me));
        apply(s, form);
        return sprintRepository.save(s);
    }

    public WorkSprint update(Long projectId, Long sprintId, Form form, String me) {
        lockForManager(projectId, me);
        WorkSprint s = sprintOf(projectId, sprintId);
        requireNotClosed(s);
        apply(s, form);
        if (WorkSprint.ACTIVE.equals(s.getStatus())) requireDates(s);
        return sprintRepository.save(s);
    }

    public WorkSprint start(Long projectId, Long sprintId, String me) {
        lockForManager(projectId, me);
        WorkSprint s = sprintOf(projectId, sprintId);
        if (!WorkSprint.PLANNED.equals(s.getStatus())) throw new IllegalStateException("Sprint này đã bắt đầu hoặc đã đóng.");
        requireDates(s);
        sprintRepository.findByProjectIdOrderByIdAsc(projectId).stream()
                .filter(o -> WorkSprint.ACTIVE.equals(o.getStatus())).findFirst().ifPresent(o -> {
                    throw new IllegalStateException("\"" + o.getName() + "\" đang chạy. Hãy đóng sprint đó trước khi bắt đầu sprint mới.");
                });
        s.setStatus(WorkSprint.ACTIVE);
        s.setStartedAt(LocalDateTime.now());
        return sprintRepository.save(s);
    }

    /** Đóng sprint đang chạy. Số việc xong / tổng được chụp lại trước khi chuyển việc chưa xong đi. Trả về số việc đã chuyển. */
    public int close(Long projectId, Long sprintId, String moveTo, String me) {
        WorkProject p = lockForManager(projectId, me);
        // Request có thể đã nạp các việc này từ trước khi có khoá: quên bản cũ, đọc lại kèm khoá dòng để việc ai đó vừa
        // hoàn thành được tính là xong thay vì bị chuyển đi
        em.flush();
        em.clear();
        WorkSprint s = sprintOf(projectId, sprintId);
        if (!WorkSprint.ACTIVE.equals(s.getStatus())) throw new IllegalStateException("Chỉ đóng được sprint đang chạy.");
        List<WorkReport> tasks = WorkSprintTasks.rootsOf(s, p, reportRepository.lockBySprintId(sprintId));
        List<Long> left = tasks.stream().filter(t -> !WorkSprintTasks.isDone(t)).map(WorkReport::getId).toList();
        Long next = left.isEmpty() ? null : nextSprint(projectId, moveTo);
        s.setClosedTotal(tasks.size());
        s.setClosedDone(tasks.size() - left.size());
        s.setStatus(WorkSprint.CLOSED);
        s.setClosedAt(LocalDateTime.now());
        sprintRepository.saveAndFlush(s);
        if (left.isEmpty()) return 0;
        // Về Backlog thì việc giữ nguyên tiến độ và tự rời sprint (WorkReport.onUpdate)
        if (TO_BACKLOG.equals(moveTo)) left.forEach(id -> reports.updateInline(id, WorkReport.STATUS_BACKLOG, null, null, null, null, null));
        else reportRepository.setSprint(left, next);
        return left.size();
    }

    /** Chỉ xoá được sprint chưa bắt đầu; việc bên trong về "chưa xếp sprint". */
    public void delete(Long projectId, Long sprintId, String me) {
        lockForManager(projectId, me);
        WorkSprint s = sprintOf(projectId, sprintId);
        if (!WorkSprint.PLANNED.equals(s.getStatus())) {
            throw new IllegalStateException("Chỉ xoá được sprint chưa bắt đầu, để giữ lại số liệu của các sprint đã chạy.");
        }
        sprintRepository.delete(s);
        meetings.clearSprint(sprintId);
        List<Long> ids = reportRepository.findBySprintId(sprintId).stream().map(WorkReport::getId).toList();
        if (!ids.isEmpty()) reportRepository.setSprint(ids, null);
    }

    // ===== Thành viên dự án: xếp những việc mình được sửa =====

    /** Một việc không hợp lệ thì không việc nào được xếp. Việc Backlog được đưa lên Bảng luôn. */
    public int addTasks(Long sprintId, Collection<Long> taskIds, String me) {
        WorkProject p = lockForMember(sprintRepository.projectIdOf(sprintId), me);
        WorkSprint s = sprintOf(p.getId(), sprintId);
        requireNotClosed(s);
        List<WorkReport> tasks = editableTasks(taskIds, me);
        for (WorkReport t : tasks) {
            requireFits(t, p);
            // Việc bị mở lại sau khi sprint đóng thì vẫn phải xếp lại được (danh sách "chưa xếp sprint" ở tab Sprint)
            if (WorkSprintTasks.isDone(t)) requireNotInClosedSprint(t);
        }
        tasks.stream().filter(WorkReport::isBacklog).map(WorkReport::getId).toList()
                .forEach(id -> reports.updateInline(id, "PLANNING", null, null, null, null, null));
        reportRepository.setSprint(tasks.stream().map(WorkReport::getId).toList(), sprintId);
        return tasks.size();
    }

    /** Bỏ một việc ra khỏi sprint của nó. */
    public void removeTask(Long taskId, String me) {
        WorkReport t = editableTasks(List.of(Objects.requireNonNullElse(taskId, -1L)), me).get(0);
        if (t.getSprintId() == null) return;
        Long projectId = sprintRepository.projectIdOf(t.getSprintId());
        if (projectId != null) lockForMember(projectId, me);
        requireNotInClosedSprint(t);
        reportRepository.setSprint(List.of(taskId), null);
    }

    /** Lưu việc MỚI thẳng vào sprint: sprint không nhận được thì việc cũng không được tạo. */
    public WorkReport saveInSprint(WorkReport task, Long sprintId, String me) {
        putInSprint(task, sprintId, me);
        return reports.saveReport(task);
    }

    /** Form tạo việc đầy đủ: sprint không nhận được (đổi sang dự án khác, sprint vừa đóng…) thì vẫn lưu việc, chỉ không vào sprint. */
    public WorkReport saveInSprintIfPossible(WorkReport task, Long sprintId, String me) {
        try {
            putInSprint(task, sprintId, me);
        } catch (IllegalStateException | ResponseStatusException refused) {
            // cố ý bỏ qua: người dùng đã gõ cả một form, không để mất việc
        }
        return reports.saveReport(task);
    }

    private void putInSprint(WorkReport task, Long sprintId, String me) {
        WorkProject p = lockForMember(sprintRepository.projectIdOf(sprintId), me);
        requireNotClosed(sprintOf(p.getId(), sprintId));
        requireFits(task, p);
        task.setSprintId(sprintId);
    }

    // ===== Luật dùng chung =====

    /** Người ngoài dự án nhận đúng câu trả lời như khi sprint không tồn tại. */
    private WorkProject lockForMember(Long projectId, String me) {
        WorkProject p = projectRepository.lockById(projectId == null ? -1L : projectId).orElseThrow(WorkSprintService::notFound);
        if (projects.roleOf(p.getId(), me) == null) throw notFound();
        if (p.isClosed()) throw new IllegalStateException("Dự án đã đóng. Hãy mở lại dự án trước khi sửa sprint.");
        return p;
    }

    private WorkProject lockForManager(Long projectId, String me) {
        projectRepository.lockById(projectId == null ? -1L : projectId).orElseThrow(WorkSprintService::notFound);
        WorkProjectRole role = projects.roleOf(projectId, me);
        if (role == null || !role.canManageWork()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ Product Owner hoặc Scrum Master của dự án mới sửa được sprint.");
        }
        return lockForMember(projectId, me);
    }

    private WorkSprint sprintOf(Long projectId, Long sprintId) {
        return sprintRepository.findById(sprintId == null ? -1L : sprintId)
                .filter(s -> s.getProjectId().equals(projectId)).orElseThrow(WorkSprintService::notFound);
    }

    private Long nextSprint(Long projectId, String moveTo) {
        if (TO_BACKLOG.equals(moveTo) || TO_NONE.equals(moveTo)) return null;
        if (moveTo == null || !moveTo.matches("\\d{1,18}")) throw new IllegalStateException("Hãy chọn việc chưa xong sẽ đi đâu.");
        WorkSprint next = sprintOf(projectId, Long.valueOf(moveTo));
        if (!WorkSprint.PLANNED.equals(next.getStatus())) {
            throw new IllegalStateException("Chỉ chuyển việc sang được sprint chưa bắt đầu. Hãy tải lại trang và chọn lại.");
        }
        return next.getId();
    }

    private List<WorkReport> editableTasks(Collection<Long> taskIds, String me) {
        if (taskIds == null || taskIds.isEmpty()) throw new IllegalStateException("Hãy chọn ít nhất một việc.");
        List<WorkReport> all = reports.getAllReports();
        Map<Long, WorkReport> byId = all.stream().collect(Collectors.toMap(WorkReport::getId, Function.identity()));
        Set<Long> editable = WorkReportVisibility.editableIds(all, me, access.scopeOf(me));
        if (!editable.containsAll(taskIds)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn chỉ xếp sprint được cho việc của mình.");
        }
        return taskIds.stream().distinct().map(byId::get).toList();
    }

    private static void requireFits(WorkReport t, WorkProject p) {
        if (!WorkSprintTasks.isRoot(t)) {
            throw new IllegalStateException("Việc con đi theo việc cha — hãy xếp việc cha vào sprint.");
        }
        if (!WorkProject.keyOf(t.getProjectName()).equals(p.getNameKey())) {
            throw new IllegalStateException("Việc \"" + t.getTaskTitle() + "\" không thuộc dự án của sprint này.");
        }
    }

    private static void requireNotClosed(WorkSprint s) {
        if (WorkSprint.CLOSED.equals(s.getStatus())) throw new IllegalStateException("\"" + s.getName() + "\" đã đóng nên không sửa được nữa.");
    }

    /** Sprint đã đóng là số liệu đã chốt: không rút việc ra khỏi nó. */
    private void requireNotInClosedSprint(WorkReport t) {
        if (t.getSprintId() == null) return;
        sprintRepository.findById(t.getSprintId()).filter(s -> WorkSprint.CLOSED.equals(s.getStatus())).ifPresent(s -> {
            throw new IllegalStateException("Việc \"" + t.getTaskTitle() + "\" thuộc \"" + s.getName()
                    + "\" đã đóng nên được giữ lại trong sprint đó. Muốn làm tiếp thì mở lại việc rồi xếp vào sprint khác.");
        });
    }

    private static void requireDates(WorkSprint s) {
        if (s.getStartDate() == null || s.getEndDate() == null) {
            throw new IllegalStateException("Sprint đang chạy phải có đủ ngày bắt đầu và ngày kết thúc. Hãy bấm Sửa để đặt ngày.");
        }
    }

    private static void apply(WorkSprint s, Form f) {
        String name = f.name() == null ? "" : f.name().trim();
        if (name.isEmpty()) throw new IllegalStateException("Hãy đặt tên cho sprint.");
        if (name.length() > MAX_NAME) throw new IllegalStateException("Tên sprint tối đa " + MAX_NAME + " ký tự.");
        String goal = f.goal() == null || f.goal().isBlank() ? null : f.goal().trim();
        if (goal != null && goal.length() > MAX_GOAL) throw new IllegalStateException("Mục tiêu tối đa " + MAX_GOAL + " ký tự.");
        if (f.startDate() != null && f.endDate() != null) {
            if (f.endDate().isBefore(f.startDate())) throw new IllegalStateException("Ngày kết thúc phải từ ngày bắt đầu trở đi.");
            if (f.endDate().isAfter(f.startDate().plusMonths(MAX_MONTHS))) {
                throw new IllegalStateException("Sprint dài tối đa " + MAX_MONTHS + " tháng. Hãy kiểm tra lại ngày.");
            }
        }
        requireNear(f.startDate());
        requireNear(f.endDate());
        s.setName(name);
        s.setGoal(goal);
        s.setStartDate(f.startDate());
        s.setEndDate(f.endDate());
    }

    /** Gõ nhầm năm (1026, 20261…) thì biểu đồ theo ngày dài vô tận. */
    private static void requireNear(LocalDate day) {
        LocalDate today = LocalDate.now();
        if (day != null && (day.isBefore(today.minusYears(MAX_YEARS_AWAY)) || day.isAfter(today.plusYears(MAX_YEARS_AWAY)))) {
            throw new IllegalStateException("Ngày của sprint chỉ được cách hôm nay tối đa " + MAX_YEARS_AWAY + " năm. Hãy kiểm tra lại năm đã nhập.");
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sprint.");
    }
}
