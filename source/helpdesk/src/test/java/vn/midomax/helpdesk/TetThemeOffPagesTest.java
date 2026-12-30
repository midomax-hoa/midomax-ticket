package vn.midomax.helpdesk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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

/** Tắt giao diện Tết (mặc định khi test): HTML không còn dấu vết nào của theme. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TetThemeOffPagesTest {

    private static final String EMAIL = "tet.kiemthu@midomax.vn";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository appUserRepository;

    @BeforeEach
    void taoNguoiCoMaChamCong() {
        AppUser user = new AppUser(EMAIL, "Nguoi Kiem Thu", "ROLE_ADMIN");
        user.setEmployeeCode("TET2027");
        appUserRepository.save(user);
    }

    private String load(String path) throws Exception {
        OidcIdToken idToken = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", "Nguoi Kiem Thu", "email", EMAIL));
        DefaultOidcUser user = new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), idToken, "name");
        return mockMvc.perform(get(path).with(oidcLogin().oidcUser(user)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/login", "/admin-home", "/user-home", "/dashboard", "/ticket-management",
            "/attendance/checkin", "/attendance/my?month=2&year=2027"})
    void khongConDauVetTheme(String path) throws Exception {
        String html = load(path);

        assertThat(html).doesNotContain("tet-2027", "tet-sidebar", "tet-canh-mai", "tet-banner", "tet-lich-nghi",
                "tet-ngay-nghi", "tet-nhan-nghi", "--tet-", "data-tet=", "Phudu");
        // dashboard.html không có thẻ đóng html, lấy script cuối trang làm mốc
        assertThat(html).containsAnyOf("</html>", "Lỗi khi tải danh sách lịch làm việc IT");
    }

    @Test
    void trangChuGiuBannerShowroom() throws Exception {
        assertThat(load("/admin-home")).contains("class=\"ks-hero\"", "/images/kamito-logo-moi-do.png?v=1");
    }
}
