package vn.midomax.helpdesk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tab "Đã đóng" gồm cả RESOLVED lẫn CLOSED cho mọi vai trò, số "Đã hoàn thành" cũng vậy;
 * và dòng ticket trong danh sách luôn có sẵn người đang xử lý dù họ ngoài nhóm của danh mục.
 */
class TicketClosedTabAndRowAssigneeTest extends TicketHttpTestSupport {

    private static final DefaultOidcUser ADMIN_LOGIN = login(ADMIN, "ROLE_ADMIN");
    private static final DefaultOidcUser USER_LOGIN = login(REPORTER, "ROLE_USER");

    private Ticket open;

    @BeforeEach
    void taoTicketDuCacTrangThai() {
        open = saveTicket("OPEN", IT_A);
        saveTicket("PROGRESS", IT_A);
        saveTicket("RESOLVED", IT_A);
        saveTicket("CLOSED", IT_A);
    }

    private MvcResult list(DefaultOidcUser who, String... params) throws Exception {
        var request = get("/ticket-management").param("search", TOKEN).with(oidcLogin().oidcUser(who));
        for (int i = 0; i < params.length; i += 2) request.param(params[i], params[i + 1]);
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn();
    }

    @SuppressWarnings("unchecked")
    private List<String> statuses(DefaultOidcUser who, String... params) throws Exception {
        return ((List<Ticket>) list(who, params).getModelAndView().getModel().get("tickets")).stream()
                .map(Ticket::getStatus).toList();
    }

    @SuppressWarnings("unchecked")
    private long resolvedStat(DefaultOidcUser who) throws Exception {
        return ((Map<String, Long>) list(who).getModelAndView().getModel().get("stats")).get("resolved");
    }

    @Test
    void adminThayCaHaiVaBoLocTrangThaiVanLocDung() throws Exception {
        for (String tab : List.of("closed", "resolved")) {
            assertThat(statuses(ADMIN_LOGIN, "tab", tab)).containsExactlyInAnyOrder("RESOLVED", "CLOSED");
        }
        // Có thêm bộ lọc nâng cao → đi qua getTicketsFiltered
        assertThat(statuses(ADMIN_LOGIN, "tab", "closed", "filterPriority", "LOW"))
                .containsExactlyInAnyOrder("RESOLVED", "CLOSED");
        assertThat(statuses(ADMIN_LOGIN, "tab", "closed", "filterStatus", "RESOLVED")).containsExactly("RESOLVED");
        assertThat(statuses(ADMIN_LOGIN, "tab", "closed", "filterStatus", "OPEN")).containsExactly("OPEN");
    }

    @Test
    void itThayCaHai() throws Exception {
        DefaultOidcUser it = login(IT_A, "ROLE_IT", "SOFTWARE");
        assertThat(statuses(it, "tab", "closed")).containsExactlyInAnyOrder("RESOLVED", "CLOSED");
        assertThat(statuses(it, "tab", "closed", "filterStatus", "CLOSED")).containsExactly("CLOSED");
    }

    @Test
    void nguoiGuiThayCaHaiVaSoHoanThanhKhopTrangChu() throws Exception {
        assertThat(statuses(USER_LOGIN, "tab", "closed")).containsExactlyInAnyOrder("RESOLVED", "CLOSED");
        assertThat(resolvedStat(USER_LOGIN)).isEqualTo(2);

        Object homeCount = mockMvc.perform(get("/user-home").with(oidcLogin().oidcUser(USER_LOGIN)))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel().get("resolvedCount");
        assertThat(homeCount).isEqualTo(2L);
    }

    @Test
    void truongPhongThayCaHaiCuaPhong() throws Exception {
        String head = IT_B; // dùng làm trưởng phòng, không gửi ticket nào
        AppUser boss = saveUser(head, "Trưởng Phòng Thử", "ROLE_USER", "ZQPHONG");
        boss.setDeptHead(true);
        appUserRepository.save(boss);
        saveUser(REPORTER, "Nhân Viên Thử", "ROLE_USER", "ZQPHONG");

        DefaultOidcUser login = login(head, "ROLE_USER");
        assertThat(statuses(login, "tab", "closed")).containsExactlyInAnyOrder("RESOLVED", "CLOSED");
        assertThat(resolvedStat(login)).isEqualTo(2);
    }

    /** IT_A thuộc nhóm khác danh mục ticket: không có sẵn trong ô chọn thì lưu dòng là mất người xử lý. */
    @Test
    void dongTicketGiuNguoiXuLyNgoaiNhom() throws Exception {
        saveUser(IT_A, "It Ngoài Nhóm", "ROLE_IT", null, ItGroup.HELPDESK);
        saveUser(IT_B, "It Trong Nhóm", "ROLE_IT", null, ItGroup.SOFTWARE);

        String select = assigneeSelectOf(open);
        assertThat(select).containsOnlyOnce("value=\"" + IT_A + "\"")
                .containsPattern("value=\"" + IT_A + "\"[^>]*selected=\"selected\"[^>]*>It Ngoài Nhóm<")
                .contains("value=\"" + IT_B + "\"");

        // Người trong nhóm thì không bị thêm lần hai
        open.setAssignee(IT_B);
        ticketRepository.save(open);
        assertThat(assigneeSelectOf(open)).containsOnlyOnce("value=\"" + IT_B + "\"").doesNotContain(IT_A);
    }

    private String assigneeSelectOf(Ticket t) throws Exception {
        String html = list(ADMIN_LOGIN).getResponse().getContentAsString();
        String row = html.substring(html.indexOf("id=\"row-" + t.getId() + "\""));
        String select = row.substring(row.indexOf("assignee-select"));
        return select.substring(0, select.indexOf("</select>"));
    }
}
