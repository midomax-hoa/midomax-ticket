package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import vn.midomax.helpdesk.storage.StoredFile;
import vn.midomax.helpdesk.storage.StoredFileResponses;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** Các lỗ hổng tìm thấy khi rà soát: không được tái xuất hiện. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SecurityHardeningTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository appUserRepository;

    @Test
    void m365AccountWithoutPasswordCannotLoginWith123() throws Exception {
        AppUser u = new AppUser("zqnopass@midomax.vn", "Zq No Pass", "ROLE_ADMIN");
        u.setAuthSource(AppUser.SOURCE_M365);
        appUserRepository.save(u);

        for (String name : new String[]{"zqnopass", "zqnopass@midomax.vn"}) {
            mockMvc.perform(post("/login").param("username", name).param("password", "123"))
                    .andExpect(redirectedUrl("/login?error"));
        }
    }

    @Test
    void encodedPathCannotBypassModuleCheck() throws Exception {
        OidcIdToken token = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "zq-outsider", "name", "zqoutsider", "email", "zqoutsider@midomax.vn"));
        var outsider = oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token, "name"));
        // "/%61ssets" = "/assets" — trước đây so chuỗi thô nên lọt qua kiểm tra phân hệ
        mockMvc.perform(get(URI.create("/%61ssets")).with(outsider)).andExpect(redirectedUrl("/"));
        mockMvc.perform(get("/assets").with(outsider)).andExpect(redirectedUrl("/"));
    }

    @Test
    void uploadedHtmlOrSvgIsDownloadedNotRendered() {
        for (String type : new String[]{"text/html", "image/svg+xml", "application/xhtml+xml"}) {
            ResponseEntity<Resource> res = StoredFileResponses.of(
                    new StoredFile(new ByteArrayInputStream(new byte[0]), type, 0), CacheControl.noCache());
            assertThat(res.getHeaders().getContentType().toString()).isEqualTo("application/octet-stream");
            assertThat(res.getHeaders().getFirst("Content-Disposition")).isEqualTo("attachment");
            assertThat(res.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        }
        ResponseEntity<Resource> img = StoredFileResponses.of(
                new StoredFile(new ByteArrayInputStream(new byte[0]), "image/png", 0), CacheControl.noCache());
        assertThat(img.getHeaders().getContentType().toString()).isEqualTo("image/png");
        assertThat(img.getHeaders().getFirst("Content-Disposition")).isNull();
    }

    @Test
    void bankTransferIsPaidNotCancelled() {
        assertThat(InvoiceEntry.normalizePaymentStatus("Đã thanh toán chuyển khoản")).isEqualTo(InvoiceEntry.STATUS_PAID);
        assertThat(InvoiceEntry.normalizePaymentStatus("chuyen khoan - da thanh toan")).isEqualTo(InvoiceEntry.STATUS_PAID);
        assertThat(InvoiceEntry.normalizePaymentStatus("Đã hủy")).isEqualTo(InvoiceEntry.STATUS_CANCELLED);
        assertThat(InvoiceEntry.normalizePaymentStatus("huỷ đơn")).isEqualTo(InvoiceEntry.STATUS_CANCELLED);
        assertThat(InvoiceEntry.normalizePaymentStatus("PAID")).isEqualTo(InvoiceEntry.STATUS_PAID);
    }
}
