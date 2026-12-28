package vn.midomax.helpdesk;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.ForwardedHeaderFilter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Chống giả mạo yêu cầu (CSRF). CỐ Ý không dùng @AutoConfigureMockMvc hay csrf() của spring-security-test:
 * csrf() thay luôn kho mã trong bộ lọc bằng kho giả, ở đây phải chạy với cookie thật.
 */
@SpringBootTest
@Transactional
class CsrfProtectionTest {

    private static final String RAW = "11111111-2222-3333-4444-555555555555";
    private static final Cookie COOKIE = new Cookie("HELPDESK-XSRF", RAW);
    private static final String HEADER = "X-HELPDESK-XSRF";
    private static final Pattern HIDDEN = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final DefaultOidcUser ADMIN = TicketHttpTestSupport.login("zqcsrf.admin@midomax.vn", "ROLE_ADMIN");
    private static final DefaultOidcUser USER = TicketHttpTestSupport.login("zqcsrf.user@midomax.vn", "ROLE_USER");

    @Autowired private WebApplicationContext context;
    @Autowired private ShiftRepository shiftRepository;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping mappings;
    private MockMvc mvc;
    private Shift shift;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        shift = new Shift();
        shift.setCode("ZQCSRF");
        shift.setName("Ca thử CSRF");
        shift.setStartTime(java.time.LocalTime.of(8, 0));
        shift.setEndTime(java.time.LocalTime.of(17, 0));
        shift = shiftRepository.saveAndFlush(shift);
    }

    private String deleteUrl() {
        return "/attendance/shifts/delete/" + shift.getId();
    }

    private boolean shiftExists() {
        return shiftRepository.existsById(shift.getId());
    }

    @Test
    void postKhongCoMaBiChanVaKhongDoiDuLieu() throws Exception {
        mvc.perform(post(deleteUrl()).with(oidcLogin().oidcUser(ADMIN))).andExpect(status().isForbidden());
        mvc.perform(post(deleteUrl()).with(oidcLogin().oidcUser(ADMIN)).cookie(COOKIE)).andExpect(status().isForbidden());
        mvc.perform(post(deleteUrl()).with(oidcLogin().oidcUser(ADMIN)).cookie(COOKIE).header(HEADER, "ma-sai"))
                .andExpect(status().isForbidden());
        mvc.perform(post(deleteUrl()).with(oidcLogin().oidcUser(ADMIN)).cookie(COOKIE).param("_csrf", "ma-sai"))
                .andExpect(status().isForbidden());
        assertThat(shiftExists()).isTrue();
    }

    @Test
    void maTrongCookieGuiBangHeaderDuocChapNhan() throws Exception {
        mvc.perform(post(deleteUrl()).with(oidcLogin().oidcUser(ADMIN)).cookie(COOKIE).header(HEADER, RAW))
                .andExpect(redirectedUrl("/attendance/shifts"));
        assertThat(shiftExists()).isFalse();
    }

    @Test
    void maTrongCookieGuiBangThamSoDuocChapNhan() throws Exception {
        mvc.perform(post(deleteUrl()).with(oidcLogin().oidcUser(ADMIN)).cookie(COOKIE).param("_csrf", RAW))
                .andExpect(redirectedUrl("/attendance/shifts"));
        assertThat(shiftExists()).isFalse();
    }

    @Test
    void maDaCheTrongFormThymeleafDuocChapNhan() throws Exception {
        String html = mvc.perform(get("/attendance/shifts").with(oidcLogin().oidcUser(ADMIN)).cookie(COOKIE))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("action=\"" + deleteUrl() + "\"").contains("/js/csrf-token-attach-to-requests.js");
        String masked = hiddenToken(html);
        assertThat(masked).isNotEqualTo(RAW);

        mvc.perform(post(deleteUrl()).with(oidcLogin().oidcUser(ADMIN)).cookie(COOKIE).param("_csrf", masked))
                .andExpect(redirectedUrl("/attendance/shifts"));
        assertThat(shiftExists()).isFalse();
    }

    @Test
    void formUploadKemMaChayBinhThuong() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", "x".getBytes());
        mvc.perform(multipart("/employees/import").file(file).with(oidcLogin().oidcUser(ADMIN)).cookie(COOKIE))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/employees/import").file(file).param("_csrf", RAW)
                .with(oidcLogin().oidcUser(ADMIN)).cookie(COOKIE)).andExpect(status().is3xxRedirection());
    }

    @Test
    void cacDuongDanXoaChiNhanPost() throws Exception {
        for (String url : new String[]{deleteUrl(), "/attendance/devices/delete/0",
                "/attendance/shifts/holidays/delete/0", "/employees/delete/0"}) {
            mvc.perform(get(url).with(oidcLogin().oidcUser(ADMIN))).andExpect(status().isMethodNotAllowed());
        }
        assertThat(shiftExists()).isTrue();

        mappings.getHandlerMethods().forEach((info, method) -> {
            if (info.getPatternValues().stream().noneMatch(p -> p.contains("delete"))) return;
            assertThat(info.getMethodsCondition().getMethods()).as("%s", info)
                    .isNotEmpty().isSubsetOf(Set.of(RequestMethod.POST, RequestMethod.DELETE));
        });
    }

    @Test
    void dangNhapDoiMaMoiVaDangXuatBangLinkVanChay() throws Exception {
        AppUser u = new AppUser("zqcsrf.local", "Zq Csrf", "ROLE_USER");
        u.setPassword(passwordEncoder.encode("matkhau-thu"));
        appUserRepository.saveAndFlush(u);

        MockHttpServletResponse loginPage = mvc.perform(get("/login")).andExpect(status().isOk()).andReturn().getResponse();
        Cookie first = loginPage.getCookie("HELPDESK-XSRF");
        assertThat(first).isNotNull();

        var login = mvc.perform(post("/login").cookie(first).param("username", "zqcsrf.local")
                        .param("password", "matkhau-thu").param("_csrf", hiddenToken(loginPage.getContentAsString())))
                .andExpect(redirectedUrl("/user-home")).andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        Cookie rotated = lastCookie(login.getResponse());
        assertThat(rotated.getValue()).isNotBlank().isNotEqualTo(first.getValue());

        mvc.perform(get("/logout").session(session).cookie(rotated)).andExpect(redirectedUrl("/login?logout"));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void cookieCoCoSecureKhiQuaProxyHttpsConHttpThiKhong() throws Exception {
        Cookie http = mvc.perform(get("/login")).andReturn().getResponse().getCookie("HELPDESK-XSRF");
        assertThat(http.getSecure()).isFalse();
        assertThat(http.isHttpOnly()).isFalse();
        assertThat(http.getAttribute("SameSite")).isEqualTo("Lax");

        // docker-compose đặt FORWARD_HEADERS_STRATEGY=framework, tức là bật đúng bộ lọc này
        MockMvc behindProxy = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(new ForwardedHeaderFilter()).apply(springSecurity()).build();
        Cookie https = behindProxy.perform(get("/login").header("X-Forwarded-Proto", "https"))
                .andReturn().getResponse().getCookie("HELPDESK-XSRF");
        assertThat(https.getSecure()).isTrue();
    }

    @Test
    void baoLoiDeHieuTheoTungLoaiYeuCau() throws Exception {
        // fetch: JSON có message
        mvc.perform(post("/work-reports/api/quick-create").with(oidcLogin().oidcUser(ADMIN)).accept(MediaType.ALL))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("tải lại trang")));
        // $.ajax của trang Quản lý user hiện thẳng responseText
        String text = mvc.perform(post("/api/admin/users/reset-password").with(oidcLogin().oidcUser(ADMIN))
                        .header("X-Requested-With", "XMLHttpRequest").accept(MediaType.ALL))
                .andExpect(status().isForbidden()).andReturn().getResponse().getContentAsString();
        assertThat(text).startsWith("Phiên làm việc").contains("tải lại trang");
        // Form thường: đã đăng nhập thì có trang hướng dẫn, chưa đăng nhập thì về trang login
        String html = mvc.perform(post(deleteUrl()).with(oidcLogin().oidcUser(ADMIN)).accept(MediaType.TEXT_HTML))
                .andExpect(status().isForbidden()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Chưa lưu được dữ liệu").contains("tải lại trang");
        mvc.perform(post("/login").accept(MediaType.TEXT_HTML)).andExpect(redirectedUrl("/login?expired"));
        assertThat(mvc.perform(get("/login?expired")).andReturn().getResponse().getContentAsString())
                .contains("Phiên làm việc đã hết hạn");
    }

    @Test
    void khongDuQuyenVanBao403NhuCu() throws Exception {
        for (var request : new org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[]{
                get("/admin/users"), post("/ticket/delete/0").cookie(COOKIE).header(HEADER, RAW)}) {
            MockHttpServletResponse response = mvc.perform(request.with(oidcLogin().oidcUser(USER)).accept(MediaType.TEXT_HTML))
                    .andExpect(status().isForbidden()).andReturn().getResponse();
            assertThat(response.getErrorMessage()).isEqualTo("Forbidden"); // sendError mặc định của Spring
            assertThat(response.getContentAsString()).isEmpty();
        }
    }

    @Test
    void fileTinhKhongBiAnhHuongCache() throws Exception {
        MockHttpServletResponse response = mvc.perform(get("/js/csrf-token-attach-to-requests.js").cookie(COOKIE))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(response.getHeader("Cache-Control")).contains("no-cache").doesNotContain("no-store");
        assertThat(response.getHeader("Set-Cookie")).isNull();
        mvc.perform(get("/js/csrf-token-attach-to-requests.js").cookie(COOKIE)
                .header("If-Modified-Since", response.getHeader("Last-Modified"))).andExpect(status().isNotModified());
    }

    private static String hiddenToken(String html) {
        Matcher m = HIDDEN.matcher(html);
        assertThat(m.find()).as("form phải có ô ẩn _csrf").isTrue();
        return m.group(1);
    }

    private static Cookie lastCookie(MockHttpServletResponse response) {
        Cookie last = null;
        for (Cookie c : response.getCookies()) if ("HELPDESK-XSRF".equals(c.getName())) last = c;
        return last;
    }
}
