package vn.midomax.helpdesk;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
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

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lọc nhiều dự án: ?project=A&project=B áp cho mọi chế độ xem và file Excel; tên dự án có dấu phẩy vẫn đúng. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportMultiProjectFilterTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository repo;

    @BeforeEach
    void data() {
        task("ZqViecA", "ZqA, kho", "PROGRESS");
        task("ZqViecB", "ZqB", "PROGRESS");
        task("ZqViecC", "ZqC", "PROGRESS");
        task("ZqSauB", "ZqB", "BACKLOG");
        task("ZqSauC", "ZqC", "BACKLOG");
    }

    private void task(String title, String project, String status) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName(project);
        r.setAssignee("zqloc");
        r.setCreatedBy("zqloc");
        r.setStatus(status);
        repo.save(r);
    }

    private MockHttpServletRequestBuilder me(MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "zqloc", "name", "zqloc", "email", "zqloc@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_IT")), token, "name")));
    }

    private Map<String, Object> model(String view, String... projects) throws Exception {
        var req = get("/work-reports").param("view", view);
        if (projects.length > 0) req.param("project", projects);
        return mockMvc.perform(me(req)).andExpect(status().isOk()).andReturn().getModelAndView().getModel();
    }

    private static Set<?> projectsOf(Map<String, Object> model) {
        return new TreeSet<>(((Map<?, ?>) model.get("reportsByProjectMap")).keySet());
    }

    @Test
    void chonHaiDuAnChiHienHaiDuAn() throws Exception {
        assertThat(projectsOf(model("list", "ZqA, kho", "ZqB")).toString()).isEqualTo("[ZqA, kho, ZqB]");
        assertThat(projectsOf(model("list", "ZqA, kho"))).hasSize(1); // dấu phẩy không bị tách
        assertThat(projectsOf(model("list", "zqb"))).isEmpty(); // khác hoa thường = dự án khác
        assertThat(projectsOf(model("list"))).hasSize(3);
        assertThat(projectsOf(model("list", "ALL"))).hasSize(3);
    }

    @Test
    void apChoBangBacklogDashboard() throws Exception {
        String board = mockMvc.perform(me(get("/work-reports").param("view", "board").param("project", "ZqA, kho", "ZqB")))
                .andReturn().getResponse().getContentAsString();
        assertThat(board).contains("2 dự án").contains("wr-quick-project")
                .contains("project=ZqA,%20kho&amp;project=ZqB"); // link đổi tab giữ đủ cả hai
        @SuppressWarnings("unchecked")
        List<WorkReport> backlog = (List<WorkReport>) model("backlog", "ZqA, kho", "ZqB").get("backlogItems");
        assertThat(backlog).extracting(WorkReport::getTaskTitle).containsExactly("ZqSauB");
        assertThat(model("dashboard", "ZqA, kho", "ZqB").get("dashTotals")).extracting("total").isEqualTo(2L);
    }

    @Test
    void xuatExcelTheoDuAnDaChon() throws Exception {
        byte[] file = mockMvc.perform(me(get("/work-reports/export").param("project", "ZqA, kho", "ZqB")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var wb = WorkbookFactory.create(new ByteArrayInputStream(file))) {
            Sheet s = wb.getSheetAt(0);
            assertThat(List.of(s.getRow(3).getCell(3).getStringCellValue(), s.getRow(4).getCell(3).getStringCellValue()))
                    .containsExactly("ZqViecA", "ZqViecB");
            assertThat(s.getLastRowNum()).isEqualTo(4);
        }
    }
}
