package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** File tĩnh được trình duyệt giữ lại (hỏi lại bằng 304), trang HTML thì không; chỉ mục truy vấn có đủ. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StaticCacheAndQueryIndexTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void fileCssDuocGiuLaiVaHoiLaiBangLastModified() throws Exception {
        var response = mockMvc.perform(get("/css/kamito-theme.css"))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-cache").doesNotContain("no-store");
        String lastModified = response.getHeader(HttpHeaders.LAST_MODIFIED);
        assertThat(lastModified).isNotBlank();

        mockMvc.perform(get("/css/kamito-theme.css").header(HttpHeaders.IF_MODIFIED_SINCE, lastModified))
                .andExpect(status().isNotModified());
    }

    @Test
    void trangHtmlSauDangNhapVanNoStore() throws Exception {
        OidcIdToken token = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", "Nguoi Kiem Thu", "email", "kiemthu@midomax.vn"));
        var admin = oidcLogin().oidcUser(
                new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name"));

        var response = mockMvc.perform(get("/admin-home").with(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
    }

    @Test
    void cacChiMucTruyVanDaDuocTao() {
        coChiMuc("notifications", "recipient,read_status,created_at");
        coChiMuc("tickets", "reporter_name");
        coChiMuc("tickets", "assignee,status");
        coChiMuc("tickets", "status");
        coChiMuc("work_subtasks", "work_report_id");
        coChiMuc("work_comments", "work_report_id");
        coChiMuc("work_reports", "parent_id");
    }

    /** Kiểm theo các cột đứng đầu, không theo tên: migration bỏ qua nếu DB đã có chỉ mục tương đương. */
    private void coChiMuc(String table, String columns) {
        List<String> indexes = jdbcTemplate.queryForList(
                "SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = ? GROUP BY index_name",
                String.class, table);
        assertThat(indexes)
                .as("chỉ mục %s(%s)", table, columns)
                .anyMatch(found -> (found.toLowerCase() + ",").startsWith(columns + ","));
    }
}
