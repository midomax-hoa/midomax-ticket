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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Khung "việc đang giao cho bạn" + link /work-reports/open/{id} tới đúng việc (dùng cả cho chuông). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportOpenTaskFromListTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository repo;
    @Autowired private NotificationRepository notifications;

    private MockHttpServletRequestBuilder as(String handle, MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "name", handle, "email", handle + "@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_IT")), token, "name")));
    }

    private WorkReport task(String title, String assignee, Long parentId, String status, LocalDateTime due) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName("ZqDuAn");
        r.setAssignee(assignee);
        r.setCreatedBy("zqsep");
        r.setParentId(parentId);
        r.setStatus(status);
        r.setDueDate(due);
        return repo.save(r);
    }

    @Test
    void khungLietKeCaViecConVaKhopBoDem() throws Exception {
        WorkReport parent = task("ZqCha", "zqsep", null, "PROGRESS", null);
        WorkReport child = task("ZqCon", "zqan", parent.getId(), "PLANNING", null);
        WorkReport late = task("ZqTre", "zqan", null, "PROGRESS", LocalDateTime.now().minusDays(2));
        task("ZqXong", "zqan", null, "COMPLETED", null);
        task("ZqDeSau", "zqan", null, "BACKLOG", null);

        var result = mockMvc.perform(as("zqan", get("/work-reports"))).andExpect(status().isOk()).andReturn();
        @SuppressWarnings("unchecked")
        var items = (List<WorkReportPersonalTaskList.Item>) result.getModelAndView().getModel().get("myAssignedTasks");
        assertThat(items).extracting(WorkReportPersonalTaskList.Item::title).containsExactly("ZqTre", "ZqCon");
        assertThat(items.get(0).dueClass()).isEqualTo("over");
        assertThat(items.get(1).parentTitle()).isEqualTo("ZqCha");
        assertThat(result.getModelAndView().getModel().get("headerCounters")).extracting("assignedToMe").isEqualTo(2L);
        assertThat(result.getResponse().getContentAsString())
                .contains("/work-reports/open/" + child.getId()).contains("/work-reports/open/" + late.getId());
    }

    @Test
    void linkToiDungTrangVaViecGoc() throws Exception {
        WorkReport parent = task("ZqCha", "zqsep", null, "PROGRESS", null);
        WorkReport child = task("ZqCon", "zqan", parent.getId(), "PLANNING", null);
        List<WorkReport> newer = new ArrayList<>();
        for (int i = 0; i < 50; i++) newer.add(task("ZqMoi" + i, "zqan", null, "PLANNING", null));

        String url = "/work-reports?view=list&page=2&open=" + child.getId() + "&root=" + parent.getId();
        mockMvc.perform(as("zqan", get("/work-reports/open/" + child.getId()))).andExpect(redirectedUrl(url));
        String html = mockMvc.perform(as("zqan", get("/work-reports").param("view", "list").param("page", "2")))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("id=\"task-row-" + parent.getId() + "\"");

        Long oldestNew = newer.get(0).getId();
        mockMvc.perform(as("zqan", get("/work-reports/open/" + oldestNew)))
                .andExpect(redirectedUrl("/work-reports?view=list&page=1&open=" + oldestNew + "&root=" + oldestNew));
    }

    @Test
    void viecBacklogVeTabBacklog() throws Exception {
        Long id = task("ZqDeSau", "zqan", null, "BACKLOG", null).getId();
        mockMvc.perform(as("zqan", get("/work-reports/open/" + id)))
                .andExpect(redirectedUrl("/work-reports?view=backlog&open=" + id + "&root=" + id));
    }

    @Test
    void nguoiNgoaiVaViecDaXoaChiNhanThongBao() throws Exception {
        Long id = task("ZqRieng", "zqan", null, "PLANNING", null).getId();
        mockMvc.perform(as("zqla", get("/work-reports/open/" + id)))
                .andExpect(redirectedUrl("/work-reports")).andExpect(flash().attributeExists("openTaskError"));
        mockMvc.perform(as("zqan", get("/work-reports/open/999999999")))
                .andExpect(redirectedUrl("/work-reports")).andExpect(flash().attributeExists("openTaskError"));
    }

    @Test
    void chuongGiaoViecTroToiDungViec() throws Exception {
        mockMvc.perform(as("zqsep", post("/work-reports/create").param("taskTitle", "ZqGiaoMoi").param("assignee", "zqan")));
        Long id = repo.findByAssigneeOrderByUpdatedAtDesc("zqan").get(0).getId();
        assertThat(notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of("zqan")))
                .extracting(Notification::getLinkUrl).containsExactly("/work-reports/open/" + id);
    }
}
