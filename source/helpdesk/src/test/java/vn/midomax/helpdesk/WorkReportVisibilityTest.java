package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Luật xem báo cáo công việc: chỉ người tạo / được giao / được tag (kể cả Admin). */
class WorkReportVisibilityTest {

    private static WorkReport report(long id, Long parentId, String createdBy, String assignee, String watchers) {
        WorkReport r = new WorkReport();
        r.setId(id);
        r.setParentId(parentId);
        r.setCreatedBy(createdBy);
        r.setAssignee(assignee);
        r.setWatchers(watchers);
        return r;
    }

    @Test
    void onlyCreatorAssigneeAndTaggedPeopleSeeAReport() {
        WorkReport r = report(1, null, "an", "binh", "chi, Dung");
        List<WorkReport> all = List.of(r);

        assertThat(WorkReportVisibility.filter(all, "an")).containsExactly(r);
        assertThat(WorkReportVisibility.filter(all, "BINH")).containsExactly(r);
        assertThat(WorkReportVisibility.filter(all, "dung")).containsExactly(r);
        // Người không liên quan — kể cả admin — không thấy; "chi" không khớp lẫn "chien"
        assertThat(WorkReportVisibility.filter(all, "admin")).isEmpty();
        assertThat(WorkReportVisibility.filter(all, "chien")).isEmpty();
        assertThat(WorkReportVisibility.filter(all, "")).isEmpty();
    }

    @Test
    void ownerSeesWholeSubtreeButChildAssigneeOnlySeesParentNotSiblings() {
        WorkReport parent = report(10, null, "an", "an", null);
        WorkReport childOfBinh = report(11, 10L, "an", "binh", null);
        WorkReport childOfChi = report(12, 10L, "chi", "chi", null);
        WorkReport grandChild = report(13, 11L, "binh", "dung", null);
        WorkReport unrelated = report(20, null, "khac", "khac", null);
        List<WorkReport> all = List.of(parent, childOfBinh, childOfChi, grandChild, unrelated);

        // Chủ việc cha thấy cả cây (kể cả việc con người khác tạo)
        assertThat(WorkReportVisibility.filter(all, "an"))
                .containsExactly(parent, childOfBinh, childOfChi, grandChild);
        // Được giao việc con: thấy việc cha làm ngữ cảnh + nhánh của mình, không thấy việc con của chi
        assertThat(WorkReportVisibility.filter(all, "binh"))
                .containsExactly(parent, childOfBinh, grandChild);
        // Được giao việc cháu: thấy chuỗi cha ông, không thấy nhánh anh em
        assertThat(WorkReportVisibility.filter(all, "dung"))
                .containsExactly(parent, childOfBinh, grandChild);
    }

    private static WorkReport inProject(String project, WorkReport r) {
        r.setProjectName(project);
        return r;
    }

    /** Dự án xét theo việc cha gốc: việc con ghi tên lệch vẫn theo cha, việc con chỉ "ghi tên" dự án thì không lộ ra. */
    @Test
    void projectScopeFollowsRootTaskNotChildName() {
        WorkReport root = inProject("  KHO Hàng ", report(1, null, "an", "an", null));
        WorkReport childOtherName = inProject("Dự án chung", report(2, 1L, "an", "an", null));
        WorkReport foreignRoot = inProject("Lương", report(3, null, "an", "an", null));
        WorkReport foreignChild = inProject("Kho hàng", report(4, 3L, "an", "an", null));
        WorkReport noAccent = inProject("Kho hang", report(5, null, "an", "an", null));
        WorkReport noProject = inProject(null, report(6, null, "an", "an", null));
        WorkReport orphan = inProject("Kho hàng", report(7, 999L, "an", "an", null)); // cha đã bị xoá
        List<WorkReport> all = List.of(root, childOtherName, foreignRoot, foreignChild, noAccent, noProject, orphan);
        Set<String> kho = Set.of(WorkProject.keyOf("Kho hàng"));

        var member = new WorkProjectAccess.Scope(kho, Set.of());
        assertThat(WorkReportVisibility.filter(all, "binh", member)).containsExactly(root, childOtherName, orphan);
        assertThat(WorkReportVisibility.editableIds(all, "binh", member)).as("thành viên chỉ xem").isEmpty();

        var manager = new WorkProjectAccess.Scope(kho, kho);
        assertThat(WorkReportVisibility.editableIds(all, "binh", manager)).containsExactlyInAnyOrder(1L, 2L, 7L);

        assertThat(WorkReportVisibility.filter(all, "binh")).as("không ở dự án nào: như cũ").isEmpty();
    }
}
