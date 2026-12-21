package vn.midomax.helpdesk;

import jakarta.servlet.http.Cookie;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Báo cáo công việc: mặc định lọc "Tất cả ngày"; chế độ xem đã ghim (cookie) mở khi URL không có ?view=. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportPinnedViewAndDefaultFilterTest {

    @Autowired private MockMvc mockMvc;

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub", "name", "Nguoi Ghim", "email", "nguoighim@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name")));
    }

    @Test
    void macDinhLocTatCaNgayVaMoBangKhiChuaGhim() throws Exception {
        String html = mockMvc.perform(asAdmin(get("/work-reports")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("currentDateFilter", "ALL"))
                .andExpect(model().attribute("currentView", "board"))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("id=\"wrPinView\"").contains("Ghim chế độ này");
    }

    @Test
    void cookieGhimMoDungCheDoNhungViewTrenUrlVanThang() throws Exception {
        Cookie pin = new Cookie(WorkReportPinnedView.COOKIE, "list");
        String html = mockMvc.perform(asAdmin(get("/work-reports").cookie(pin)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("currentView", "list"))
                .andExpect(model().attribute("pinnedView", "list"))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Đã ghim");

        mockMvc.perform(asAdmin(get("/work-reports").param("view", "calendar").cookie(pin)))
                .andExpect(model().attribute("currentView", "calendar"));
    }

    @Test
    void cookieRacBiBoQuaVeBang() throws Exception {
        mockMvc.perform(asAdmin(get("/work-reports").cookie(new Cookie(WorkReportPinnedView.COOKIE, "<script>"))))
                .andExpect(status().isOk())
                .andExpect(model().attribute("currentView", "board"))
                .andExpect(model().attribute("pinnedView", (Object) null));
    }
}
