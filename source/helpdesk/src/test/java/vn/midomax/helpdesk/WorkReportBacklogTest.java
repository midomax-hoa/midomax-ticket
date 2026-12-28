package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tab Backlog: việc "để sau" chỉ hiện ở tab riêng, không lên Bảng / Danh sách; đưa lên Bảng = đổi trạng thái. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportBacklogTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository workReportRepository;

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub", "name", "Nguoi Tao", "email", "nguoitao@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name")));
    }

    private String page(String view) throws Exception {
        return mockMvc.perform(asAdmin(get("/work-reports").param("view", view).param("dateFilter", "ALL")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void backlogItemsLiveOnlyInBacklogTabUntilMovedToBoard() throws Exception {
        String created = mockMvc.perform(asAdmin(post("/work-reports/api/quick-create")
                        .param("taskTitle", "Ý tưởng để sau <x>").param("status", "BACKLOG")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(created).contains("\"status\":\"success\"");
        WorkReport item = workReportRepository.findAll().stream()
                .filter(r -> "Ý tưởng để sau <x>".equals(r.getTaskTitle())).findFirst().orElseThrow();
        assertThat(item.isBacklog()).isTrue();
        String marker = "data-id=\"" + item.getId() + "\"";

        String backlog = page("backlog");
        assertThat(backlog).contains("class=\"wr-panel wr-bl\"", marker, "Ý tưởng để sau &lt;x&gt;", "/js/work-report-backlog.js", "wr-tab-count");
        assertThat(page("board")).doesNotContain(marker);
        assertThat(page("list")).doesNotContain("Ý tưởng để sau &lt;x&gt;");

        String body = mockMvc.perform(asAdmin(post("/work-reports/update-inline")
                        .param("id", String.valueOf(item.getId())).param("status", "PLANNING")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).isEqualTo("success");
        assertThat(page("board")).contains(marker);
        assertThat(page("backlog")).doesNotContain(marker);
    }

    @Test
    void backlogBuilderKeepsParentsOnlyAndSortsByPriority() {
        WorkReport low = backlog(1L, "LOW"), urgent = backlog(2L, "URGENT"), child = backlog(3L, "URGENT");
        child.setParentId(1L);
        WorkReport onBoard = backlog(4L, "URGENT");
        onBoard.setStatus("PLANNING");
        assertThat(WorkReportBacklogViewBuilder.build(List.of(low, urgent, child, onBoard), "ALL", WorkReportProjectFilter.ALL))
                .extracting(WorkReport::getId).containsExactly(2L, 1L);
    }

    @Test
    void excludeBacklogDropsBacklogParentsAndTheirChildren() {
        WorkReport parked = backlog(1L, "NORMAL"), childOfParked = backlog(2L, "NORMAL"), normal = backlog(3L, "NORMAL");
        childOfParked.setStatus("PROGRESS");
        childOfParked.setParentId(1L);
        normal.setStatus("PLANNING");
        assertThat(WorkReportBacklogViewBuilder.excludeBacklog(List.of(parked, childOfParked, normal)))
                .extracting(WorkReport::getId).containsExactly(3L);
    }

    @Test
    void childTaskCannotBeMovedToBacklog() throws Exception {
        WorkReport parent = saved("Cha backlog test", "PLANNING", 0, null);
        WorkReport child = saved("Con backlog test", "PLANNING", 0, parent.getId());

        String body = mockMvc.perform(asAdmin(post("/work-reports/update-inline")
                        .param("id", String.valueOf(child.getId())).param("status", "BACKLOG")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).startsWith("error: ").contains("Backlog");
        assertThat(workReportRepository.findById(child.getId()).orElseThrow().isBacklog()).isFalse();
    }

    @Test
    void reopeningCompletedTaskLowersProgressSoItIsNoLongerDone() throws Exception {
        WorkReport done = saved("Mo lai test", "COMPLETED", 100, null);

        String body = mockMvc.perform(asAdmin(post("/work-reports/update-inline")
                        .param("id", String.valueOf(done.getId())).param("status", "PROGRESS")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).isEqualTo("success");
        workReportRepository.flush(); // mốc hoàn thành được chấm ở @PreUpdate lúc flush
        WorkReport reopened = workReportRepository.findById(done.getId()).orElseThrow();
        assertThat(reopened.getProgressPercentage()).isEqualTo(90);
        assertThat(reopened.getCompletedAt()).isNull();
        assertThat(reopened.getOwnerConfirmed()).isFalse();
    }

    private WorkReport saved(String title, String status, int progress, Long parentId) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName("Helpdesk");
        r.setAssignee("nguoitao");
        r.setCreatedBy("nguoitao");
        r.setStatus(status);
        r.setProgressPercentage(progress);
        r.setParentId(parentId);
        return workReportRepository.save(r);
    }

    private WorkReport backlog(Long id, String priority) {
        WorkReport r = new WorkReport();
        r.setId(id);
        r.setStatus("BACKLOG");
        r.setPriority(priority);
        return r;
    }
}
