package vn.midomax.helpdesk;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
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

/**
 * Các biến dùng chung của @ControllerAdvice chỉ truy vấn khi được đọc, và các truy vấn thu hẹp
 * phải giữ đúng luật khớp tài khoản cũ (ai được gì trước đây thì nay vẫn vậy).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SharedModelAttributesQueryTest {

    private static final String EMAIL = "zqshared.head@midomax.vn";
    private static final String IT_EMAIL = "zqshared.it@midomax.vn";

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private ModuleAccessService moduleAccessService;
    @Autowired private ModuleAccessAdvice moduleAccessAdvice;
    @Autowired private TicketService ticketService;

    /** Danh sách IT được cache 15 giây: xoá trước và sau để không dính dữ liệu của test khác. */
    @BeforeEach
    @AfterEach
    void clearSharedState() {
        ticketService.invalidateItStaffCache();
        SecurityContextHolder.clearContext();
    }

    private AppUser save(String email, String department, boolean deptHead) {
        AppUser u = new AppUser(email, "Zq Shared", "ROLE_USER");
        u.setDepartment(department);
        u.setDeptHead(deptHead);
        return appUserRepository.saveAndFlush(u);
    }

    private boolean canApproveLeave(String login) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                login, "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        return moduleAccessAdvice.canApproveLeave().getValue();
    }

    @Test
    void userOfMatchesFullEmailOrPrefixIgnoringCase() {
        Long id = save(EMAIL, "B2B", false).getId();

        for (String login : List.of(EMAIL, "zqshared.head", "  ZQShared.HEAD@Midomax.VN ",
                "ZQSHARED.HEAD", "zqshared.head@tenmien-khac.vn")) {
            assertThat(moduleAccessService.userOf(login)).as(login).isNotNull()
                    .extracting(AppUser::getId).isEqualTo(id);
        }
    }

    @Test
    void userOfDoesNotTreatWildcardsOrSubstringsAsMatches() {
        save(EMAIL, "B2B", false);

        for (String login : List.of("zqshared_head", "zqshared%", "zqshared", "shared.head",
                "zqkhongtontai@midomax.vn")) {
            assertThat(moduleAccessService.userOf(login)).as(login).isNull();
        }
    }

    @Test
    void canApproveLeaveOnlyForDeptHeadOrNshc() {
        save(EMAIL, "B2B", true);
        save("zqshared.nshc@midomax.vn", "NSHC", false);
        save("zqshared.staff@midomax.vn", "B2B", false);

        assertThat(canApproveLeave(EMAIL)).isTrue();
        assertThat(canApproveLeave("ZQShared.NSHC")).isTrue();
        assertThat(canApproveLeave("zqshared.staff@midomax.vn")).isFalse();
        assertThat(canApproveLeave("zqshared_nshc")).isFalse();
        assertThat(canApproveLeave("zqkhongtontai")).isFalse();
    }

    /** Đăng nhập Microsoft: tên đăng nhập và email 365 khớp hai tài khoản thì tài khoản id nhỏ hơn quyết định. */
    @Test
    void canApproveLeaveTakesLowestIdAcrossBothIdentities() {
        save("zqshared.first@midomax.vn", "B2B", false);
        save("zqshared.second@midomax.vn", "NSHC", false);
        OidcIdToken token = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", "zqshared.second", "email", "zqshared.first@midomax.vn"));
        DefaultOidcUser user = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token, "name");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                user, "n/a", user.getAuthorities()) {
            @Override
            public String getName() {
                return "zqshared.second";
            }
        });

        assertThat(moduleAccessAdvice.canApproveLeave().getValue()).isFalse();
    }

    @Test
    void sharedPagesStillRenderRequesterOptionsAndItStaff() throws Exception {
        save(EMAIL, "B2B", false);
        AppUser it = new AppUser(IT_EMAIL, "Zq Shared IT", "ROLE_IT");
        appUserRepository.saveAndFlush(it);

        OidcIdToken token = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", "Zq Admin", "email", "zqshared.admin@midomax.vn"));
        DefaultOidcUser admin = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name");

        for (String url : List.of("/dashboard", "/ticket-management")) {
            String html = mockMvc.perform(get(url).with(oidcLogin().oidcUser(admin)))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();

            assertThat(html).as(url)
                    .contains("value=\"" + EMAIL + "\"")   // gợi ý người yêu cầu
                    .containsPattern("const IT_STAFF = .*" + IT_EMAIL.replace(".", "\\."))
                    .contains("Zq Admin")                  // displayName
                    .contains("href=\"/attendance/requests\""); // canApproveLeave
        }
    }
}
