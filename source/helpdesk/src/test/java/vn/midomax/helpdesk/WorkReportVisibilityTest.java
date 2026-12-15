package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;

import java.util.List;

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
}
