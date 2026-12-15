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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phân hệ Báo cáo công việc mở cho trưởng phòng và cho người được tạo / giao / tag vào báo cáo,
 * dù phòng ban của họ chưa được cấp phân hệ — trước đây họ bị đẩy về trang chủ nên không xem được
 * báo cáo mình được tag.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportModuleAccessTest {

    private static final String NO_GRANT_DEPT = "ZQXNOGRANT"; // phòng ban không có trong ma trận phân hệ

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private WorkReportRepository workReportRepository;

    /** Principal như production sau CustomOidcUserService: name = email. */
    private MockHttpServletRequestBuilder as(String handle, MockHttpServletRequestBuilder req) {
        String email = handle + "@midomax.vn";
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "email", email, "preferred_username", email));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("ROLE_USER")), token, "preferred_username")));
    }

    private void user(String handle, boolean deptHead) {
        AppUser u = new AppUser(handle + "@midomax.vn", "Zqx " + handle, "ROLE_USER");
        u.setDepartment(NO_GRANT_DEPT);
        u.setDeptHead(deptHead);
        appUserRepository.save(u);
    }

    private void report(String title, String createdBy, String watchers) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName("Helpdesk");
        r.setAssignee(createdBy);
        r.setCreatedBy(createdBy);
        r.setWatchers(watchers);
        r.setStatus("PLANNING");
        r.setProgressPercentage(0);
        workReportRepository.save(r);
    }

    @Test
    void deptHeadTaggedInReportCanOpenModuleAndSeeIt() throws Exception {
        user("zqxhead", true);
        report("ZqxAccess việc tag trưởng phòng", "zqxboss", "someone, zqxhead");

        mockMvc.perform(as("zqxhead", get("/work-reports/api/suggest").param("q", "ZqxAccess")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].title").value("ZqxAccess việc tag trưởng phòng"));
    }

    @Test
    void plainUserGetsModuleOnlyOnceInvolvedInAReport() throws Exception {
        user("zqxplain", false);
        user("zqxan", false);

        // Chưa liên quan báo cáo nào, phòng ban chưa cấp: vẫn bị chặn như trước
        mockMvc.perform(as("zqxplain", get("/work-reports"))).andExpect(redirectedUrl("/"));

        // Được tag vào 1 báo cáo thì vào được — nhưng "zqxan" không khớp lẫn tag "zqxanh"
        report("ZqxAccess việc tag user thường", "zqxboss", "zqxanh,zqxplain");
        mockMvc.perform(as("zqxplain", get("/work-reports/api/suggest").param("q", "ZqxAccess")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));
        mockMvc.perform(as("zqxan", get("/work-reports"))).andExpect(redirectedUrl("/"));
    }
}
