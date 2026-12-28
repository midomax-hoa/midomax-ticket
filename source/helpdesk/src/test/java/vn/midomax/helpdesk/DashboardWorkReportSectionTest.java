package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Trang Dashboard tổng quan nhúng khối Dashboard của Theo dõi công việc: chỉ người vào được phân hệ đó mới thấy,
 * và con số chỉ tính việc họ được xem (không tính Backlog, không tính việc của người khác).
 * Kèm khoá chuông thông báo: sidebar dùng chung tự gắn chuông cho trang chưa đặt sẵn.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DashboardWorkReportSectionTest {

    private static final String NO_GRANT_DEPT = "ZQXNOGRANT"; // phòng ban không có trong ma trận phân hệ

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private WorkReportRepository workReportRepository;

    private MvcResult dashboardAs(String handle) throws Exception {
        String email = handle + "@midomax.vn";
        AppUser u = new AppUser(email, "Zqx " + handle, "ROLE_USER");
        u.setDepartment(NO_GRANT_DEPT);
        appUserRepository.save(u);
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "email", email, "preferred_username", email));
        return mockMvc.perform(get("/dashboard").with(oidcLogin().oidcUser(new DefaultOidcUser(
                        List.of(new SimpleGrantedAuthority("ROLE_USER")), token, "preferred_username"))))
                .andExpect(status().isOk()).andReturn();
    }

    private WorkReport report(String title, String assignee, String status, Long parentId) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName("Zqx Dashboard");
        r.setAssignee(assignee);
        r.setCreatedBy("zqxboss");
        r.setStatus(status);
        r.setProgressPercentage("COMPLETED".equals(status) ? 100 : 0);
        r.setParentId(parentId);
        return workReportRepository.save(r);
    }

    @Test
    void nguoiCoViecThayKhoiCongViecTinhDungPhamViCuaMinh() throws Exception {
        WorkReport parent = report("Zqx việc cha", "zqxdash", "PROGRESS", null);
        report("Zqx việc con đã xong", "zqxdash", "COMPLETED", parent.getId());
        report("Zqx việc để sau", "zqxdash", "BACKLOG", null);       // Backlog không tính
        report("Zqx việc của người khác", "zqxother", "PROGRESS", null); // không được xem

        MvcResult result = dashboardAs("zqxdash");
        @SuppressWarnings("unchecked")
        Map<String, Long> totals = (Map<String, Long>) result.getModelAndView().getModel().get("dashTotals");
        assertThat(totals).containsEntry("total", 2L).containsEntry("completed", 1L);

        String html = result.getResponse().getContentAsString();
        assertThat(html).as("khối công việc + CSS biểu đồ").contains("id=\"dashWork\"", "class=\"wr-dash\"",
                "Việc theo trạng thái", "work-report-kamito-timeline-dashboard-detail.css");
        assertThat(html.indexOf("id=\"itScheduleModal\"")).as("trang render trọn vẹn sau khối công việc")
                .isGreaterThan(html.indexOf("id=\"dashWork\""));
    }

    @Test
    void nguoiKhongVaoDuocPhanHeKhongThayKhoiCongViec() throws Exception {
        report("Zqx việc của người khác", "zqxother", "PROGRESS", null);

        MvcResult result = dashboardAs("zqxnone");
        assertThat(result.getModelAndView().getModel()).doesNotContainKey("dashTotals");
        String html = result.getResponse().getContentAsString();
        assertThat(html).doesNotContain("id=\"dashWork\"").contains("id=\"itScheduleModal\"");
    }

    /** Chuông: khung thông báo + đoạn tự gắn chuông nằm trong sidebar nên trang nào có sidebar cũng có. */
    @Test
    void sidebarTuGanChuongChoTrangChuaCoSan() throws Exception {
        String html = dashboardAs("zqxbell").getResponse().getContentAsString();
        assertThat(html).contains("id=\"global-notif-dropdown\"", "ensureTopbarBell");
    }
}
