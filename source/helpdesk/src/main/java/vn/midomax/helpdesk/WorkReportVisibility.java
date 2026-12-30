package vn.midomax.helpdesk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Luật xem báo cáo công việc — áp cho MỌI tài khoản, kể cả Admin / Manager / IT:
 * - Thấy trực tiếp: báo cáo mình tạo, được giao (assignee) hoặc được tag (watchers).
 * - Thấy trực tiếp một báo cáo thì thấy luôn toàn bộ việc con của nó (cây công việc của mình).
 * - Chỉ được giao / tag một việc con thì thấy thêm các việc cha bên trên để cây không bị gãy,
 *   nhưng KHÔNG thấy các việc con khác cùng cha.
 * - Thành viên một dự án đã lập thấy mọi việc của dự án; PO / Scrum Master sửa được mọi việc đó (Scope).
 *   Việc thuộc dự án nào xét theo tên ghi ở việc cha gốc, vì tên ghi ở việc con có thể lệch.
 */
final class WorkReportVisibility {

    private WorkReportVisibility() {
    }

    /** Mình là người tạo, người được giao hoặc nằm trong danh sách tag của báo cáo. */
    static boolean isDirect(WorkReport r, String me) {
        if (r == null || me == null || me.isBlank()) return false;
        String handle = me.trim();
        if (handle.equalsIgnoreCase(trim(r.getCreatedBy())) || handle.equalsIgnoreCase(trim(r.getAssignee()))) {
            return true;
        }
        if (r.getWatchers() != null) {
            for (String w : r.getWatchers().split(",")) {
                if (handle.equalsIgnoreCase(trim(w))) return true;
            }
        }
        return false;
    }

    /**
     * Id các báo cáo mình được SỬA: thấy trực tiếp + việc con của chúng. Việc cha chỉ hiện làm ngữ cảnh
     * (xem + bình luận) — không sửa được, nếu không người làm việc con tự tag mình vào việc cha rồi
     * thấy luôn các việc con khác.
     */
    static Set<Long> editableIds(List<WorkReport> all, String me) {
        return editableIds(all, me, WorkProjectAccess.Scope.NONE);
    }

    /** Như trên, cộng mọi việc của các dự án mình là PO / Scrum Master. */
    static Set<Long> editableIds(List<WorkReport> all, String me, WorkProjectAccess.Scope scope) {
        return ids(all, me, scope.manageNames(), false);
    }

    /** Id các báo cáo mình được thấy, tính trên TOÀN BỘ báo cáo (cần đủ cây cha/con). */
    static Set<Long> visibleIds(List<WorkReport> all, String me) {
        return visibleIds(all, me, WorkProjectAccess.Scope.NONE);
    }

    /** Như trên, cộng mọi việc của các dự án mình tham gia. */
    static Set<Long> visibleIds(List<WorkReport> all, String me, WorkProjectAccess.Scope scope) {
        return ids(all, me, scope.viewNames(), true);
    }

    private static Set<Long> ids(List<WorkReport> all, String me, Set<String> projectNames, boolean withAncestors) {
        if (all == null || all.isEmpty() || me == null || me.isBlank()) return Collections.emptySet();
        Map<Long, WorkReport> byId = new HashMap<>();
        Map<Long, List<WorkReport>> childrenOf = new HashMap<>();
        Set<Long> direct = new LinkedHashSet<>();
        for (WorkReport r : all) {
            byId.put(r.getId(), r);
            if (isChild(r)) childrenOf.computeIfAbsent(r.getParentId(), k -> new ArrayList<>()).add(r);
            if (isDirect(r, me)) direct.add(r.getId());
        }

        Set<Long> visible = new HashSet<>(direct);
        // Việc gốc (không có cha, hoặc cha đã bị xoá) của dự án mình: việc con bên dưới đi theo ở bước kế tiếp
        if (!projectNames.isEmpty()) {
            for (WorkReport r : all) {
                boolean root = !isChild(r) || !byId.containsKey(r.getParentId());
                if (root && projectNames.contains(WorkProject.keyOf(r.getProjectName()))) visible.add(r.getId());
            }
        }
        // Đi xuống: toàn bộ việc con (mọi cấp) của các báo cáo trên
        Deque<Long> queue = new ArrayDeque<>(visible);
        while (!queue.isEmpty()) {
            for (WorkReport child : childrenOf.getOrDefault(queue.poll(), Collections.emptyList())) {
                if (visible.add(child.getId())) queue.add(child.getId());
            }
        }
        if (!withAncestors) return visible;
        // Đi lên: các việc cha làm ngữ cảnh (không mở rộng xuống các nhánh anh em)
        for (Long id : direct) {
            WorkReport cur = byId.get(id);
            int guard = 0;
            while (cur != null && isChild(cur) && guard++ < 50) {
                visible.add(cur.getParentId());
                cur = byId.get(cur.getParentId());
            }
        }
        return visible;
    }

    /** Giữ nguyên thứ tự của danh sách gốc, chỉ bỏ các báo cáo mình không được thấy. */
    static List<WorkReport> filter(List<WorkReport> all, String me) {
        return filter(all, me, WorkProjectAccess.Scope.NONE);
    }

    static List<WorkReport> filter(List<WorkReport> all, String me, WorkProjectAccess.Scope scope) {
        Set<Long> ids = visibleIds(all, me, scope);
        return all == null ? Collections.emptyList()
                : all.stream().filter(r -> ids.contains(r.getId())).collect(Collectors.toList());
    }

    private static boolean isChild(WorkReport r) {
        return r.getParentId() != null && r.getParentId() > 0;
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
