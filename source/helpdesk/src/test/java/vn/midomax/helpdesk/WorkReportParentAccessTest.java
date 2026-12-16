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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Không được tạo việc con dưới báo cáo mình không có quyền: nếu được, người tạo việc con
 * sẽ "thấy" báo cáo cha qua luật tổ tiên rồi đọc/sửa được báo cáo của người khác.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportParentAccessTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository workReportRepository;

    private MockHttpServletRequestBuilder as(String handle, MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "name", handle, "email", handle + "@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_IT")), token, "name")));
    }

    private WorkReport othersReport() {
        WorkReport r = new WorkReport();
        r.setTaskTitle("ZqParent của userb");
        r.setProjectName("Helpdesk");
        r.setAssignee("userb");
        r.setCreatedBy("userb");
        r.setStatus("PLANNING");
        r.setProgressPercentage(0);
        return workReportRepository.save(r);
    }

    private long childrenOf(Long parentId) {
        return workReportRepository.findAll().stream().filter(r -> parentId.equals(r.getParentId())).count();
    }

    @Test
    void cannotCreateChildUnderOthersReportViaForm() throws Exception {
        WorkReport parent = othersReport();
        mockMvc.perform(as("usera", post("/work-reports/create")
                        .param("taskTitle", "lén").param("parentId", parent.getId().toString())))
                .andExpect(status().isForbidden());
        assertThat(childrenOf(parent.getId())).isZero();
    }

    @Test
    void cannotCreateChildUnderOthersReportViaQuickCreate() throws Exception {
        WorkReport parent = othersReport();
        mockMvc.perform(as("usera", post("/work-reports/api/quick-create")
                        .param("taskTitle", "lén").param("parentId", parent.getId().toString())))
                .andExpect(status().isForbidden());
        assertThat(childrenOf(parent.getId())).isZero();
    }

    @Test
    void childAssigneeCanViewAndCommentParentButNotEditIt() throws Exception {
        WorkReport parent = othersReport();
        WorkReport child = new WorkReport();
        child.setTaskTitle("ZqChild giao cho usera");
        child.setProjectName("Helpdesk");
        child.setAssignee("usera");
        child.setCreatedBy("userb");
        child.setStatus("PLANNING");
        child.setProgressPercentage(0);
        child.setParentId(parent.getId());
        workReportRepository.save(child);
        String pid = parent.getId().toString();

        // Xem + bình luận việc cha: được
        mockMvc.perform(as("usera", org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/work-reports/detail/" + pid))).andExpect(status().isOk());
        mockMvc.perform(as("usera", post("/work-reports/comments/add")
                .param("workReportId", pid).param("author", "usera").param("content", "hỏi chút"))).andExpect(status().is2xxSuccessful());
        // Sửa việc cha (tự tag mình vào, đổi trạng thái), thêm việc con vào cha: không được
        mockMvc.perform(as("usera", post("/work-reports/update-inline")
                .param("id", pid).param("watchers", "usera"))).andExpect(status().isForbidden());
        mockMvc.perform(as("usera", post("/work-reports/api/quick-create")
                .param("taskTitle", "x").param("parentId", pid))).andExpect(status().isForbidden());
        assertThat(workReportRepository.findById(parent.getId()).orElseThrow().getWatchers()).isNullOrEmpty();
        // Việc con của chính mình vẫn sửa được
        mockMvc.perform(as("usera", post("/work-reports/update-inline")
                .param("id", child.getId().toString()).param("progress", "50"))).andExpect(status().isOk());
    }

    @Test
    void ownerCanStillCreateChild() throws Exception {
        WorkReport parent = othersReport();
        mockMvc.perform(as("userb", post("/work-reports/api/quick-create")
                        .param("taskTitle", "việc con hợp lệ").param("parentId", parent.getId().toString())))
                .andExpect(status().isOk());
        assertThat(childrenOf(parent.getId())).isEqualTo(1);
    }
}
