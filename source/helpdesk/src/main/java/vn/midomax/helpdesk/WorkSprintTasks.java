package vn.midomax.helpdesk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Việc nào thuộc sprint nào: sprint ghi ở việc cha, việc con ăn theo; việc cha phải còn đúng dự án của sprint. */
final class WorkSprintTasks {

    private WorkSprintTasks() {
    }

    static boolean isRoot(WorkReport r) {
        return r.getParentId() == null || r.getParentId() <= 0;
    }

    /** Việc xong = trạng thái Hoàn thành (100% mà còn chờ chốt thì chưa tính). */
    static boolean isDone(WorkReport r) {
        return "COMPLETED".equalsIgnoreCase(r.getStatus());
    }

    static boolean inProject(WorkReport r, WorkProject p) {
        return isRoot(r) && WorkProject.keyOf(r.getProjectName()).equals(p.getNameKey());
    }

    static List<WorkReport> rootsOf(WorkSprint s, WorkProject p, Collection<WorkReport> tasks) {
        return tasks.stream().filter(r -> s.getId().equals(r.getSprintId()) && !r.isBacklog() && inProject(r, p)).toList();
    }

    /** Id của các việc này và mọi việc con, cháu bên dưới. */
    static Set<Long> withDescendants(Collection<WorkReport> roots, Collection<WorkReport> all) {
        Map<Long, List<Long>> kids = new HashMap<>();
        for (WorkReport r : all) {
            if (!isRoot(r)) kids.computeIfAbsent(r.getParentId(), k -> new ArrayList<>()).add(r.getId());
        }
        Set<Long> ids = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        roots.forEach(r -> queue.add(r.getId()));
        while (!queue.isEmpty()) {
            Long id = queue.poll();
            if (ids.add(id)) queue.addAll(kids.getOrDefault(id, List.of()));
        }
        return ids;
    }
}
