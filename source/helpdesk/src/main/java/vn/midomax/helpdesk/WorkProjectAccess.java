package vn.midomax.helpdesk;

import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.HashSet;
import java.util.Set;

/**
 * Phạm vi dự án của một người, để {@link WorkReportVisibility} cộng thêm việc của dự án họ tham gia.
 * Nạp tối đa một lần cho mỗi request (kiểm quyền vào phân hệ + lọc danh sách + quyền sửa dùng chung).
 */
@Service
public class WorkProjectAccess {

    private static final String CACHE_KEY = WorkProjectAccess.class.getName() + ".scope:";

    /** viewNames: dự án mình tham gia; manageNames: dự án mình là PO / Scrum Master. Tên đã qua WorkProject.keyOf. */
    public record Scope(Set<String> viewNames, Set<String> manageNames) {

        static final Scope NONE = new Scope(Set.of(), Set.of());

        boolean isEmpty() { return viewNames.isEmpty(); }

        /** projectName phải là tên ghi ở việc cha GỐC: tên ở việc con có thể lệch. */
        public boolean canManage(String projectName) { return manageNames.contains(WorkProject.keyOf(projectName)); }
    }

    private final WorkProjectMemberRepository memberRepository;

    public WorkProjectAccess(WorkProjectMemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    /** Dự án đã đóng vẫn nằm trong phạm vi: đóng chỉ khoá cấu hình, không giấu việc. */
    public Scope scopeOf(String who) {
        String handle = WorkReportPeopleNames.handleOf(who);
        if (handle.isEmpty()) return Scope.NONE;
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request == null) return load(handle); // ngoài request web (tác vụ nền)
        String key = CACHE_KEY + handle;
        if (request.getAttribute(key, RequestAttributes.SCOPE_REQUEST) instanceof Scope cached) return cached;
        Scope scope = load(handle);
        request.setAttribute(key, scope, RequestAttributes.SCOPE_REQUEST);
        return scope;
    }

    /** Gọi sau khi đổi thành viên / tên dự án để phần còn lại của request không dùng phạm vi cũ. */
    void forgetCached() {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request == null) return;
        for (String name : request.getAttributeNames(RequestAttributes.SCOPE_REQUEST)) {
            if (name.startsWith(CACHE_KEY)) request.removeAttribute(name, RequestAttributes.SCOPE_REQUEST);
        }
    }

    private Scope load(String handle) {
        Set<String> view = new HashSet<>();
        Set<String> manage = new HashSet<>();
        for (WorkProjectMemberRepository.ProjectRole p : memberRepository.findProjectRoles(handle)) {
            view.add(p.getNameKey());
            if (p.getRole().canManageWork()) manage.add(p.getNameKey());
        }
        return view.isEmpty() ? Scope.NONE : new Scope(view, manage);
    }
}
