package vn.midomax.helpdesk;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lập dự án, sửa điều lệ, đổi tên, đóng / mở lại, quản lý thành viên. Chỉ PO của dự án hoặc Admin được sửa.
 * Luật nghiệp vụ sai → IllegalStateException (hiện nguyên văn cho người dùng); không có quyền → 403.
 */
@Service
public class WorkProjectService {

    /** Cột TEXT chứa 65.535 byte, mỗi ký tự tối đa 4 byte. */
    static final int MAX_TEXT = 10_000;
    static final int MAX_URL = 1000;

    /** Nội dung điều lệ, mọi mục đều có thể để trống. */
    public record Charter(String goal, String scope, String successCriteria, String risks, String charterUrl,
                          LocalDate startDate, LocalDate endDate) {
        public static final Charter EMPTY = new Charter(null, null, null, null, null, null, null);
    }

    private final WorkProjectRepository projectRepository;
    private final WorkProjectMemberRepository memberRepository;
    private final WorkReportRepository reportRepository;
    private final AppUserRepository appUserRepository;
    private final WorkProjectNameGuard nameGuard;
    private final WorkProjectAccess access;

    public WorkProjectService(WorkProjectRepository projectRepository, WorkProjectMemberRepository memberRepository,
                              WorkReportRepository reportRepository, AppUserRepository appUserRepository,
                              WorkProjectNameGuard nameGuard, WorkProjectAccess access) {
        this.projectRepository = projectRepository;
        this.memberRepository = memberRepository;
        this.reportRepository = reportRepository;
        this.appUserRepository = appUserRepository;
        this.nameGuard = nameGuard;
        this.access = access;
    }

    // ===== Đọc =====

    public WorkProject find(Long id) {
        return projectRepository.findById(id == null ? -1L : id).orElseThrow(WorkProjectService::notFound);
    }

    /** Dự án đã lập có tên này, hoặc null nếu tên chỉ là nhãn. */
    public WorkProject findByName(String name) {
        return projectRepository.findByNameKey(WorkProject.keyOf(name)).orElse(null);
    }

    /** Dự án mình tham gia; dự án đã đóng xếp sau. */
    public List<WorkProject> projectsOf(String me) {
        return projectRepository.findOfMember(WorkReportPeopleNames.handleOf(me));
    }

    /** Mọi dự án — chỉ dùng cho màn hình cấu hình của Admin. */
    public List<WorkProject> allProjects() {
        return projectRepository.findAllByOrderByClosedAscNameAsc();
    }

    public List<WorkProjectMember> members(Long projectId) {
        return memberRepository.findByProjectIdOrderByIdAsc(projectId);
    }

    /** Vai trò của người này trong dự án, null nếu không tham gia. */
    public WorkProjectRole roleOf(Long projectId, String who) {
        return memberRepository.findByProjectIdAndHandle(projectId, WorkReportPeopleNames.handleOf(who))
                .map(WorkProjectMember::getRole).orElse(null);
    }

    /**
     * Câu báo cho người vừa ghi việc vào dự án mình không tham gia: tên dự án gõ tự do nên có thể không biết là thành viên
     * dự án sẽ thấy việc. Chuỗi rỗng khi không có gì phải báo.
     */
    String outsiderNote(Collection<String> projectNames, String me) {
        Map<Long, String> outside = new LinkedHashMap<>();
        for (String name : projectNames) {
            WorkProject p = findByName(name);
            if (p != null && !outside.containsKey(p.getId()) && roleOf(p.getId(), me) == null) outside.put(p.getId(), p.getName());
        }
        return outside.isEmpty() ? "" : " Việc thuộc dự án \"" + String.join("\", \"", outside.values())
                + "\" nên thành viên dự án đó sẽ thấy việc này.";
    }

    /** Khoá tên đang chứa việc của người khác: người thường không lập được dự án trùng các tên này. */
    Set<String> namesOnlyAdminCanCreate(String me) {
        return nameGuard.takenKeys(WorkReportPeopleNames.handleOf(me));
    }

    // ===== Ghi =====

    /** Thêm nhiều người cùng vai trò: một người lỗi thì không ai được thêm. */
    @Transactional
    public List<WorkProjectMember> addMembers(Long id, List<String> people, WorkProjectRole role, String me, boolean admin) {
        lockOpen(id, me, admin);
        if (people == null || people.isEmpty()) throw new IllegalStateException("Hãy chọn ít nhất một người để thêm.");
        Set<String> accounts = accountHandles();
        return people.stream().map(who -> add(id, who, role, accounts)).toList();
    }

    /** Người lập là PO. Tên đang chứa việc của người khác thì chỉ Admin lập được. */
    @Transactional
    public WorkProject create(String rawName, Charter charter, String me, boolean admin) {
        String handle = WorkReportPeopleNames.handleOf(me);
        if (handle.isEmpty()) throw new IllegalStateException("Không xác định được tài khoản lập dự án.");
        WorkProject p = new WorkProject();
        p.setName(WorkProjectNameGuard.clean(rawName));
        apply(p, charter);
        p.setCreatedBy(handle);
        if (projectRepository.findByNameKey(p.getNameKey()).isPresent()) throw duplicated(p.getName());
        if (!admin && nameGuard.hasTasksOfOthers(p.getNameKey(), handle)) {
            throw new IllegalStateException("Tên \"" + p.getName() + "\" đang có công việc của người khác nên chỉ Admin"
                    + " lập được dự án này. Hãy nhờ Admin hoặc chọn tên khác.");
        }
        WorkProject saved = saveUnique(p);
        memberRepository.saveAndFlush(new WorkProjectMember(saved.getId(), handle, WorkProjectRole.PO));
        access.forgetCached();
        return saved;
    }

    @Transactional
    public WorkProject updateCharter(Long id, Charter charter, String me, boolean admin) {
        WorkProject p = lockOpen(id, me, admin);
        apply(p, charter);
        return projectRepository.save(p);
    }

    /** Đổi tên dự án và tên ghi ở các việc của nó. Kể cả Admin cũng không gộp được vào tên đang có việc / dự án khác. */
    @Transactional
    public WorkProject rename(Long id, String rawName, String me, boolean admin) {
        WorkProject p = lockOpen(id, me, admin);
        String oldKey = p.getNameKey();
        String name = WorkProjectNameGuard.clean(rawName);
        String newKey = WorkProject.keyOf(name);
        if (!newKey.equals(oldKey)) { // chỉ đổi hoa / thường thì vẫn là dự án này
            if (projectRepository.findByNameKey(newKey).isPresent()) throw duplicated(name);
            if (nameGuard.hasTasks(newKey)) {
                throw new IllegalStateException("Tên \"" + name + "\" đang có công việc nên không đổi sang được. Hãy chọn tên khác.");
            }
        }
        List<Long> taskIds = nameGuard.taskIds(oldKey);
        p.setName(name);
        saveUnique(p);
        if (!taskIds.isEmpty()) reportRepository.renameProject(taskIds, name);
        access.forgetCached();
        return find(id); // renameProject đã xoá bộ nhớ đệm của JPA
    }

    /** Đóng / mở lại. Dự án đã đóng vẫn xem được, chỉ không sửa cấu hình. */
    @Transactional
    public WorkProject setClosed(Long id, boolean closed, String me, boolean admin) {
        WorkProject p = lock(id, me, admin);
        p.setClosed(closed);
        return projectRepository.save(p);
    }

    @Transactional
    public WorkProjectMember addMember(Long id, String who, WorkProjectRole role, String me, boolean admin) {
        lockOpen(id, me, admin);
        return add(id, who, role, accountHandles());
    }

    private Set<String> accountHandles() {
        return appUserRepository.findAllNamesAndEmails().stream()
                .map(u -> WorkReportPeopleNames.handleOf(u.getEmail())).collect(Collectors.toSet());
    }

    private WorkProjectMember add(Long id, String who, WorkProjectRole role, Set<String> accounts) {
        requireRole(role);
        String handle = WorkReportPeopleNames.handleOf(who);
        if (handle.isEmpty() || !accounts.contains(handle)) {
            throw new IllegalStateException("Không tìm thấy tài khoản cần thêm vào dự án.");
        }
        if (memberRepository.findByProjectIdAndHandle(id, handle).isPresent()) {
            throw new IllegalStateException("Người này đã ở trong dự án.");
        }
        WorkProjectMember saved = memberRepository.saveAndFlush(new WorkProjectMember(id, handle, role));
        access.forgetCached();
        return saved;
    }

    @Transactional
    public WorkProjectMember changeRole(Long id, String who, WorkProjectRole role, String me, boolean admin) {
        lockOpen(id, me, admin);
        requireRole(role);
        WorkProjectMember m = member(id, who);
        if (role != WorkProjectRole.PO) assertNotLastPo(m);
        m.setRole(role);
        WorkProjectMember saved = memberRepository.saveAndFlush(m);
        access.forgetCached();
        return saved;
    }

    @Transactional
    public void removeMember(Long id, String who, String me, boolean admin) {
        lockOpen(id, me, admin);
        WorkProjectMember m = member(id, who);
        assertNotLastPo(m);
        memberRepository.delete(m);
        memberRepository.flush();
        access.forgetCached();
    }

    /**
     * Xoá tài khoản cùng chỗ của người đó trong các dự án: người mới vào sau trùng tên tài khoản không được thừa hưởng.
     * Còn tài khoản khác cùng phần trước "@" thì giữ nguyên thành viên. Người này là PO duy nhất vẫn xoá được, vì Admin
     * thêm PO mới được. Trả về tên các dự án không còn PO nào.
     */
    @Transactional
    public List<String> deleteAccount(Long userId) {
        AppUser user = appUserRepository.findById(userId).orElseThrow(() -> new IllegalStateException("Không tìm thấy user"));
        String handle = WorkReportPeopleNames.handleOf(user.getEmail());
        appUserRepository.delete(user);
        appUserRepository.flush();
        if (handle.isEmpty() || accountHandles().contains(handle)) return List.of();
        List<String> withoutPo = new ArrayList<>();
        for (WorkProjectMember m : memberRepository.findByHandleOrderByProjectIdAsc(handle)) {
            WorkProject p = projectRepository.lockById(m.getProjectId()).orElse(null);
            memberRepository.delete(m);
            memberRepository.flush();
            if (p != null && m.getRole() == WorkProjectRole.PO
                    && memberRepository.countByProjectIdAndRole(p.getId(), WorkProjectRole.PO) == 0) withoutPo.add(p.getName());
        }
        access.forgetCached();
        return withoutPo;
    }

    // ===== Luật dùng chung =====

    /** Khoá dòng dự án rồi mới xét quyền, để hai thao tác cùng lúc không cùng dựa trên danh sách thành viên cũ. */
    private WorkProject lock(Long id, String me, boolean admin) {
        WorkProject p = projectRepository.lockById(id == null ? -1L : id).orElseThrow(WorkProjectService::notFound);
        WorkProjectRole role = admin ? null : roleOf(id, me);
        if (!admin && (role == null || !role.canConfigure())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ Product Owner của dự án hoặc Admin mới sửa được dự án.");
        }
        return p;
    }

    private WorkProject lockOpen(Long id, String me, boolean admin) {
        WorkProject p = lock(id, me, admin);
        if (p.isClosed()) throw new IllegalStateException("Dự án đã đóng. Hãy mở lại dự án trước khi sửa.");
        return p;
    }

    private WorkProjectMember member(Long id, String who) {
        return memberRepository.findByProjectIdAndHandle(id, WorkReportPeopleNames.handleOf(who))
                .orElseThrow(() -> new IllegalStateException("Người này không ở trong dự án."));
    }

    private void assertNotLastPo(WorkProjectMember m) {
        if (m.getRole() == WorkProjectRole.PO && memberRepository.countByProjectIdAndRole(m.getProjectId(), WorkProjectRole.PO) <= 1) {
            throw new IllegalStateException("Dự án phải còn ít nhất một Product Owner. Hãy giao vai trò này cho người khác trước.");
        }
    }

    private WorkProject saveUnique(WorkProject p) {
        try {
            return projectRepository.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) {
            throw duplicated(p.getName()); // hai người lập cùng tên cùng lúc: khoá duy nhất của DB chặn người sau
        }
    }

    private static void apply(WorkProject p, Charter raw) {
        Charter c = raw == null ? Charter.EMPTY : raw;
        if (c.startDate() != null && c.endDate() != null && c.endDate().isBefore(c.startDate())) {
            throw new IllegalStateException("Ngày kết thúc dự án phải từ ngày bắt đầu trở đi.");
        }
        String url = text(c.charterUrl(), "Link điều lệ", MAX_URL);
        // Link được in ra trang cho người khác bấm: chặn javascript: và các kiểu khác
        if (url != null && !url.matches("(?i)https?://\\S+")) {
            throw new IllegalStateException("Link điều lệ phải bắt đầu bằng http:// hoặc https:// và không có khoảng trắng.");
        }
        p.setGoal(text(c.goal(), "Mục tiêu", MAX_TEXT));
        p.setScope(text(c.scope(), "Phạm vi", MAX_TEXT));
        p.setSuccessCriteria(text(c.successCriteria(), "Tiêu chí hoàn thành", MAX_TEXT));
        p.setRisks(text(c.risks(), "Rủi ro", MAX_TEXT));
        p.setCharterUrl(url);
        p.setStartDate(c.startDate());
        p.setEndDate(c.endDate());
    }

    private static String text(String value, String label, int max) {
        if (value == null || value.isBlank()) return null;
        String v = value.trim();
        if (v.length() > max) throw new IllegalStateException(label + " tối đa " + max + " ký tự.");
        return v;
    }

    private static void requireRole(WorkProjectRole role) {
        if (role == null) throw new IllegalStateException("Vai trò không hợp lệ.");
    }

    private static IllegalStateException duplicated(String name) {
        return new IllegalStateException("Đã có dự án tên \"" + name + "\".");
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy dự án.");
    }
}
