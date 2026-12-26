package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Giao / đổi người xử lý thì người mới được báo đúng một lần; lưu mà không đổi người thì không báo lại;
 * "đã xử lý xong" chỉ báo đúng lúc chuyển sang RESOLVED. Trước đây service so với đối tượng đã bị controller
 * sửa (open-in-view) nên không bao giờ thấy "có đổi".
 */
class TicketHandOverNotificationTest extends TicketHttpTestSupport {

    private static final String FORM = "/ticket/update";
    private static final String INLINE = "/ticket/update-inline";
    private final DefaultOidcUser admin = login(ADMIN, "ROLE_ADMIN");
    private final DefaultOidcUser reporter = login(REPORTER, "ROLE_USER");

    @ParameterizedTest
    @ValueSource(strings = {FORM, INLINE})
    void doiNguoiXuLyThiBaoNguoiMoiDungMotLan(String url) throws Exception {
        Ticket t = saveTicket("PROGRESS", IT_A);
        postAs(admin, url, t, "status", "progress", "assignee", IT_B);

        assertThat(reload(t).getAssignee()).isEqualTo(IT_B);
        assertThat(bells(IT_B, "TICKET_ASSIGNED")).isEqualTo(1);
        verifyMails(IT_B, 1);
        assertThat(bells(IT_A, "TICKET_ASSIGNED")).isZero();
        verifyMails(IT_A, 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {FORM, INLINE})
    void giaoTicketChuaCoAiThiBaoNguoiDuocGiao(String url) throws Exception {
        Ticket t = saveTicket("OPEN", null);
        postAs(admin, url, t, "status", "progress", "assignee", IT_B);
        assertThat(bells(IT_B, "TICKET_ASSIGNED")).isEqualTo(1);
        verifyMails(IT_B, 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {FORM, INLINE})
    void luuBaLanKhongDoiNguoiThiKhongBaoLai(String url) throws Exception {
        Ticket t = saveTicket("OPEN", IT_B);
        postAs(admin, url, t, "status", "open", "priority", "high", "assignee", IT_B).andExpect(status().is(FORM.equals(url) ? 302 : 200));
        postAs(admin, url, t, "status", "open", "assignee", IT_B.toUpperCase()) // khác hoa thường vẫn là một người
                .andExpect(status().is(FORM.equals(url) ? 302 : 200));
        postAs(admin, url, t, "status", "open").andExpect(status().is(FORM.equals(url) ? 302 : 200));
        assertThat(reload(t).getPriority()).isEqualTo("HIGH");
        assertThat(bells(IT_B, "TICKET_ASSIGNED")).isZero();
        verifyMails(IT_B, 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {FORM, INLINE})
    void baoXongChiGuiMotLanLuuLaiKhongGuiNua(String url) throws Exception {
        Ticket t = saveTicket("PROGRESS", IT_A);
        // Vừa đổi người vừa báo xong: việc đã xong nên chỉ báo "xong", không báo "được phân công"
        postAs(admin, url, t, "status", "resolved", "assignee", IT_B, "fixNote", "Đã thay trục cuốn");
        assertThat(reload(t).getStatus()).isEqualTo("RESOLVED");
        assertThat(bells(REPORTER, "TICKET_RESOLVED")).isEqualTo(1);
        verifyMails(REPORTER, 1);

        postAs(admin, url, t, "status", "resolved", "assignee", IT_B, "fixNote", "Bổ sung ghi chú");
        postAs(admin, url, t, "status", "resolved", "assignee", IT_A);
        assertThat(reload(t).getFixNote()).isEqualTo("Bổ sung ghi chú");
        assertThat(bells(REPORTER, "TICKET_RESOLVED")).isEqualTo(1);
        verifyMails(REPORTER, 1);
        for (String it : new String[]{IT_A, IT_B}) {
            assertThat(bells(it, "TICKET_ASSIGNED")).isZero();
            verifyMails(it, 0);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {FORM, INLINE})
    void luuLaiTicketDaDongKhongBaoGi(String url) throws Exception {
        Ticket t = saveTicket("CLOSED", IT_A);
        postAs(admin, url, t, "status", "closed", "assignee", IT_B, "fixNote", "Ghi chú thêm");
        assertThat(reload(t).getFixNote()).isEqualTo("Ghi chú thêm");
        assertThat(bells(REPORTER, "TICKET_CLOSED")).isZero();
        assertThat(bells(IT_B, "TICKET_CLOSED")).isZero();
        assertThat(bells(IT_B, "TICKET_ASSIGNED")).isZero();
    }

    @Test
    void nguoiGuiXacNhanHoacBaoConLoiChiBaoDungMotLan() throws Exception {
        Ticket confirmed = saveTicket("RESOLVED", IT_A);
        postAs(reporter, "/ticket/user-confirm-resolve", confirmed);
        assertThat(reload(confirmed).getStatus()).isEqualTo("CLOSED");
        assertThat(bells(REPORTER, "TICKET_CLOSED")).isEqualTo(1);
        assertThat(bells(IT_A, "TICKET_CLOSED")).isEqualTo(1);

        Ticket reopened = saveTicket("RESOLVED", IT_B);
        postAs(reporter, "/ticket/user-report-issue", reopened, "userFeedback", "Vẫn kẹt giấy");
        assertThat(reload(reopened).getStatus()).isEqualTo("PROGRESS");
        assertThat(bells(IT_B, "TICKET_REOPENED")).isEqualTo(1);
        assertThat(bells(IT_B, "TICKET_ASSIGNED")).isZero();
        verifyMails(IT_B, 1);
        verifyMails(REPORTER, 0);
    }
}
