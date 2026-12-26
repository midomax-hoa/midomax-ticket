package vn.midomax.helpdesk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lưu ticket không được chờ Microsoft Graph; mail vẫn đi đủ và đúng thứ tự. */
class TicketMailBackgroundTest extends TicketHttpTestSupport {

    private final List<String> sent = new CopyOnWriteArrayList<>();
    private DefaultOidcUser admin;

    @BeforeEach
    void setUp() {
        admin = login(ADMIN, "ROLE_ADMIN");
        saveUser(ADMIN, "Zq Quản trị", "ROLE_ADMIN", "ITD");
        saveUser(IT_A, "Zq Ky Thuat A", "ROLE_IT", "ITD", ItGroup.SOFTWARE);
        saveUser(IT_B, "Zq Ky Thuat B", "ROLE_IT", "ITD", ItGroup.SOFTWARE);
    }

    @Test
    void graphTreoKhongChanLuuTicketVaMailDiDungThuTu() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(call -> {
            release.await(20, TimeUnit.SECONDS);
            sent.add(call.getArgument(0));
            return null;
        }).when(graphEmailService).sendEmail(anyString(), anyString(), anyString());
        Ticket t = saveTicket("OPEN", null);
        try {
            postAs(admin, "/ticket/update", t, "status", "progress", "assignee", IT_A)
                    .andExpect(status().is3xxRedirection());
            postAs(admin, "/ticket/update", t, "status", "progress", "assignee", IT_B)
                    .andExpect(status().is3xxRedirection());
            // Cả hai request đã trả về trong khi Graph còn treo
            assertThat(sent).isEmpty();
            assertThat(reload(t).getAssignee()).isEqualTo(IT_B);
        } finally {
            release.countDown();
        }
        verifyMails(IT_B, 1);
        assertThat(sent).containsExactly(IT_A, IT_B);
    }
}
