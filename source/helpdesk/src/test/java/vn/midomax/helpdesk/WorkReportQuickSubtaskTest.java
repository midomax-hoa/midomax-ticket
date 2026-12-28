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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** Thêm việc con nhanh trong popup chi tiết: chỉ gửi tên → giao cho người phụ trách việc cha + báo chuông. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportQuickSubtaskTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository repo;
    @Autowired private NotificationRepository notifications;

    private MockHttpServletRequestBuilder as(String handle, MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "name", handle, "email", handle + "@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_IT")), token, "name")));
    }

    private MockHttpServletRequestBuilder quickAdd(Long parentId) {
        return post("/work-reports/api/create-subtask").param("parentId", parentId.toString())
                .param("taskTitle", "ZqConNhanh").param("status", "PLANNING");
    }

    private WorkReport parent() {
        WorkReport r = new WorkReport();
        r.setTaskTitle("ZqCha");
        r.setProjectName("ZqDuAn");
        r.setAssignee("zqan");
        r.setCreatedBy("zqsep");
        r.setStatus("PROGRESS");
        return repo.save(r);
    }

    @Test
    void chiCanTenLaTaoDuocVaBaoChuongNguoiLam() throws Exception {
        WorkReport parent = parent();
        mockMvc.perform(as("zqsep", quickAdd(parent.getId()))).andExpect(jsonPath("$.status").value("success"));
        WorkReport child = repo.findByParentIdOrderByCreatedAtAsc(parent.getId()).get(0);
        assertThat(child).extracting(WorkReport::getTaskTitle, WorkReport::getAssignee, WorkReport::getCreatedBy,
                WorkReport::getStatus, WorkReport::getProjectName)
                .containsExactly("ZqConNhanh", "zqan", "zqsep", "PLANNING", "ZqDuAn");
        assertThat(notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of("zqan")))
                .extracting(Notification::getLinkUrl).containsExactly("/work-reports/open/" + child.getId());
    }

    @Test
    void chonNguoiVaTienDoNgayTrongOThemNhanh() throws Exception {
        WorkReport parent = parent();
        mockMvc.perform(as("zqsep", quickAdd(parent.getId())).param("assignee", "zqbinh").param("watchers", "zqchi")
                .param("progress", "40")).andExpect(jsonPath("$.status").value("success"));
        WorkReport child = repo.findByParentIdOrderByCreatedAtAsc(parent.getId()).get(0);
        assertThat(child).extracting(WorkReport::getAssignee, WorkReport::getWatchers, WorkReport::getProgressPercentage, WorkReport::getStatus)
                .containsExactly("zqbinh", "zqchi", 40, "PROGRESS");
        assertThat(repo.findById(parent.getId()).orElseThrow().getProgressPercentage()).isEqualTo(40);
        assertThat(notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of("zqbinh"))).hasSize(1);
        assertThat(notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of("zqchi"))).hasSize(1);
        assertThat(notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of("zqan"))).isEmpty();
    }

    @Test
    void tuThemChoMinhThiKhongBaoChuong() throws Exception {
        mockMvc.perform(as("zqan", quickAdd(parent().getId()))).andExpect(jsonPath("$.status").value("success"));
        assertThat(notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of("zqan"))).isEmpty();
    }
}
