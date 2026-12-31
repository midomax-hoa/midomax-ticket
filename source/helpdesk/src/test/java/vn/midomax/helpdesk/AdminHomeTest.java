package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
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

/**
 * Bảo vệ trang chủ kiểu showroom KAMITO (fragments/home-showroom.html) của Admin và User.
 *
 * Lời chào theo giờ do greetScript ghi vào #ksGreet / #ksToday — đổi id là lời chào
 * đứng im ở "Xin chào" mà không có lỗi nào báo ra, nên phải có test khoá lại.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminHomeTest {

    @Autowired
    private MockMvc mockMvc;

    private DefaultOidcUser principal(String role) {
        OidcIdToken idToken = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", "Nguoi Kiem Thu", "email", "kiemthu@midomax.vn"));
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority(role)), idToken, "name");
    }

    private String load(String path, String role) throws Exception {
        return mockMvc.perform(get(path).with(oidcLogin().oidcUser(principal(role))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Chỗ neo của lời chào theo giờ + script ghi vào đó. */
    @Test
    void giuChoNeoLoiChaoTheoGio() throws Exception {
        String html = load("/admin-home", "ROLE_ADMIN");

        assertThat(html).as("banner showroom").contains("class=\"ks-hero\"");
        assertThat(html).as("script ghi lời chào vào #ksGreet").contains("id=\"ksGreet\"").contains("getElementById('ksGreet')");
        assertThat(html).as("ngày hôm nay").contains("id=\"ksToday\"");
    }

    /**
     * Lỗi Thymeleaf giữa trang vẫn trả HTTP 200 với trang cắt cụt, nên phải kiểm thứ
     * nằm CUỐI trang chứ không chỉ nhìn status code.
     */
    @Test
    void trangChuAdminRenderTronVen() throws Exception {
        String html = load("/admin-home", "ROLE_ADMIN");

        assertThat(html).as("CSS trang chủ showroom").contains("kamito-home-showroom.css");
        assertThat(html).as("hàng ô số liệu").contains("class=\"ks-stats\"");
        assertThat(html).as("truy cập nhanh").contains("Truy cập nhanh");
        assertThat(html).as("lối tắt Quản lý Ticket dẫn đúng trang").contains("href=\"/ticket-management\"");
        assertThat(html).as("khung ticket gần đây").contains("Ticket gần đây");

        int quick = html.indexOf("Truy cập nhanh");
        int end = html.indexOf("id=\"createTicketModal\"");
        assertThat(end)
                .as("modal tạo ticket nằm cuối trang — mất nghĩa là template vỡ giữa chừng")
                .isGreaterThan(quick);
    }

    /** Trang User dùng CHUNG fragment showroom nhưng bộ số của riêng người đó. */
    @Test
    void trangUserCungDungShowroom() throws Exception {
        String html = load("/user-home", "ROLE_USER");

        assertThat(html).contains("class=\"ks-hero\"").contains("id=\"ksGreet\"");
        assertThat(html).as("CSS dùng chung, thiếu là mất sạch tạo hình").contains("kamito-home-showroom.css");
        assertThat(html).as("trang chủ user không còn khung 5 ticket gần nhất").doesNotContain("5 yêu cầu gần nhất");
        assertThat(html).as("user thường có nút tạo ticket mở modal")
                .contains("data-bs-target=\"#createTicketModal\"")
                .contains("id=\"createTicketModal\"");
    }

    /** Con số trên ô số liệu phải là dữ liệu thật lấy từ ticketService. */
    @Test
    void truyenDuBoSoLieuTicketRaTrangChu() throws Exception {
        var result = mockMvc.perform(get("/admin-home").with(oidcLogin().oidcUser(principal("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andReturn();

        Map<String, Object> model = result.getModelAndView().getModel();
        @SuppressWarnings("unchecked")
        Map<String, Long> stats = (Map<String, Long>) model.get("stats");

        assertThat(stats).as("thiếu 'stats' là các ô số liệu ném lỗi lúc render").isNotNull();
        assertThat(stats).containsKeys("total", "unassigned", "mine", "inProgress", "overdue");
        assertThat(model).as("khung ticket gần đây cần danh sách + mốc giờ").containsKeys("homeTickets", "homeNow");
    }
}
