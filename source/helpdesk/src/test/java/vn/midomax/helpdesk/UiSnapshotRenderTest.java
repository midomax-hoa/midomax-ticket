package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Chụp HTML đã render của các trang chính (đăng nhập giả lập ADMIN) ra target/ui-snapshots/
 * để soát giao diện bằng trình duyệt mà không cần mật khẩu thật.
 *
 * Chỉ chạy khi bật cờ:  mvnw test -Dtest=UiSnapshotRenderTest -Dui.snapshot=true
 * Sau đó phục vụ thư mục snapshot cùng src/main/resources/static rồi mở bằng trình duyệt.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfSystemProperty(named = "ui.snapshot", matches = "true")
class UiSnapshotRenderTest {

    /** Tên file snapshot → đường dẫn trang. Không có trang đăng nhập (giữ giao diện cũ). */
    private static final Map<String, String> PAGES = new LinkedHashMap<>();
    static {
        PAGES.put("user-home", "/user-home");
        PAGES.put("admin-home", "/admin-home");
        PAGES.put("dashboard", "/dashboard");
        PAGES.put("ticket-management", "/ticket-management");
        PAGES.put("network", "/network");
        PAGES.put("renewals", "/renewals");
        PAGES.put("assets", "/assets");
        PAGES.put("licenses", "/assets/licenses");
        PAGES.put("handover-records", "/assets/handover-records");
        PAGES.put("expenses", "/expenses");
        PAGES.put("invoices", "/expenses/invoices");
        PAGES.put("reconcile", "/expenses/reconcile");
        PAGES.put("schedule", "/schedule");
        PAGES.put("attendance-checkin", "/attendance/checkin");
        PAGES.put("attendance-my", "/attendance/my");
        PAGES.put("work-reports", "/work-reports");
        PAGES.put("work-reports-board", "/work-reports?view=board");
        PAGES.put("employees", "/employees");
        PAGES.put("attendance", "/attendance");
        PAGES.put("timesheet", "/attendance/timesheet");
        PAGES.put("gps-locations", "/attendance/locations");
        PAGES.put("gps-permissions", "/attendance/gps-permissions");
        PAGES.put("attendance-shifts", "/attendance/shifts");
        PAGES.put("attendance-devices", "/attendance/devices");
        PAGES.put("work-reports-calendar", "/work-reports?view=calendar");
        PAGES.put("work-reports-all", "/work-reports?dateFilter=ALL");
        PAGES.put("work-reports-timeline","/work-reports?view=timeline");
        PAGES.put("work-reports-dashboard", "/work-reports?view=dashboard");
        PAGES.put("work-reports-backlog", "/work-reports?view=backlog");
        PAGES.put("admin-users", "/admin/users");
        PAGES.put("profile", "/profile");
    }

    @Autowired
    private MockMvc mockMvc;

    private DefaultOidcUser admin() {
        OidcIdToken idToken = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", "Nguoi Kiem Thu", "email", "kiemthu@midomax.vn"));
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), idToken, "name");
    }

    @Test
    void chupHtmlCacTrangChinh() throws Exception {
        Path out = Path.of("target", "ui-snapshots");
        Files.createDirectories(out);
        List<String> failed = new ArrayList<>();
        for (Map.Entry<String, String> page : PAGES.entrySet()) {
            try {
                MvcResult res = mockMvc.perform(get(page.getValue()).with(oidcLogin().oidcUser(admin()))).andReturn();
                int status = res.getResponse().getStatus();
                if (status != 200) { failed.add(page.getKey() + " → HTTP " + status); continue; }
                res.getResponse().setCharacterEncoding("UTF-8");
                Files.writeString(out.resolve(page.getKey() + ".html"), res.getResponse().getContentAsString(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                failed.add(page.getKey() + " → " + e.getClass().getSimpleName() + ": " + e.getMessage());
            }
        }
        assertThat(failed).as("Trang không render được").isEmpty();
    }
}
